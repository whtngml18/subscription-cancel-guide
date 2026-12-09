package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.device.DeviceLinkService;
import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.DailyUsage;
import com.whtngml.subscription_cancel_guide.domain.DeviceSource;
import com.whtngml.subscription_cancel_guide.domain.IdentifierKind;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import com.whtngml.subscription_cancel_guide.repository.AppUserRepository;
import com.whtngml.subscription_cancel_guide.repository.DailyUsageRepository;
import com.whtngml.subscription_cancel_guide.repository.ServiceIdentifierRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.repository.UserSubscriptionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.StringJoiner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 기기 API (설계 2026-12-09-device-usage-server-design.md 4·5장)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DeviceApiTest {

    @Autowired MockMvc mvc;
    @Autowired DeviceLinkService links;
    @Autowired AppUserRepository users;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired UserSubscriptionRepository userSubscriptions;
    @Autowired ServiceIdentifierRepository identifiers;
    @Autowired DailyUsageRepository usages;
    @Autowired EntityManager entityManager;

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Seoul"));
    private AppUser me;
    private UserSubscription netflix;

    @BeforeEach
    void setUp() {
        me = DeviceTestSupport.user(users, "api-me");
        Subscription service = DeviceTestSupport.service(subscriptions, "netflix");
        netflix = DeviceTestSupport.subscribe(userSubscriptions, me, service);
        DeviceTestSupport.identifier(identifiers, service, IdentifierKind.ANDROID_PACKAGE, "com.netflix.mediaclient");
        DeviceTestSupport.identifier(identifiers, service, IdentifierKind.WEB_DOMAIN, "netflix.com");
        DeviceTestSupport.identifier(identifiers, service, IdentifierKind.WINDOWS_PROCESS, "Netflix.exe");
        DeviceTestSupport.identifier(identifiers, DeviceTestSupport.service(subscriptions, "tving"), IdentifierKind.ANDROID_PACKAGE, "net.cj.tving");
    }

    private String token(AppUser owner, DeviceSource source) throws Exception {
        String code = links.issueCode(owner).code();
        String body = mvc.perform(post("/api/device/pair").with(DeviceTestSupport.freshIp()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\",\"source\":\"" + source + "\",\"deviceName\":\"테스트 기기\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return body.replaceAll(".*\"token\"\\s*:\\s*\"([^\"]+)\".*", "$1");
    }

    private static String item(IdentifierKind kind, String value, LocalDate date, Integer minutes, Integer launches) {
        StringJoiner json = new StringJoiner(",", "{", "}");
        json.add("\"kind\":\"" + kind + "\"").add("\"value\":\"" + value + "\"").add("\"date\":\"" + date + "\"");
        if (minutes != null) json.add("\"usedMinutes\":" + minutes);
        if (launches != null) json.add("\"launches\":" + launches);
        return json.toString();
    }

    private ResultActions send(String token, String... items) throws Exception {
        return mvc.perform(post("/api/device/usage").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"items\":[" + String.join(",", items) + "]}"));
    }

    private List<DailyUsage> saved() {
        entityManager.flush();
        entityManager.clear();
        return usages.findAllByUserSubscriptionAndDateGreaterThanEqualOrderByDateAsc(
                userSubscriptions.findById(netflix.getId()).orElseThrow(), TODAY.minusDays(30));
    }

    @Test
    void pairReturnsToken() throws Exception {
        assertThat(token(me, DeviceSource.ANDROID)).hasSizeGreaterThanOrEqualTo(43);
    }

    @Test
    void wrongCodeIs400() throws Exception {
        mvc.perform(post("/api/device/pair").with(DeviceTestSupport.freshIp()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"999999\",\"source\":\"ANDROID\",\"deviceName\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("연결 코드가 맞지 않거나 시간이 지났어요."));
    }

    @Test
    void pairIsRateLimited() throws Exception {
        var sameIp = DeviceTestSupport.freshIp();
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/device/pair").with(sameIp).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"code\":\"999999\",\"source\":\"ANDROID\",\"deviceName\":\"x\"}")).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/device/pair").with(sameIp).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"999999\",\"source\":\"ANDROID\",\"deviceName\":\"x\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error").value("잠시 뒤 다시 시도해 주세요."));
    }

    @Test
    void identifiersOnlyMineAndKinds() throws Exception {
        String android = token(me, DeviceSource.ANDROID);
        mvc.perform(get("/api/device/identifiers").header("Authorization", "Bearer " + android))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].kind").value("ANDROID_PACKAGE"))
                .andExpect(jsonPath("$[0].value").value("com.netflix.mediaclient"))
                .andExpect(jsonPath("$[0].serviceName").value("넷플릭스"));
        String windows = token(me, DeviceSource.WINDOWS);
        mvc.perform(get("/api/device/identifiers").header("Authorization", "Bearer " + windows))
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void savesAndOverwritesSameDay() throws Exception {
        String android = token(me, DeviceSource.ANDROID);
        send(android, item(IdentifierKind.ANDROID_PACKAGE, "com.netflix.mediaclient", TODAY, 30, 2))
                .andExpect(status().isOk()).andExpect(jsonPath("$.saved").value(1)).andExpect(jsonPath("$.ignored").value(0));
        send(android, item(IdentifierKind.ANDROID_PACKAGE, "com.netflix.mediaclient", TODAY, 45, 3));
        List<DailyUsage> rows = saved();
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().getUsedMinutes()).isEqualTo(45);
        assertThat(rows.getFirst().getLaunches()).isEqualTo(3);
        assertThat(rows.getFirst().getSource()).isEqualTo(DeviceSource.ANDROID);
    }

    @Test
    void validatesItems() throws Exception {
        String android = token(me, DeviceSource.ANDROID);
        send(android,
                item(IdentifierKind.ANDROID_PACKAGE, "com.netflix.mediaclient", TODAY.minusDays(7), 10, null),
                item(IdentifierKind.ANDROID_PACKAGE, "com.netflix.mediaclient", TODAY.plusDays(1), 10, null),
                item(IdentifierKind.ANDROID_PACKAGE, "com.netflix.mediaclient", TODAY, 1441, null),
                item(IdentifierKind.ANDROID_PACKAGE, "com.netflix.mediaclient", TODAY, null, null),
                item(IdentifierKind.WEB_DOMAIN, "netflix.com", TODAY, 10, null),
                item(IdentifierKind.ANDROID_PACKAGE, "com.netflix.mediaclient", TODAY.minusDays(6), null, 4))
                .andExpect(jsonPath("$.saved").value(1))
                .andExpect(jsonPath("$.ignored").value(5));
    }

    @Test
    void tooManyItemsIs400() throws Exception {
        String android = token(me, DeviceSource.ANDROID);
        String[] items = new String[201];
        for (int i = 0; i < items.length; i++) items[i] = item(IdentifierKind.ANDROID_PACKAGE, "com.netflix.mediaclient", TODAY, 1, null);
        send(android, items).andExpect(status().isBadRequest());
    }

    @Test
    void ignoresOtherUsersIdentifier() throws Exception {
        String android = token(me, DeviceSource.ANDROID);
        send(android, item(IdentifierKind.ANDROID_PACKAGE, "net.cj.tving", TODAY, 30, null))
                .andExpect(jsonPath("$.saved").value(0)).andExpect(jsonPath("$.ignored").value(1));
        assertThat(usages.count()).isZero();
    }

    @Test
    void mergesIdentifiersOfSameSubscription() throws Exception {
        String windows = token(me, DeviceSource.WINDOWS);
        send(windows,
                item(IdentifierKind.WINDOWS_PROCESS, "Netflix.exe", TODAY, 20, 1),
                item(IdentifierKind.WEB_DOMAIN, "netflix.com", TODAY, 15, 2))
                .andExpect(jsonPath("$.saved").value(2));
        List<DailyUsage> rows = saved();
        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().getUsedMinutes()).isEqualTo(35);
        assertThat(rows.getFirst().getLaunches()).isEqualTo(3);
    }

    @Test
    void inactiveSubscriptionIgnored() throws Exception {
        String android = token(me, DeviceSource.ANDROID);
        netflix.markCanceled(TODAY);
        userSubscriptions.saveAndFlush(netflix);
        mvc.perform(get("/api/device/identifiers").header("Authorization", "Bearer " + android))
                .andExpect(jsonPath("$", hasSize(0)));
        send(android, item(IdentifierKind.ANDROID_PACKAGE, "com.netflix.mediaclient", TODAY, 30, null))
                .andExpect(jsonPath("$.ignored").value(1));
    }

    @Test
    void bodyTokenWorksForUsage() throws Exception {
        String shortcut = token(me, DeviceSource.ANDROID);
        mvc.perform(post("/api/device/usage").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + shortcut + "\",\"items\":[" + item(IdentifierKind.ANDROID_PACKAGE, "com.netflix.mediaclient", TODAY, 5, null) + "]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.saved").value(1));
    }

    @Test
    void missingOrRevokedTokenIs401() throws Exception {
        mvc.perform(get("/api/device/identifiers")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("기기 연결이 필요해요."));
        String android = token(me, DeviceSource.ANDROID);
        mvc.perform(delete("/api/device").header("Authorization", "Bearer " + android)).andExpect(status().isNoContent());
        mvc.perform(get("/api/device/identifiers").header("Authorization", "Bearer " + android)).andExpect(status().isUnauthorized());
        assertThat(token(me, DeviceSource.ANDROID)).isNotBlank();
    }
}
