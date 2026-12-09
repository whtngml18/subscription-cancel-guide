package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.device.DeviceLinkService;
import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.DailyUsage;
import com.whtngml.subscription_cancel_guide.domain.DeviceSource;
import com.whtngml.subscription_cancel_guide.domain.DeviceToken;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import com.whtngml.subscription_cancel_guide.repository.AppUserRepository;
import com.whtngml.subscription_cancel_guide.repository.DailyUsageRepository;
import com.whtngml.subscription_cancel_guide.repository.DeviceLinkCodeRepository;
import com.whtngml.subscription_cancel_guide.repository.DeviceTokenRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.repository.UserSubscriptionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 내 정보 "연결된 기기"와 연결 코드 (설계 2026-12-09-device-usage-server-design.md 3·6장)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserDeviceTest {

    @Autowired MockMvc mvc;
    @Autowired DeviceLinkService links;
    @Autowired AppUserRepository users;
    @Autowired DeviceTokenRepository tokens;
    @Autowired DeviceLinkCodeRepository codes;
    @Autowired DailyUsageRepository usages;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired UserSubscriptionRepository userSubscriptions;
    @Autowired EntityManager entityManager;

    private AppUser me;

    @BeforeEach
    void setUp() {
        me = DeviceTestSupport.user(users, "device-me");
    }

    @Test
    void codeIsEightCharactersAndTenMinutes() {
        var issued = links.issueCode(me);
        assertThat(issued.code()).hasSize(8);
        assertThat(issued.expiresAt()).isBetween(LocalDateTime.now().plusMinutes(9), LocalDateTime.now().plusMinutes(11));
    }

    @Test
    void codeWorksOnceAndNewCodeReplacesOld() {
        String first = links.issueCode(me).code();
        String second = links.issueCode(me).code();
        assertThat(links.pair(first, DeviceSource.ANDROID, "Pixel")).isEmpty();
        Optional<String> token = links.pair(second, DeviceSource.ANDROID, "Pixel");
        assertThat(token).isPresent();
        assertThat(links.pair(second, DeviceSource.ANDROID, "Pixel")).isEmpty();
        assertThat(codes.count()).isZero();
        DeviceToken saved = tokens.findAllByOwnerOrderByCreatedAtDesc(me).getFirst();
        assertThat(saved.getTokenHash()).isNotEqualTo(token.get());
        assertThat(saved.getSource()).isEqualTo(DeviceSource.ANDROID);
    }

    @Test
    void expiredCodeIsRejected() {
        String code = links.issueCode(me).code();
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE device_link_code SET expires_at = DATEADD('MINUTE', -1, CURRENT_TIMESTAMP)").executeUpdate();
        entityManager.clear();
        assertThat(links.pair(code, DeviceSource.ANDROID, "Pixel")).isEmpty();
    }

    @Test
    void pageNeedsAgreementForCode() throws Exception {
        mvc.perform(get("/my/devices").with(DeviceTestSupport.login(me)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("등록한 구독 서비스의 앱·사이트를 날짜별로 몇 분, 몇 번 썼는지만 받아요.")));
        mvc.perform(post("/my/devices/link-code").with(DeviceTestSupport.login(me)).with(csrf()))
                .andExpect(redirectedUrl("/my/devices"))
                .andExpect(flash().attribute("error", "수집 항목에 동의해 주세요."));
        mvc.perform(post("/my/devices/link-code").with(DeviceTestSupport.login(me)).with(csrf()).param("agree", "true"))
                .andExpect(redirectedUrl("/my/devices"))
                .andExpect(flash().attributeExists("linkCode"));
    }

    @Test
    void devicePagesNeedCsrfAndLogin() throws Exception {
        mvc.perform(get("/my/devices")).andExpect(status().is3xxRedirection());
        mvc.perform(post("/my/devices/link-code").with(DeviceTestSupport.login(me)).param("agree", "true"))
                .andExpect(status().isForbidden());
    }

    @Test
    void revokeOwnDeviceAndOptionallyDeleteUsage() throws Exception {
        String code = links.issueCode(me).code();
        links.pair(code, DeviceSource.ANDROID, "Pixel");
        DeviceToken device = tokens.findAllByOwnerOrderByCreatedAtDesc(me).getFirst();
        UserSubscription netflix = DeviceTestSupport.subscribe(userSubscriptions, me, DeviceTestSupport.service(subscriptions, "netflix"));
        DailyUsage usage = new DailyUsage(netflix, LocalDate.now(), DeviceSource.ANDROID);
        usage.overwrite(30, 2);
        usages.save(usage);

        AppUser other = DeviceTestSupport.user(users, "device-other");
        mvc.perform(post("/my/devices/{id}/revoke", device.getId()).with(DeviceTestSupport.login(other)).with(csrf()))
                .andExpect(status().isNotFound());

        mvc.perform(get("/my/devices").with(DeviceTestSupport.login(me)))
                .andExpect(content().string(containsString("안드로이드 앱에서 받은 기록도 모두 지우기")));
        mvc.perform(post("/my/devices/{id}/revoke", device.getId()).with(DeviceTestSupport.login(me)).with(csrf())
                        .param("deleteUsage", "true"))
                .andExpect(redirectedUrl("/my/devices"))
                .andExpect(flash().attribute("message", "기기 연결을 해제했어요."));
        entityManager.flush();
        entityManager.clear();
        assertThat(tokens.findById(device.getId()).orElseThrow().getRevokedAt()).isNotNull();
        assertThat(usages.count()).isZero();
    }
}
