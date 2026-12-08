package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.ai.StepParseException;
import com.whtngml.subscription_cancel_guide.ai.StepParser;
import com.whtngml.subscription_cancel_guide.domain.CancelChannel;
import com.whtngml.subscription_cancel_guide.domain.GuideDevice;
import com.whtngml.subscription_cancel_guide.domain.GuideMode;
import com.whtngml.subscription_cancel_guide.domain.PaymentRoute;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.SubmissionScreenshot;
import com.whtngml.subscription_cancel_guide.dto.AiStep;
import com.whtngml.subscription_cancel_guide.dto.AiStepsResult;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionScreenshotRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 해지 안내 그림은 사용자 미리보기 대신 관리자 검토 화면에서 만든다 (설계 2026-12-08-guide-picture-design.md 3장)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminPictureGenerationTest {

    @Autowired MockMvc mvc;
    @Autowired SubmissionRepository submissions;
    @Autowired SubmissionScreenshotRepository screenshots;
    @MockitoBean StepParser parser;

    private Submission pending() {
        Submission submission = submissions.save(new Submission("그림 테스트", "홈에서 오른쪽 위 프로필을 눌러요.\n멤버십 해지를 눌러요.",
                null, Set.of(CancelChannel.APP), null, null));
        submission.recordGuideContext(GuideMode.CANCEL, PaymentRoute.WEBSITE, GuideDevice.ANDROID, null);
        return submission;
    }

    private static AiStepsResult twoSteps() {
        return new AiStepsResult("그림 테스트", List.of(
                new AiStep(1, "홈", "프로필", "top-right", List.of(), null, null),
                new AiStep(2, "프로필", "멤버십 해지", "middle", List.of("알림"), null, null)));
    }

    @Test
    void submitPageHasNoAiPreview() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        mvc.perform(get("/submit"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/submit/preview"))))
                .andExpect(content().string(not(containsString("AI 안내 그림 미리보기"))));
        mvc.perform(post("/submit/preview").with(csrf()).param("serviceName", "x").param("rawText", "설정에서 해지를 눌러요 열 글자"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminGeneratesPictureFromTextAndContext() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenReturn(twoSteps());
        Submission submission = pending();

        mvc.perform(get("/admin/submissions/{id}", submission.getId()))
                .andExpect(content().string(containsString("그림 만들기")));
        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()))
                .andExpect(redirectedUrl("/admin/submissions/" + submission.getId()))
                .andExpect(flash().attributeExists("message"));

        assertNotNull(submissions.findById(submission.getId()).orElseThrow().getAiStepsJson());
        // AI에는 제보 환경(해지 방법 / 공식 웹사이트 / 안드로이드)을 글 앞에 붙여 보낸다
        verify(parser).parse(eq("그림 테스트"), org.mockito.ArgumentMatchers.startsWith("[제보 환경: "), eq(List.of()));
        mvc.perform(get("/admin/submissions/{id}", submission.getId()))
                .andExpect(content().string(containsString("멤버십 해지")))
                .andExpect(content().string(containsString("다시 만들기")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void attachedScreenshotsAreSentInOrder() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenReturn(twoSteps());
        Submission submission = pending();
        screenshots.save(new SubmissionScreenshot(submission, 2, new byte[]{2}));
        screenshots.save(new SubmissionScreenshot(submission, 1, new byte[]{1}));

        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()));

        verify(parser).parse(anyString(), anyString(), org.mockito.ArgumentMatchers.argThat(images ->
                images.size() == 2 && images.get(0)[0] == 1 && images.get(1)[0] == 2));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void failureKeepsPreviousStepsAndShowsReason() throws Exception {
        when(parser.isAvailable()).thenReturn(true);
        when(parser.parse(anyString(), anyString(), anyList())).thenThrow(new StepParseException("AI 응답을 읽지 못했어요."));
        Submission submission = pending();

        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()))
                .andExpect(flash().attribute("error", "AI 응답을 읽지 못했어요."));
        assertNull(submissions.findById(submission.getId()).orElseThrow().getAiStepsJson());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void buttonHiddenWithoutAi() throws Exception {
        when(parser.isAvailable()).thenReturn(false);
        Submission submission = pending();
        mvc.perform(get("/admin/submissions/{id}", submission.getId()))
                .andExpect(content().string(not(containsString("그림 만들기"))));
        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()))
                .andExpect(flash().attributeExists("error"));
        assertTrue(submissions.findById(submission.getId()).orElseThrow().getAiStepsJson() == null);
        assertEquals(0, screenshots.findOrders(submission.getId()).size());
    }

    @Test
    void regularUsersCannotGenerate() throws Exception {
        Submission submission = pending();
        mvc.perform(post("/admin/submissions/{id}/ai-steps", submission.getId()).with(csrf()))
                .andExpect(redirectedUrl("/admin/login"));
    }
}
