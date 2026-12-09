package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.ai.PrivacyBoxClient;
import com.whtngml.subscription_cancel_guide.domain.CancelChannel;
import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.SubmissionScreenshot;
import com.whtngml.subscription_cancel_guide.mask.MaskBox;
import com.whtngml.subscription_cancel_guide.mask.MaskBoxesJson;
import com.whtngml.subscription_cancel_guide.mask.OcrReader;
import com.whtngml.subscription_cancel_guide.mask.OcrWord;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionScreenshotRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 관리자 "가리기 고치기" 화면 (설계 2026-12-09-screenshot-auto-mask-design.md 5.2)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(roles = "ADMIN")
class AdminScreenshotMaskTest {

    @Autowired MockMvc mvc;
    @Autowired SubmissionRepository submissions;
    @Autowired SubmissionScreenshotRepository screenshots;
    @Autowired MaskBoxesJson masksJson;
    @MockitoBean OcrReader ocr;
    @MockitoBean PrivacyBoxClient privacy;

    private static final MaskBox AI_BOX = new MaskBox(20, 20, 60, 30, MaskKind.EMAIL, MaskSource.AI, false);
    private static final MaskBox ADMIN_BOX = new MaskBox(100, 100, 40, 40, MaskKind.MANUAL, MaskSource.ADMIN, false);

    private Submission submission;
    private SubmissionScreenshot screenshot;
    private String base;

    @BeforeEach
    void setUp() throws IOException {
        submission = submissions.save(new Submission("고치기 테스트", "설정에서 해지를 눌러요.", null,
                Set.of(CancelChannel.APP), null, null));
        screenshot = new SubmissionScreenshot(submission, 1, jpeg());
        screenshots.save(screenshot);
        base = "/admin/submissions/" + submission.getId() + "/screenshots/1/masks";
        when(ocr.isAvailable()).thenReturn(true);
        when(ocr.read(any())).thenReturn(List.of());
    }

    private static byte[] jpeg() throws IOException {
        BufferedImage image = new BufferedImage(320, 480, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 320, 480);
        graphics.dispose();
        var output = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", output);
        return output.toByteArray();
    }

    private void done(MaskBox... boxes) {
        screenshot.markMasked(masksJson.write(List.of(boxes)));
        screenshots.saveAndFlush(screenshot);
    }

    @Test
    void doneShowsBoxesAndVerifyOnlyForAuto() throws Exception {
        done(AI_BOX, ADMIN_BOX);
        mvc.perform(get(base))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("이메일 · AI")))
                .andExpect(content().string(containsString("직접 · 관리자")))
                .andExpect(content().string(containsString(base + "/0/verify")))
                .andExpect(content().string(not(containsString(base + "/1/verify"))))
                .andExpect(content().string(containsString(base + "/add")))
                .andExpect(content().string(containsString("OCR·AI가 찾은 네모를 지우고 다시 찾아요. 직접 그린 네모는 남아요.")));
    }

    @Test
    void addBoxRedirectsWithMessage() throws Exception {
        done(AI_BOX);
        mvc.perform(post(base + "/add").with(csrf())
                        .param("x", "10").param("y", "10").param("width", "40").param("height", "40"))
                .andExpect(redirectedUrl(base))
                .andExpect(flash().attribute("message", "네모를 더했어요."));
        mvc.perform(post(base + "/add").with(csrf())
                        .param("x", "10").param("y", "10").param("width", "7").param("height", "40"))
                .andExpect(redirectedUrl(base))
                .andExpect(flash().attribute("error", "네모가 너무 작아요. 8px 이상으로 그려 주세요."));
    }

    @Test
    void verifyRemovedAndKept() throws Exception {
        done(AI_BOX, AI_BOX);
        when(privacy.isPersonal(any())).thenReturn(false);
        mvc.perform(post(base + "/0/verify").with(csrf()))
                .andExpect(flash().attribute("message", "개인정보가 아니라서 네모를 뺐어요."));
        when(ocr.read(any())).thenReturn(List.of(new OcrWord("me@test.com", 1, 1, 1, 0, 0, 50, 10)));
        mvc.perform(post(base + "/0/verify").with(csrf()))
                .andExpect(flash().attribute("error", "개인정보로 보여서 가린 채로 둘게요."));
        done(AI_BOX);
        when(ocr.isAvailable()).thenReturn(false);
        mvc.perform(post(base + "/0/verify").with(csrf()))
                .andExpect(flash().attribute("error", "지금은 글자 확인 프로그램을 쓸 수 없어서 가린 채로 둘게요."));
    }

    @Test
    void verifyUnknownIndexIs404() throws Exception {
        done(AI_BOX);
        mvc.perform(post(base + "/5/verify").with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void pendingShowsNoImage() throws Exception {
        mvc.perform(get(base))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("개인정보 가리는 중")))
                .andExpect(content().string(not(containsString("/screenshots/1?"))))
                .andExpect(content().string(not(containsString(base + "/add"))));
    }

    @Test
    void failedShowsRetryOnly() throws Exception {
        screenshot.recordMaskFailure(1);
        screenshots.saveAndFlush(screenshot);
        mvc.perform(get(base))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("자동 가리기 실패")))
                .andExpect(content().string(containsString(base + "/retry")))
                .andExpect(content().string(not(containsString(base + "/add"))));
        mvc.perform(post(base + "/retry").with(csrf()))
                .andExpect(flash().attribute("message", "자동으로 다시 찾을게요. 1~2분 뒤 새로고침해 주세요."));
    }

    @Test
    void postsNeedCsrf() throws Exception {
        done(AI_BOX);
        mvc.perform(post(base + "/add").param("x", "10").param("y", "10").param("width", "40").param("height", "40"))
                .andExpect(status().isForbidden());
    }

    @Test
    void reviewedSubmissionIs409() throws Exception {
        done(AI_BOX);
        submission.reject();
        submissions.saveAndFlush(submission);
        mvc.perform(post(base + "/add").with(csrf())
                        .param("x", "10").param("y", "10").param("width", "40").param("height", "40"))
                .andExpect(status().isConflict());
    }
}
