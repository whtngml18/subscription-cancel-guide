package com.whtngml.subscription_cancel_guide.mask;

import com.whtngml.subscription_cancel_guide.ai.PrivacyBoxClient;
import com.whtngml.subscription_cancel_guide.domain.CancelChannel;
import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.SubmissionScreenshot;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionScreenshotRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.awt.Color;
import java.util.List;
import java.util.Set;

import static com.whtngml.subscription_cancel_guide.mask.MaskRendererTest.solidJpeg;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

// 두 탭에서 같은 캡처를 고칠 때 늦게 끝난 쪽이 예전 목록으로 덮어써 관리자 네모를 지우면 안 된다 (실제 커밋이 필요해 @Transactional 없음)
@SpringBootTest
class ScreenshotMaskConcurrencyTest {

    @Autowired ScreenshotMasker masker;
    @Autowired SubmissionRepository submissions;
    @Autowired SubmissionScreenshotRepository screenshots;
    @Autowired MaskBoxesJson masksJson;
    @Autowired PlatformTransactionManager transactionManager;
    @MockitoBean OcrReader ocr;
    @MockitoBean PrivacyBoxClient privacy;

    private Submission submission;

    @AfterEach
    void cleanUp() {
        if (submission != null) {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                screenshots.deleteForSubmission(submission.getId());
                submissions.deleteById(submission.getId());
            });
        }
    }

    @Test
    void verifyDoesNotOverwriteConcurrentAdminBox() throws Exception {
        submission = submissions.save(new Submission("동시 수정 테스트", "설정에서 해지를 눌러요.", null,
                Set.of(CancelChannel.APP), null, null));
        SubmissionScreenshot screenshot = new SubmissionScreenshot(submission, 1, solidJpeg(320, 480, Color.WHITE));
        MaskBox aiBox = new MaskBox(20, 20, 60, 30, MaskKind.NAME, MaskSource.AI, false);
        screenshot.markMasked(masksJson.write(List.of(aiBox)));
        screenshots.save(screenshot);
        Long id = submission.getId();

        when(ocr.isAvailable()).thenReturn(true);
        when(ocr.read(any())).thenReturn(List.of());
        // Gemini 답을 기다리는 사이 다른 탭이 네모를 더해 먼저 저장한다
        TransactionTemplate otherTab = new TransactionTemplate(transactionManager);
        otherTab.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        when(privacy.isPersonal(any())).thenAnswer(invocation -> {
            otherTab.executeWithoutResult(status -> masker.addManual(id, 1, 100, 100, 40, 40));
            return false;
        });

        assertThatThrownBy(() -> masker.verify(id, 1, 0)).isInstanceOf(ObjectOptimisticLockingFailureException.class);

        List<MaskBox> saved = masksJson.read(screenshots.findBySubmissionIdAndImageOrder(id, 1).orElseThrow().getMasksJson());
        assertThat(saved).contains(new MaskBox(100, 100, 40, 40, MaskKind.MANUAL, MaskSource.ADMIN, false));
        assertThat(saved).contains(aiBox);
    }
}
