package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.ai.PrivacyBoxClient;
import com.whtngml.subscription_cancel_guide.domain.CancelChannel;
import com.whtngml.subscription_cancel_guide.domain.GuideDevice;
import com.whtngml.subscription_cancel_guide.domain.GuideMode;
import com.whtngml.subscription_cancel_guide.domain.GuideStep;
import com.whtngml.subscription_cancel_guide.domain.PaymentGuide;
import com.whtngml.subscription_cancel_guide.domain.PaymentRoute;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.SubmissionScreenshot;
import com.whtngml.subscription_cancel_guide.mask.OcrReader;
import com.whtngml.subscription_cancel_guide.mask.ScreenshotMasker;
import com.whtngml.subscription_cancel_guide.repository.GuideCaptureRepository;
import com.whtngml.subscription_cancel_guide.repository.GuideStepRepository;
import com.whtngml.subscription_cancel_guide.repository.PaymentGuideRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionScreenshotRepository;
import com.whtngml.subscription_cancel_guide.service.StepCaptureService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 승인할 때 "캡처로 보여 주기" 계획으로 안내용 이미지를 만들어 단계에 붙인다 (설계 2026-12-09-step-capture-design.md 2장 3)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(roles = "ADMIN")
class StepCaptureApprovalTest {

    @Autowired MockMvc mvc;
    @Autowired SubmissionRepository submissions;
    @Autowired SubmissionScreenshotRepository screenshots;
    @Autowired GuideCaptureRepository captures;
    @Autowired GuideStepRepository steps;
    @Autowired PaymentGuideRepository paymentGuides;
    @Autowired StepCaptureService stepCaptures;
    @Autowired ScreenshotMasker masker;
    @Autowired EntityManager entityManager;
    @MockitoBean OcrReader ocr;
    @MockitoBean PrivacyBoxClient privacy;

    private byte[] original;

    // 넷플릭스(예시 데이터에 있는 서비스) 제보: 1단계에 1번 캡처, 가림 끝, 누를 곳 계획 저장
    private Submission planned(boolean guideContext) throws Exception {
        Submission submission = submissions.save(new Submission("넷플릭스", "계정에서 멤버십 해지를 눌러요.", null,
                Set.of(CancelChannel.APP), null, null));
        if (guideContext) submission.recordGuideContext(GuideMode.CANCEL, PaymentRoute.WEBSITE, GuideDevice.ANDROID, null);
        submission.updateAiSteps("""
                {"service":"넷플릭스","steps":[
                  {"order":1,"screen":"계정","target":"멤버십 해지","position":"middle","image":1},
                  {"order":2,"screen":"해지","target":"확인","position":"bottom"}
                ]}
                """);
        original = AdminStepCaptureTest.jpeg();
        SubmissionScreenshot screenshot = new SubmissionScreenshot(submission, 1, original);
        screenshot.markMasked("[]");
        screenshots.saveAndFlush(screenshot);
        stepCaptures.savePlan(submission.getId(), 0, 20, 100, 120, 40, screenshot.getVersion(), true);
        entityManager.flush();
        return submission;
    }

    private void approveExisting(Submission submission, boolean importSteps) throws Exception {
        mvc.perform(post("/admin/submissions/{id}/approve-existing", submission.getId()).with(csrf())
                        .param("importAiSteps", String.valueOf(importSteps)))
                .andExpect(status().is3xxRedirection());
        entityManager.flush();
        entityManager.clear();
    }

    private List<GuideStep> netflixSteps() {
        return steps.findAll().stream().filter(step -> step.getSubscription().getSlug().equals("netflix"))
                .sorted(Comparator.comparingInt(GuideStep::getStepOrder)).toList();
    }

    @Test
    void approveAttachesCaptureToGuideStep() throws Exception {
        Submission submission = planned(false);
        approveExisting(submission, true);

        List<GuideStep> guideSteps = netflixSteps();
        Long captureId = guideSteps.get(0).getCaptureId();
        assertNotNull(captureId);
        assertNull(guideSteps.get(1).getCaptureId());
        byte[] image = mvc.perform(get("/captures/{id}", captureId)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertFalse(Arrays.equals(original, image));
        assertTrue(screenshots.findOrders(submission.getId()).isEmpty());
    }

    @Test
    void approveToPaymentGuideKeepsOnlyId() throws Exception {
        Submission submission = planned(true);
        approveExisting(submission, true);

        PaymentGuide guide = paymentGuides.findAll().stream()
                .filter(item -> item.getSubscription().getSlug().equals("netflix") && item.getIllustrationJson() != null)
                .findFirst().orElseThrow();
        assertTrue(guide.getIllustrationJson().contains("\"capture\":{\"id\":"), guide.getIllustrationJson());
        assertFalse(guide.getIllustrationJson().contains("\"plan\""));
        assertEquals(1, captures.count());
    }

    @Test
    void skipsWhenMasksChangedAfterPlan() throws Exception {
        Submission submission = planned(false);
        masker.addManual(submission.getId(), 1, 200, 300, 40, 40);
        entityManager.flush();

        mvc.perform(post("/admin/submissions/{id}/approve-existing", submission.getId()).with(csrf())
                        .param("importAiSteps", "true"))
                .andExpect(flash().attribute("message",
                        containsString(" 캡처 1개는 가린 곳이 바뀌어 다시 확인이 필요해서 빼고 승인했어요.")));
        entityManager.flush();
        entityManager.clear();
        assertNull(netflixSteps().get(0).getCaptureId());
        assertEquals(0, captures.count());
    }

    @Test
    void noImportCreatesNoCapture() throws Exception {
        Submission submission = planned(false);
        approveExisting(submission, false);
        assertEquals(0, captures.count());
    }
}
