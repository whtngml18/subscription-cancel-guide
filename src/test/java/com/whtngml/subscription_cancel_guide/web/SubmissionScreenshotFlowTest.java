package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionScreenshotRepository;
import com.whtngml.subscription_cancel_guide.service.SubmissionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SubmissionScreenshotFlowTest {
    @Autowired MockMvc mvc;
    @Autowired SubmissionRepository submissions;
    @Autowired SubmissionScreenshotRepository screenshots;
    @Autowired SubmissionService submissionService;
    @Autowired com.whtngml.subscription_cancel_guide.mask.ScreenshotMasker masker;
    @MockitoBean com.whtngml.subscription_cancel_guide.mask.OcrReader ocr;
    @MockitoBean com.whtngml.subscription_cancel_guide.ai.PrivacyBoxClient privacy;

    @Test
    void storesOrderedScreenshotsForAdminAndRemovesOnRejection() throws Exception {
        mvc.perform(multipart("/submit").file(screenshot(90)).file(screenshot(120))
                        .param("serviceName", "캡처 서비스").param("rawText", "설정에서 구독 관리를 눌러 주세요.")
                        .param("aiStepsJson", """
                                {"service":"캡처 서비스","steps":[{"order":1,"screen":"설정","target":"구독 관리",
                                "position":"middle","image":2,"note":"캡처에는 관리 메뉴로 표시"}]}
                                """).with(csrf()))
                .andExpect(redirectedUrl("/submit/done"));
        var submission = submissions.findAll().stream().filter(s -> s.getServiceName().equals("캡처 서비스"))
                .findFirst().orElseThrow();
        var id = submission.getId();
        // 사용자가 보낸 AI 단계는 무시한다. 단계와 그림은 관리자가 검토 화면에서 만든다
        org.junit.jupiter.api.Assertions.assertNull(submission.getAiStepsJson());
        submission.updateAiSteps("""
                {"service":"캡처 서비스","steps":[{"order":1,"screen":"설정","target":"구독 관리",
                "position":"middle","otherMenus":[],"image":2,"note":"캡처에는 관리 메뉴로 표시"}]}
                """);
        submissions.flush();
        String path = "/admin/submissions/" + id + "/screenshots/2";
        mvc.perform(get(path)).andExpect(status().is3xxRedirection());
        mvc.perform(get(path).with(user("regular").roles("USER"))).andExpect(status().isForbidden());
        // 자동 가리기 전에는 그림을 보내지 않는다 (원본이 보이면 안 된다)
        mvc.perform(get(path).with(user("admin").roles("ADMIN"))).andExpect(status().isNotFound());
        mvc.perform(get("/admin/submissions/{id}", id).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("개인정보 가리는 중")));

        org.mockito.Mockito.when(privacy.findBoxes(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt())).thenReturn(java.util.List.of(new com.whtngml.subscription_cancel_guide.mask.MaskBox(
                10, 10, 30, 30, com.whtngml.subscription_cancel_guide.domain.MaskKind.NAME,
                com.whtngml.subscription_cancel_guide.domain.MaskSource.AI, false)));
        for (Long screenshotId : masker.pendingIds(10)) masker.processOne(screenshotId);
        byte[] original = screenshots.findBySubmissionIdAndImageOrder(id, 2).orElseThrow().getData();

        var image = mvc.perform(get(path).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().contentType("image/jpeg")).andReturn().getResponse().getContentAsByteArray();
        org.junit.jupiter.api.Assertions.assertFalse(java.util.Arrays.equals(original, image));
        mvc.perform(get("/admin/submissions/{id}", id).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString(path)))
                .andExpect(content().string(containsString("가림 끝 · 네모 1개")))
                .andExpect(content().string(containsString(path + "/masks")))
                .andExpect(content().string(containsString("캡처에는 관리 메뉴로 표시")));
        mvc.perform(post("/admin/submissions/{id}/reject", id).with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        mvc.perform(get(path).with(user("admin").roles("ADMIN"))).andExpect(status().isNotFound());
    }

    @Test
    void deletesAtCutoffAndKeepsSubmission() throws Exception {
        mvc.perform(multipart("/submit").file(screenshot(90)).param("serviceName", "만료 캡처 서비스")
                        .param("rawText", "설정에서 구독 관리를 눌러 주세요.").with(csrf()))
                .andExpect(redirectedUrl("/submit/done"));
        var submission = submissions.findAll().stream().filter(s -> s.getServiceName().equals("만료 캡처 서비스"))
                .findFirst().orElseThrow();
        submissionService.deleteExpiredScreenshots(submission.getCreatedAt().minusSeconds(1));
        org.assertj.core.api.Assertions.assertThat(screenshots.findOrders(submission.getId())).containsExactly(1);
        submissionService.deleteExpiredScreenshots(submission.getCreatedAt().plusSeconds(1));
        submissionService.deleteExpiredScreenshots(submission.getCreatedAt().plusSeconds(1));
        org.assertj.core.api.Assertions.assertThat(screenshots.findOrders(submission.getId())).isEmpty();
        org.assertj.core.api.Assertions.assertThat(submissions.existsById(submission.getId())).isTrue();
    }

    @Test
    void approvingExistingServiceDeletesItsSubmissionScreenshots() throws Exception {
        mvc.perform(multipart("/submit").file(screenshot(90)).param("serviceName", "넷플릭스")
                        .param("rawText", "설정에서 구독 관리를 눌러 주세요.").with(csrf()))
                .andExpect(redirectedUrl("/submit/done"));
        var submission = submissions.findAll().stream().filter(s -> s.getServiceName().equals("넷플릭스"))
                .findFirst().orElseThrow();
        org.assertj.core.api.Assertions.assertThat(screenshots.findOrders(submission.getId())).containsExactly(1);
        mvc.perform(post("/admin/submissions/{id}/approve-existing", submission.getId())
                        .with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        org.assertj.core.api.Assertions.assertThat(screenshots.findOrders(submission.getId())).isEmpty();
    }

    @Test
    void invalidScreenshotReturnsToForm() throws Exception {
        var invalid = new MockMultipartFile("screenshots", "fake.png", "image/png", new byte[]{1, 2, 3});
        mvc.perform(multipart("/submit").file(invalid).param("serviceName", "캡처 서비스")
                        .param("rawText", "설정에서 구독 관리를 눌러 주세요.").with(csrf()))
                .andExpect(status().isOk()).andExpect(model().attributeHasFieldErrors("form", "screenshots"))
                .andExpect(content().string(containsString("캡처를 다시 골라 주세요")));
    }

    private MockMultipartFile screenshot(int height) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(60, height, BufferedImage.TYPE_INT_RGB), "png", bytes);
        return new MockMultipartFile("screenshots", "screen.png", "image/png", bytes.toByteArray());
    }
}
