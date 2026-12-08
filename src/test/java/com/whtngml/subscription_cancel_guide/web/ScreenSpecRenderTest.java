package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.GuideStep;
import com.whtngml.subscription_cancel_guide.repository.GuideStepRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

// 화면 명세(ScreenSpec)가 있으면 새 그림, 없으면 지금 그림(휴대폰 틀 + 줄)으로 그린다
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ScreenSpecRenderTest {

    @Autowired MockMvc mvc;
    @Autowired SubscriptionRepository services;
    @Autowired GuideStepRepository steps;

    private String page(String slug) throws Exception {
        return mvc.perform(get("/guide/" + slug)).andReturn().getResponse().getContentAsString();
    }

    @Test
    void stepWithScreenSpecUsesNewPicture() throws Exception {
        GuideStep step = new GuideStep(services.findBySlug("tving").orElseThrow(), 1, "MY", "이용권", "middle", "이용권을 눌러요.", null);
        step.updateScreenSpec("""
                {"frame":"PHONE_IOS","screenType":"SETTINGS","header":{"title":"MY","back":true},
                 "parts":[{"kind":"ROW","label":"프로필 관리","cell":"r1c1"},{"kind":"ROW","label":"이용권","cell":"r2c1","target":true},
                          {"kind":"TOGGLE","label":"알림","cell":"r3c1"}],
                 "tabBar":{"items":["홈","검색","MY"],"active":"MY"}}
                """);
        steps.save(step);
        String html = page("tving");
        assertTrue(html.contains("screen-spec frame-phone_ios"), "새 그림 틀");
        assertTrue(html.contains("screen-back"), "뒤로가기");
        assertTrue(html.contains("프로필 관리") && html.contains("screen-part part-toggle"), "부품");
        assertTrue(html.contains("is-target") && html.contains("&gt; 이용권"), "누를 곳 강조");
        assertTrue(html.contains("screen-tab is-active"), "아래 탭");
        assertTrue(html.contains("안내용 예시 화면. MY 화면에서 이용권을(를) 누르세요"), "화면 읽기 설명");
    }

    @Test
    void brokenSpecFallsBackToCurrentPicture() throws Exception {
        GuideStep step = new GuideStep(services.findBySlug("tving").orElseThrow(), 1, "MY", "이용권", "middle", "이용권을 눌러요.", null);
        step.updateScreenSpec("{broken");
        steps.save(step);
        String html = page("tving");
        assertTrue(html.contains("mini-phone"));
    }

    @Test
    void googlePlayCommonGuideIsDrawnWithAndroidFrame() throws Exception {
        String html = page("netflix");
        int start = html.indexOf("data-route-panel=\"GOOGLE\"");
        String panel = html.substring(start, html.indexOf("data-route-panel=", start + 10));
        assertTrue(panel.contains("screen-spec frame-phone_android"), panel);
        assertTrue(panel.contains("screen-action is-target"), "위쪽 프로필 아이콘 강조");
        assertTrue(panel.contains("정기 결제 취소"));
    }
}
