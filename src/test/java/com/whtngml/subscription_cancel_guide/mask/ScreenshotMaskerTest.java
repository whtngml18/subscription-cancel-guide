package com.whtngml.subscription_cancel_guide.mask;

import com.whtngml.subscription_cancel_guide.ai.PrivacyBoxClient;
import com.whtngml.subscription_cancel_guide.ai.PrivacyBoxException;
import com.whtngml.subscription_cancel_guide.domain.CancelChannel;
import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;
import com.whtngml.subscription_cancel_guide.domain.MaskStatus;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.SubmissionScreenshot;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionScreenshotRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;
import java.util.Set;

import static com.whtngml.subscription_cancel_guide.mask.MaskRendererTest.decode;
import static com.whtngml.subscription_cancel_guide.mask.MaskRendererTest.near;
import static com.whtngml.subscription_cancel_guide.mask.MaskRendererTest.solidJpeg;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class ScreenshotMaskerTest {

    @Autowired ScreenshotMasker masker;
    @Autowired SubmissionRepository submissions;
    @Autowired SubmissionScreenshotRepository screenshots;
    @Autowired MaskBoxesJson masksJson;
    @Autowired EntityManager entityManager;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean OcrReader ocr;
    @MockitoBean PrivacyBoxClient privacy;

    private Submission submission;
    private SubmissionScreenshot screenshot;

    private static final MaskBox AI_BOX = new MaskBox(100, 100, 50, 30, MaskKind.NAME, MaskSource.AI, false);

    @BeforeEach
    void setUp() throws IOException {
        submission = submissions.save(new Submission("가리기 테스트", "설정에서 해지를 눌러요.", null,
                Set.of(CancelChannel.APP), null, null));
        screenshot = screenshots.save(new SubmissionScreenshot(submission, 1, solidJpeg(320, 480, Color.RED)));
        when(ocr.isAvailable()).thenReturn(true);
        when(ocr.read(any())).thenReturn(List.of());
    }

    private SubmissionScreenshot reload() {
        entityManager.flush();
        entityManager.clear();
        return screenshots.findById(screenshot.getId()).orElseThrow();
    }

    private List<MaskBox> boxes() {
        return masksJson.read(reload().getMasksJson());
    }

    private void markDone(List<MaskBox> boxes) {
        when(privacy.findBoxes(any(), anyInt(), anyInt())).thenReturn(List.of());
        masker.processOne(screenshot.getId());
        SubmissionScreenshot saved = reload();
        saved.updateMasks(masksJson.write(boxes));
        entityManager.flush();
    }

    private static int status(ResponseStatusException e) {
        return e.getStatusCode().value();
    }

    @Test
    void processMarksDoneWithCombinedBoxes() {
        when(ocr.read(any())).thenReturn(List.of(new OcrWord("me@test.com", 1, 1, 1, 10, 10, 90, 20)));
        when(privacy.findBoxes(any(), anyInt(), anyInt())).thenReturn(List.of(AI_BOX));
        masker.processOne(screenshot.getId());
        SubmissionScreenshot saved = reload();
        assertThat(saved.effectiveMaskStatus()).isEqualTo(MaskStatus.DONE);
        assertThat(saved.getMaskAttempts()).isZero();
        assertThat(masksJson.read(saved.getMasksJson())).hasSize(2);
    }

    @Test
    void processWithoutOcrUsesAiOnly() {
        when(ocr.isAvailable()).thenReturn(false);
        when(privacy.findBoxes(any(), anyInt(), anyInt())).thenReturn(List.of(AI_BOX));
        masker.processOne(screenshot.getId());
        verify(ocr, never()).read(any());
        assertThat(reload().effectiveMaskStatus()).isEqualTo(MaskStatus.DONE);
    }

    @Test
    void failureCountsAndFailsAtThree() {
        when(privacy.findBoxes(any(), anyInt(), anyInt())).thenThrow(new PrivacyBoxException("x"));
        masker.processOne(screenshot.getId());
        SubmissionScreenshot first = reload();
        assertThat(first.effectiveMaskStatus()).isEqualTo(MaskStatus.PENDING);
        assertThat(first.getMaskAttempts()).isEqualTo(1);
        masker.processOne(screenshot.getId());
        masker.processOne(screenshot.getId());
        assertThat(reload().effectiveMaskStatus()).isEqualTo(MaskStatus.FAILED);
    }

    @Test
    void skipsWhenSubmissionNoLongerPending() {
        submission.reject();
        masker.processOne(screenshot.getId());
        verifyNoInteractions(privacy);
        assertThat(reload().effectiveMaskStatus()).isEqualTo(MaskStatus.PENDING);
    }

    @Test
    void nullStatusIsPending() {
        entityManager.flush();
        jdbc.update("UPDATE submission_screenshot SET mask_status = NULL WHERE id = ?", screenshot.getId());
        entityManager.clear();
        assertThat(masker.pendingIds(100)).contains(screenshot.getId());
        when(privacy.findBoxes(any(), anyInt(), anyInt())).thenReturn(List.of());
        masker.processOne(screenshot.getId());
        assertThat(reload().effectiveMaskStatus()).isEqualTo(MaskStatus.DONE);
    }

    @Test
    void maskedImageByStatus() throws IOException {
        Long id = submission.getId();
        assertThatThrownBy(() -> masker.maskedImage(id, 1))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(status(e)).isEqualTo(404));

        when(privacy.findBoxes(any(), anyInt(), anyInt())).thenReturn(List.of(new MaskBox(16, 16, 64, 64, MaskKind.NAME, MaskSource.AI, false)));
        masker.processOne(screenshot.getId());
        BufferedImage done = decode(masker.maskedImage(id, 1));
        assertThat(near(done.getRGB(40, 40), MaskRenderer.GRAY)).isTrue();
        assertThat(near(done.getRGB(250, 400), Color.RED)).isTrue();

        entityManager.flush();
        jdbc.update("UPDATE submission_screenshot SET mask_status = 'FAILED' WHERE id = ?", screenshot.getId());
        entityManager.clear();
        BufferedImage failed = decode(masker.maskedImage(id, 1));
        assertThat(near(failed.getRGB(250, 400), MaskRenderer.GRAY)).isTrue();
    }

    @Test
    void brokenMasksJsonRendersFullGray() throws IOException {
        markDone(List.of());
        jdbc.update("UPDATE submission_screenshot SET masks_json = '{oops' WHERE id = ?", screenshot.getId());
        entityManager.clear();
        BufferedImage image = decode(masker.maskedImage(submission.getId(), 1));
        assertThat(near(image.getRGB(250, 400), MaskRenderer.GRAY)).isTrue();
        assertThat(masker.view(submission.getId(), 1).broken()).isTrue();
        assertThat(masker.maskedForAi(submission.getId())).isEmpty();
    }

    @Test
    void addManualValidates() {
        markDone(List.of());
        Long id = submission.getId();
        assertThatThrownBy(() -> masker.addManual(id, 1, 300, 10, 40, 40))
                .isInstanceOf(MaskEditException.class).hasMessage("네모가 그림 밖으로 나갔어요.");
        assertThatThrownBy(() -> masker.addManual(id, 1, 10, 10, 7, 40))
                .isInstanceOf(MaskEditException.class).hasMessage("네모가 너무 작아요. 8px 이상으로 그려 주세요.");
        masker.addManual(id, 1, 10, 10, 40, 40);
        assertThat(boxes()).containsExactly(new MaskBox(10, 10, 40, 40, MaskKind.MANUAL, MaskSource.ADMIN, false));

        for (int i = 1; i < MaskBoxes.MAX_BOXES; i++) masker.addManual(id, 1, 10, 10, 20, 20);
        assertThatThrownBy(() -> masker.addManual(id, 1, 10, 10, 20, 20))
                .isInstanceOf(MaskEditException.class).hasMessage("네모는 한 장에 50개까지 그릴 수 있어요.");
    }

    @Test
    void verifyNeedsBothChecks() {
        Long id = submission.getId();
        MaskBox ocrBox = new MaskBox(20, 20, 60, 30, MaskKind.EMAIL, MaskSource.OCR, false);
        markDone(List.of(AI_BOX, ocrBox));

        // (a) OCR 없음 → 확인 불가, Gemini는 부르지 않는다
        when(ocr.isAvailable()).thenReturn(false);
        assertThat(masker.verify(id, 1, 0)).isEqualTo(VerifyResult.OCR_UNAVAILABLE);
        verify(privacy, never()).isPersonal(any());
        assertThat(boxes()).containsExactly(AI_BOX, ocrBox);

        // (b) OCR이 개인정보 글자를 읽음 → 가린 채로, 확인함 표시
        when(ocr.isAvailable()).thenReturn(true);
        when(ocr.read(any())).thenReturn(List.of(new OcrWord("me@test.com", 1, 1, 1, 0, 0, 50, 10)));
        assertThat(masker.verify(id, 1, 0)).isEqualTo(VerifyResult.KEPT);
        assertThat(boxes().get(0).checked()).isTrue();

        // (c) OCR 깨끗 + Gemini "있음" → 가린 채로
        when(ocr.read(any())).thenReturn(List.of(new OcrWord("해지", 1, 1, 1, 0, 0, 30, 10)));
        when(privacy.isPersonal(any())).thenReturn(true);
        assertThat(masker.verify(id, 1, 1)).isEqualTo(VerifyResult.KEPT);

        // (d) OCR 깨끗 + Gemini "없음" → 뺀다
        markDone(List.of(AI_BOX, ocrBox));
        when(privacy.isPersonal(any())).thenReturn(false);
        assertThat(masker.verify(id, 1, 1)).isEqualTo(VerifyResult.REMOVED);
        assertThat(boxes()).containsExactly(AI_BOX);
    }

    @Test
    void verifyRejectsAdminAndUnknownIndex() {
        Long id = submission.getId();
        markDone(List.of(new MaskBox(10, 10, 40, 40, MaskKind.MANUAL, MaskSource.ADMIN, false)));
        assertThatThrownBy(() -> masker.verify(id, 1, 0))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(status(e)).isEqualTo(409));
        assertThatThrownBy(() -> masker.verify(id, 1, 5))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(status(e)).isEqualTo(404));
    }

    @Test
    void adminBoxesSurviveRedetectAndProcessing() {
        MaskBox admin = new MaskBox(95, 95, 60, 40, MaskKind.MANUAL, MaskSource.ADMIN, false);
        markDone(List.of(AI_BOX, admin));
        masker.redetect(submission.getId(), 1);
        SubmissionScreenshot reset = reload();
        assertThat(reset.effectiveMaskStatus()).isEqualTo(MaskStatus.PENDING);
        assertThat(masksJson.read(reset.getMasksJson())).containsExactly(admin);

        when(privacy.findBoxes(any(), anyInt(), anyInt())).thenReturn(List.of(AI_BOX));
        masker.processOne(screenshot.getId());
        List<MaskBox> after = boxes();
        assertThat(after).contains(admin);
        assertThat(after).hasSize(2);
    }

    @Test
    void retryOnlyWhenFailed() {
        markDone(List.of());
        assertThatThrownBy(() -> masker.retry(submission.getId(), 1))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(status(e)).isEqualTo(409));
        jdbc.update("UPDATE submission_screenshot SET mask_status = 'FAILED', mask_attempts = 3 WHERE id = ?", screenshot.getId());
        entityManager.clear();
        masker.retry(submission.getId(), 1);
        SubmissionScreenshot saved = reload();
        assertThat(saved.effectiveMaskStatus()).isEqualTo(MaskStatus.PENDING);
        assertThat(saved.getMaskAttempts()).isZero();
    }

    @Test
    void editsRejectedAfterReview() {
        markDone(List.of());
        submissions.findById(submission.getId()).orElseThrow().reject();
        entityManager.flush();
        assertThatThrownBy(() -> masker.addManual(submission.getId(), 1, 10, 10, 40, 40))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }
}
