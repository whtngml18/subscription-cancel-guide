package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.GuideCapture;
import com.whtngml.subscription_cancel_guide.domain.GuideStep;
import com.whtngml.subscription_cancel_guide.repository.GuideCaptureRepository;
import com.whtngml.subscription_cancel_guide.repository.GuideStepRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 승인 때 만든 안내용 캡처를 공개 주소로 보내고, 안내 단계에 그림 대신 보여 준다 (설계 2026-12-09-step-capture-design.md)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CaptureDisplayTest {

    @Autowired MockMvc mvc;
    @Autowired GuideCaptureRepository captures;
    @Autowired GuideStepRepository steps;

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, 1, 2, 3};

    @Test
    void servesCaptureWithCacheHeaders() throws Exception {
        GuideCapture capture = captures.save(new GuideCapture(JPEG));
        mvc.perform(get("/captures/{id}", capture.getId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(header().string("Cache-Control", "max-age=31536000, public, immutable"))
                .andExpect(content().bytes(JPEG));
        mvc.perform(get("/captures/{id}", capture.getId() + 1000)).andExpect(status().isNotFound());
    }

    @Test
    void guidePageShowsCaptureStep() throws Exception {
        GuideCapture capture = captures.save(new GuideCapture(JPEG));
        GuideStep last = steps.findAll().stream()
                .filter(step -> step.getSubscription().getSlug().equals("netflix"))
                .max(Comparator.comparingInt(GuideStep::getStepOrder)).orElseThrow();
        last.attachCapture(capture.getId());
        steps.flush();

        mvc.perform(get("/guide/netflix"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/captures/" + capture.getId())))
                .andExpect(content().string(containsString("실제 화면 캡처 · 개인정보는 가렸어요")))
                .andExpect(content().string(containsString("실제 화면 캡처. 계정 화면에서 멤버십 해지을(를) 누르세요")))
                // 캡처가 없는 단계는 예전 그림 그대로
                .andExpect(content().string(containsString("mini-phone")));
        mvc.perform(get("/guide/tving"))
                .andExpect(content().string(not(containsString("/captures/"))));
    }
}
