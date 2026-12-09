package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.domain.CancelChannel;
import com.whtngml.subscription_cancel_guide.domain.GuideCapture;
import com.whtngml.subscription_cancel_guide.domain.GuideDevice;
import com.whtngml.subscription_cancel_guide.domain.GuideMode;
import com.whtngml.subscription_cancel_guide.domain.GuideStep;
import com.whtngml.subscription_cancel_guide.domain.PaymentRoute;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.dto.AiStep;
import com.whtngml.subscription_cancel_guide.dto.GuideStepForm;
import com.whtngml.subscription_cancel_guide.dto.PaymentGuideForm;
import com.whtngml.subscription_cancel_guide.dto.StepCapture;
import com.whtngml.subscription_cancel_guide.repository.GuideCaptureRepository;
import com.whtngml.subscription_cancel_guide.repository.GuideStepRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.service.GuideAdminService;
import com.whtngml.subscription_cancel_guide.service.PaymentGuideService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 안내 캡처 빼기와 안 쓰는 캡처 정리 (설계 2026-12-09-step-capture-design.md 6장)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(roles = "ADMIN")
class StepCaptureCleanupTest {

    @Autowired MockMvc mvc;
    @Autowired GuideCaptureRepository captures;
    @Autowired GuideStepRepository steps;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired SubmissionRepository submissions;
    @Autowired GuideAdminService guideAdminService;
    @Autowired PaymentGuideService paymentGuideService;
    @Autowired EntityManager entityManager;

    private Long capture() {
        return captures.save(new GuideCapture(new byte[]{1, 2, 3})).getId();
    }

    private Subscription netflix() {
        return subscriptions.findBySlug("netflix").orElseThrow();
    }

    private List<GuideStep> netflixSteps() {
        return steps.findAllBySubscriptionOrderByStepOrderAsc(netflix()).stream()
                .sorted(Comparator.comparingInt(GuideStep::getStepOrder)).toList();
    }

    private void refresh() {
        entityManager.flush();
        entityManager.clear();
    }

    private static GuideStepForm form(int order) {
        GuideStepForm form = new GuideStepForm();
        form.setStepOrder(order);
        form.setScreenName("설정");
        form.setTargetLabel("해지");
        form.setPosition("middle");
        return form;
    }

    @Test
    void replaceStepsDeletesUnusedCaptures() {
        Long old = capture();
        netflixSteps().getFirst().attachCapture(old);
        refresh();

        guideAdminService.replaceSteps(netflix().getId(), List.of(form(1)));
        refresh();

        assertFalse(captures.existsById(old));
    }

    @Test
    void deleteStepAndSubscriptionDeleteCaptures() {
        Long first = capture();
        Long second = capture();
        List<GuideStep> current = netflixSteps();
        current.get(0).attachCapture(first);
        current.get(1).attachCapture(second);
        refresh();

        guideAdminService.deleteStep(netflix().getId(), netflixSteps().get(0).getId());
        refresh();
        assertFalse(captures.existsById(first));
        assertTrue(captures.existsById(second));

        Long payment = capture();
        Submission report = netflixReport();
        paymentGuideService.publishReport(report, List.of(step().withCapture(StepCapture.ofId(payment))));
        refresh();
        guideAdminService.deleteSubscription(netflix().getId());
        refresh();
        assertFalse(captures.existsById(second));
        assertFalse(captures.existsById(payment));
    }

    @Test
    void removingOneStepKeepsOther() throws Exception {
        Long first = capture();
        Long second = capture();
        List<GuideStep> current = netflixSteps();
        current.get(0).attachCapture(first);
        current.get(1).attachCapture(second);
        refresh();
        Long subscriptionId = netflix().getId();
        Long stepId = netflixSteps().get(0).getId();

        mvc.perform(post("/admin/guides/{id}/steps/{stepId}/remove-capture", subscriptionId, stepId).with(csrf()))
                .andExpect(redirectedUrl("/admin/guides/" + subscriptionId + "/steps/" + stepId + "/edit"))
                .andExpect(flash().attribute("message", "캡처를 빼고 그림으로 보여 줘요."));
        refresh();

        assertNull(netflixSteps().get(0).getCaptureId());
        mvc.perform(get("/captures/{id}", first)).andExpect(status().isNotFound());
        mvc.perform(get("/captures/{id}", second)).andExpect(status().isOk());
    }

    @Test
    void formCaptureIdIsIgnored() throws Exception {
        Long kept = capture();
        GuideStep first = netflixSteps().getFirst();
        first.attachCapture(kept);
        refresh();
        Long subscriptionId = netflix().getId();
        GuideStep step = netflixSteps().getFirst();

        mvc.perform(post("/admin/guides/{id}/steps/{stepId}/edit", subscriptionId, step.getId()).with(csrf())
                        .param("stepOrder", String.valueOf(step.getStepOrder())).param("screenName", "홈")
                        .param("targetLabel", "프로필 아이콘").param("position", "top-right").param("captureId", "999"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/admin/guides/{id}/steps/new", subscriptionId).with(csrf())
                        .param("stepOrder", "9").param("screenName", "끝").param("targetLabel", "확인")
                        .param("position", "bottom").param("captureId", "999"))
                .andExpect(status().is3xxRedirection());
        refresh();

        List<GuideStep> after = netflixSteps();
        assertEquals(kept, after.getFirst().getCaptureId());
        assertNull(after.getLast().getCaptureId());
    }

    @Test
    void publishReportReplacesOldCaptures() {
        Long first = capture();
        Long second = capture();
        paymentGuideService.publishReport(netflixReport(), List.of(step().withCapture(StepCapture.ofId(first))));
        refresh();
        paymentGuideService.publishReport(netflixReport(), List.of(step().withCapture(StepCapture.ofId(second))));
        refresh();

        assertFalse(captures.existsById(first));
        assertTrue(captures.existsById(second));
    }

    @Test
    void paymentGuideSaveDeletesRemovedGuideCaptures() {
        Long android = capture();
        Long desktop = capture();
        paymentGuideService.publishReport(netflixReport(GuideDevice.ANDROID), List.of(step().withCapture(StepCapture.ofId(android))));
        paymentGuideService.publishReport(netflixReport(GuideDevice.DESKTOP), List.of(step().withCapture(StepCapture.ofId(desktop))));
        refresh();

        PaymentGuideForm form = paymentGuideService.form(netflix().getId());
        form.getRows().removeIf(row -> row.getDevice() == GuideDevice.ANDROID);
        paymentGuideService.save(netflix().getId(), form);
        refresh();

        assertFalse(captures.existsById(android));
        assertTrue(captures.existsById(desktop));
    }

    @Test
    void stepFormShowsRemoveButton() throws Exception {
        Long id = capture();
        netflixSteps().getFirst().attachCapture(id);
        refresh();
        GuideStep step = netflixSteps().getFirst();

        mvc.perform(get("/admin/guides/{id}/steps/{stepId}/edit", netflix().getId(), step.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/captures/" + id)))
                .andExpect(content().string(containsString("/steps/" + step.getId() + "/remove-capture")));
    }

    private static AiStep step() {
        return new AiStep(1, "계정", "멤버십 해지", "middle", List.of(), null, null);
    }

    private Submission netflixReport() {
        return netflixReport(GuideDevice.ANDROID);
    }

    private Submission netflixReport(GuideDevice device) {
        Submission report = submissions.save(new Submission("넷플릭스", "계정에서 멤버십 해지를 눌러요.", null,
                Set.of(CancelChannel.APP), null, null));
        report.recordGuideContext(GuideMode.CANCEL, PaymentRoute.WEBSITE, device, null);
        report.approve(netflix());
        entityManager.flush();
        return report;
    }
}
