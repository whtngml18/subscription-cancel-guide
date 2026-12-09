package com.whtngml.subscription_cancel_guide.web;

import com.whtngml.subscription_cancel_guide.ai.PrivacyBoxClient;
import com.whtngml.subscription_cancel_guide.domain.CancelChannel;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.SubmissionScreenshot;
import com.whtngml.subscription_cancel_guide.dto.AiStep;
import com.whtngml.subscription_cancel_guide.dto.StepCapture;
import com.whtngml.subscription_cancel_guide.mask.OcrReader;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionScreenshotRepository;
import com.whtngml.subscription_cancel_guide.service.SubmissionService;
import jakarta.persistence.EntityManager;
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
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 검토 중 "이 캡처로 보여 주기": 누를 곳과 개인정보 확인을 계획으로 저장한다 (설계 2026-12-09-step-capture-design.md 2장)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(roles = "ADMIN")
class AdminStepCaptureTest {

    @Autowired MockMvc mvc;
    @Autowired SubmissionRepository submissions;
    @Autowired SubmissionScreenshotRepository screenshots;
    @Autowired SubmissionService submissionService;
    @Autowired EntityManager entityManager;
    @Autowired com.whtngml.subscription_cancel_guide.mask.ScreenshotMasker masker;
    @MockitoBean OcrReader ocr;
    @MockitoBean PrivacyBoxClient privacy;

    private Submission submission;
    private SubmissionScreenshot screenshot;
    private String base;

    @BeforeEach
    void setUp() throws IOException {
        submission = submissions.save(new Submission("캡처 단계 테스트", "계정에서 멤버십 해지를 눌러요.", null,
                Set.of(CancelChannel.APP), null, null));
        submission.updateAiSteps("""
                {"service":"캡처 단계 테스트","steps":[
                  {"order":1,"screen":"계정","target":"멤버십 해지","position":"middle","image":1},
                  {"order":2,"screen":"해지","target":"확인","position":"bottom"}
                ]}
                """);
        screenshot = new SubmissionScreenshot(submission, 1, jpeg());
        screenshot.markMasked("[]");
        screenshots.saveAndFlush(screenshot);
        base = "/admin/submissions/" + submission.getId() + "/steps/0/capture";
    }

    static byte[] jpeg() throws IOException {
        BufferedImage image = new BufferedImage(320, 480, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, 320, 480);
        graphics.dispose();
        var output = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", output);
        return output.toByteArray();
    }

    private AiStep firstStep() {
        entityManager.flush();
        entityManager.clear();
        return submissionService.getReviewSteps(submissions.findById(submission.getId()).orElseThrow()).getFirst();
    }

    private long currentVersion() {
        entityManager.flush();
        return screenshots.findById(screenshot.getId()).orElseThrow().getVersion();
    }

    private org.springframework.test.web.servlet.ResultActions save(String x, String width, boolean confirmed) throws Exception {
        return save(x, width, confirmed, currentVersion());
    }

    private org.springframework.test.web.servlet.ResultActions save(String x, String width, boolean confirmed, long version) throws Exception {
        var request = post(base).with(csrf()).param("x", x).param("y", "100").param("width", width).param("height", "40")
                .param("version", String.valueOf(version));
        if (confirmed) request = request.param("confirmed", "true");
        return mvc.perform(request);
    }

    @Test
    void savesPlanWithVersion() throws Exception {
        save("20", "120", true)
                .andExpect(redirectedUrl("/admin/submissions/" + submission.getId()))
                .andExpect(flash().attribute("message", "이 단계는 실제 캡처로 보여 줘요. 승인할 때 안내용 이미지가 만들어져요."));
        StepCapture.Plan plan = firstStep().capture().plan();
        long version = screenshots.findById(screenshot.getId()).orElseThrow().getVersion();
        assertEquals(new StepCapture.Plan(1, 20, 100, 120, 40, version), plan);
    }

    @Test
    void rejectsUnconfirmedOrBadBox() throws Exception {
        save("20", "120", false)
                .andExpect(flash().attribute("error", "개인정보를 모두 가렸는지 확인해 주세요."));
        save("20", "7", true)
                .andExpect(flash().attribute("error", "누를 곳을 그림 위에 끌어서 그려 주세요."));
        save("300", "120", true)
                .andExpect(flash().attribute("error", "누를 곳을 그림 위에 끌어서 그려 주세요."));
        assertNull(firstStep().capture());
    }

    @Test
    void pendingCaptureIs409() throws Exception {
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE submission_screenshot SET mask_status = 'PENDING' WHERE id = " + screenshot.getId())
                .executeUpdate();
        entityManager.clear();
        mvc.perform(get(base)).andExpect(status().isConflict());
        save("20", "120", true).andExpect(status().isConflict());
    }

    @Test
    void unknownStepIs404() throws Exception {
        mvc.perform(get("/admin/submissions/" + submission.getId() + "/steps/5/capture")).andExpect(status().isNotFound());
        // 캡처가 붙지 않은 단계
        mvc.perform(get("/admin/submissions/" + submission.getId() + "/steps/1/capture")).andExpect(status().isNotFound());
    }

    @Test
    void previewDrawsTarget() throws Exception {
        mvc.perform(get(base + "/preview")).andExpect(status().isNotFound());
        save("20", "120", true);
        mvc.perform(get(base + "/preview"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(base))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(base + "/preview")))
                .andExpect(content().string(containsString(base + "/remove")));
    }

    @Test
    void removePlan() throws Exception {
        save("20", "120", true);
        mvc.perform(post(base + "/remove").with(csrf()))
                .andExpect(redirectedUrl("/admin/submissions/" + submission.getId()))
                .andExpect(flash().attribute("message", "이 단계는 그림으로 보여 줘요."));
        assertNull(firstStep().capture());
    }

    // 화면을 연 뒤 다른 탭에서 가린 곳이 바뀌면, 관리자가 본 그림이 아니므로 저장하지 않는다
    @Test
    void staleVersionIsRejected() throws Exception {
        long seen = currentVersion();
        mvc.perform(get(base)).andExpect(content().string(containsString("name=\"version\" value=\"" + seen + "\"")));
        masker.addManual(submission.getId(), 1, 200, 300, 40, 40);

        save("20", "120", true, seen)
                .andExpect(flash().attribute("error", "가린 곳이 바뀌었어요. 다시 확인해 주세요."));
        assertNull(firstStep().capture());
    }

    // 계획을 정한 뒤 가린 곳이 바뀌면 승인 전에 알린다 (승인하면 원본이 지워져 다시 정할 수 없다)
    @Test
    void stalePlanIsFlagged() throws Exception {
        save("20", "120", true);
        masker.addManual(submission.getId(), 1, 200, 300, 40, 40);
        entityManager.flush();

        mvc.perform(get("/admin/submissions/{id}", submission.getId()))
                .andExpect(content().string(containsString("가린 곳이 바뀌어 다시 정해야 해요")));
        mvc.perform(get(base))
                .andExpect(content().string(containsString("가린 곳이 바뀌어 다시 정해야 해요")));
    }

    @Test
    void reviewPageShowsButton() throws Exception {
        mvc.perform(get("/admin/submissions/{id}", submission.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(base)))
                .andExpect(content().string(containsString("다시 만들면 '캡처로 보여 주기'로 정한 것도 사라져요.")));
    }
}
