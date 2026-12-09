package com.whtngml.subscription_cancel_guide.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

// 운영(MySQL) 초기 데이터 data-mysql.sql이 빈 표에 한 번만 들어가는지 확인한다.
// 테스트 DB는 H2라서 MySQL 전용 문법 차이까지 잡지는 못하지만, 컬럼 이름·값 개수 실수는 잡는다.
@SpringBootTest
@Transactional
class MysqlSeedScriptTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void seedsGuidesOnlyIntoEmptyTables() throws IOException {
        // 로컬 예시 데이터(data.sql)를 비운다. 끝나면 @Transactional이 되돌린다.
        jdbc.execute("SET REFERENTIAL_INTEGRITY FALSE");
        try {
            jdbc.update("DELETE FROM guide_step");
            jdbc.update("DELETE FROM subscription");

            runSeed("");
            assertEquals(3, count("subscription"));
            assertEquals(8, count("guide_step"));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM subscription s JOIN category c ON c.id = s.category_id WHERE s.slug = 'melon' AND c.slug = 'music'",
                    Integer.class));

            // 앱이 다시 켜져도(스크립트 재실행) 늘어나지 않는다.
            // H2는 글자가 똑같은 문장의 "표가 비었나" 결과를 재사용하므로, 공백을 붙여 다른 문장으로 실행한다.
            runSeed(" ");
            assertEquals(3, count("subscription"));
            assertEquals(8, count("guide_step"));
        } finally {
            jdbc.execute("SET REFERENTIAL_INTEGRITY TRUE");
        }
    }

    @Test
    void alterStatementsRunOnMysqlCompatibleDatabase() throws IOException, SQLException {
        // ALTER는 실행하는 순간 트랜잭션을 확정하므로 위 테스트에서 빼고, 일회용 H2(MySQL 호환 모드)에서 문법만 검사한다.
        // 앱이 켜질 때마다 실행되므로 두 번 실행해도 되어야 하고, 바꾼 뒤에는 새 별칭 종류(긴 이름)를 저장할 수 있어야 한다.
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:seed-alter;MODE=MySQL");
             Statement sql = connection.createStatement()) {
            sql.execute("CREATE TABLE service_search_alias (id BIGINT PRIMARY KEY, type VARCHAR(10) NOT NULL)");
            sql.execute("CREATE TABLE submission (id BIGINT PRIMARY KEY, ai_steps_json VARCHAR(5000))");
            sql.execute("CREATE TABLE payment_guide (id BIGINT PRIMARY KEY, illustration_json VARCHAR(5000))");
            for (String statement : statements()) {
                if (isAlter(statement)) {
                    sql.execute(statement);
                    sql.execute(statement);
                }
            }
            sql.execute("INSERT INTO service_search_alias VALUES (1, 'PAYMENT_PROVIDER')");
            String longJson = "x".repeat(20000);
            sql.execute("INSERT INTO submission VALUES (1, '" + longJson + "')");
            sql.execute("INSERT INTO payment_guide VALUES (1, '" + longJson + "')");
        }
    }

    private void runSeed(String suffix) throws IOException {
        for (String statement : statements()) {
            if (!isAlter(statement)) jdbc.update(statement + suffix);
        }
    }

    private static boolean isAlter(String statement) {
        return statement.strip().toUpperCase().startsWith("ALTER");
    }

    // 주석 줄을 빼고 ;로 나눈다 (이 파일의 값에는 ;가 없다)
    private static List<String> statements() throws IOException {
        String script = new ClassPathResource("data-mysql.sql").getContentAsString(StandardCharsets.UTF_8);
        String withoutComments = script.lines().filter(line -> !line.strip().startsWith("--"))
                .collect(Collectors.joining("\n"));
        return Arrays.stream(withoutComments.split(";")).filter(statement -> !statement.isBlank()).toList();
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
