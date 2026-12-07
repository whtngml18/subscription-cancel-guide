package com.whtngml.subscription_cancel_guide.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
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

    private void runSeed(String suffix) throws IOException {
        String script = new ClassPathResource("data-mysql.sql").getContentAsString(StandardCharsets.UTF_8);
        // 주석 줄을 빼고 ;로 나눈다 (이 파일의 값에는 ;가 없다)
        String withoutComments = script.lines().filter(line -> !line.strip().startsWith("--"))
                .collect(Collectors.joining("\n"));
        for (String statement : withoutComments.split(";")) {
            if (!statement.isBlank()) {
                jdbc.update(statement + suffix);
            }
        }
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
