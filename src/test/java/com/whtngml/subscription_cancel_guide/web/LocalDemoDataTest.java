package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.SubmissionStatus;
import com.whtngml.subscription_cancel_guide.repository.AppUserRepository;
import com.whtngml.subscription_cancel_guide.repository.ContactInquiryRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionPlanRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// local-test 프로필의 시연용 데이터. 로컬 비밀값 파일의 실제 메일 설정은 쓰지 않도록 비운다.
@SpringBootTest(properties = {"SMTP_HOST=", "EMAIL_NOTIFICATIONS_ENABLED=false", "GOOGLE_CLIENT_ID=", "GOOGLE_CLIENT_SECRET="})
@AutoConfigureMockMvc
@ActiveProfiles("local-test")
class LocalDemoDataTest {

    @Autowired MockMvc mvc;
    @Autowired SubscriptionRepository services;
    @Autowired SubscriptionPlanRepository plans;
    @Autowired SubmissionRepository submissions;
    @Autowired ContactInquiryRepository contacts;
    @Autowired AppUserRepository users;
    @Autowired UserSubscriptionRepository userSubscriptions;

    @Test
    void calculatorSaveReturnsToImportAfterLogin() throws Exception {
        // 계산기 저장 카드 → 로그인 → 고른 요금제 그대로 저장 화면으로 돌아온다
        Long planId = plans.findAllByActiveTrue().get(0).getId();
        String target = "/my/subscriptions/import?planIds=" + planId;
        MockHttpSession session = new MockHttpSession();
        mvc.perform(get(target).session(session)).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/local-test/login").with(csrf()).session(session))
                .andExpect(redirectedUrl(target + "&continue")); // Spring Security가 저장한 요청 표시
        mvc.perform(get(target).session(session)).andExpect(status().isOk());
    }

    @Test
    void demoDataCoversEveryFlow() throws Exception {
        // 서비스 찾기 → 가이드 → 계산기
        assertEquals(10, services.count());
        assertTrue(plans.findAllByActiveTrue().size() >= 12);
        mvc.perform(get("/services")).andExpect(content().string(containsString("유튜브 프리미엄")));
        mvc.perform(get("/guide/coupang-wow")).andExpect(status().isOk())
                .andExpect(content().string(containsString("시연용 예시 안내예요")));
        mvc.perform(get("/calculator")).andExpect(content().string(containsString("시연용 스탠다드")));

        // 제보 → 관리자 검토, 문의 → 관리자 처리
        assertEquals(3, submissions.countByStatus(SubmissionStatus.PENDING));
        assertEquals(5, contacts.count());

        // 내 구독·알림: 로컬 테스트 계정으로 로그인하면 구독 5개(해지 1개 포함)가 생긴다
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/local-test/login").with(csrf()).session(session))
                .andExpect(redirectedUrl("/my/subscriptions"));
        Long ownerId = users.findByProviderAndProviderUserId("local-test", "preview-user").orElseThrow().getId();
        assertEquals(5, userSubscriptions.findAllByOwner_IdOrderByNextBillingDateAsc(ownerId).size());
        mvc.perform(get("/my/subscriptions").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("ChatGPT Plus")));
        // 로그인하면 상단 메뉴의 "로그인"이 "내 정보"로 바뀐다
        mvc.perform(get("/guide/netflix").session(session))
                .andExpect(content().string(containsString(">내 정보</a>")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(">로그인</a>"))));
    }
}
