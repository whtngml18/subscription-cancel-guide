package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.GuideDevice;
import com.whtngml.subscription_cancel_guide.domain.GuideMode;
import com.whtngml.subscription_cancel_guide.domain.PaymentGuide;
import com.whtngml.subscription_cancel_guide.domain.PaymentRoute;
import com.whtngml.subscription_cancel_guide.repository.PaymentGuideRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

// Google Play 해지 화면은 모든 서비스가 같으므로, 서비스별 안내가 없으면 공통 안내를 보여 준다
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GooglePlayCommonGuideTest {

    @Autowired MockMvc mvc;
    @Autowired SubscriptionRepository services;
    @Autowired PaymentGuideRepository paymentGuides;

    /** 해지 탭의 Google Play 칸만 잘라 낸다 (해지 탭이 먼저 나오고 환불 탭이 뒤에 나온다) */
    private String cancelGooglePanel(String slug) throws Exception {
        String html = mvc.perform(get("/guide/" + slug)).andReturn().getResponse().getContentAsString();
        int start = html.indexOf("data-route-panel=\"GOOGLE\"");
        int end = html.indexOf("data-route-panel=", start + 10);
        return html.substring(start, end);
    }

    @Test
    void everyServiceGetsTheCommonGooglePlaySteps() throws Exception {
        String panel = cancelGooglePanel("netflix");
        assertTrue(panel.contains("Google Play에서 넷플릭스 정기 결제 취소"), panel);
        assertTrue(panel.contains("결제 및 정기 결제"));
        assertTrue(panel.contains("정기 결제 취소"));
        assertTrue(panel.contains("모든 서비스 공통"));
        assertTrue(panel.contains("https://support.google.com/googleplay/answer/7018481"));
        assertFalse(panel.contains("이 결제 경로의 해지 안내를 준비하고 있어요"));
        // 서비스 이름이 바뀌어 들어간다
        assertTrue(cancelGooglePanel("melon").contains("Google Play에서 멜론 정기 결제 취소"));
    }

    @Test
    void serviceSpecificGuideReplacesTheCommonOne() throws Exception {
        PaymentGuide own = new PaymentGuide(services.findBySlug("netflix").orElseThrow());
        own.update(PaymentRoute.GOOGLE, GuideMode.CANCEL, GuideDevice.ANDROID, "넷플릭스 전용 안내",
                "넷플릭스 앱에서 계정으로 들어가요.", null, null, LocalDate.now());
        paymentGuides.save(own);
        String panel = cancelGooglePanel("netflix");
        assertTrue(panel.contains("넷플릭스 전용 안내"));
        assertFalse(panel.contains("모든 서비스 공통"));
    }
}
