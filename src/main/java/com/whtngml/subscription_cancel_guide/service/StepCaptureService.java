package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.ai.AiStepsJson;
import com.whtngml.subscription_cancel_guide.ai.StepParseException;
import com.whtngml.subscription_cancel_guide.domain.GuideCapture;
import com.whtngml.subscription_cancel_guide.domain.MaskKind;
import com.whtngml.subscription_cancel_guide.domain.MaskSource;
import com.whtngml.subscription_cancel_guide.domain.MaskStatus;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.SubmissionScreenshot;
import com.whtngml.subscription_cancel_guide.dto.AiStep;
import com.whtngml.subscription_cancel_guide.dto.AiStepsResult;
import com.whtngml.subscription_cancel_guide.dto.StepCapture;
import com.whtngml.subscription_cancel_guide.mask.MaskBox;
import com.whtngml.subscription_cancel_guide.mask.MaskBoxes;
import com.whtngml.subscription_cancel_guide.mask.MaskBoxesJson;
import com.whtngml.subscription_cancel_guide.mask.MaskRenderer;
import com.whtngml.subscription_cancel_guide.repository.GuideCaptureRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionScreenshotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 안내 단계를 실제 캡처로 보여 주기 (설계 2026-12-09-step-capture-design.md).
 * 검토 중에는 계획(캡처 번호, 누를 곳, 확인한 때의 캡처 판 번호)만 제보의 AI 단계 JSON에 적고,
 * 안내용 이미지는 승인할 때 만든다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StepCaptureService {

    private final SubmissionRepository submissions;
    private final SubmissionScreenshotRepository screenshots;
    private final AiStepsJson aiStepsJson;
    private final MaskBoxesJson masksJson;
    private final MaskRenderer renderer;
    private final GuideCaptureRepository captures;

    /** version은 화면을 연 때의 캡처 판 번호(폼에 숨겨 보낸다), stale은 정해 둔 계획이 지금 가린 모습과 다를 때 */
    public record StepCaptureForm(int index, AiStep step, int order, int width, int height, StepCapture.Plan plan,
                                  long version, boolean stale) {
    }

    public StepCaptureForm form(Long submissionId, int index) {
        Submission submission = pendingSubmission(submissionId);
        AiStep step = step(steps(submission), index);
        SubmissionScreenshot screenshot = maskedScreenshot(submissionId, step);
        Dimension size = renderer.size(screenshot.getData());
        StepCapture.Plan plan = step.capture() == null ? null : step.capture().plan();
        boolean stale = plan != null && plan.version() != screenshot.getVersion();
        return new StepCaptureForm(index, step, step.image(), size.width, size.height, plan, screenshot.getVersion(), stale);
    }

    @Transactional
    public void savePlan(Long submissionId, int index, int x, int y, int width, int height, long seenVersion, boolean confirmed) {
        Submission submission = pendingSubmission(submissionId);
        AiStepsResult result = steps(submission);
        AiStep step = step(result, index);
        SubmissionScreenshot screenshot = maskedScreenshot(submissionId, step);
        // 관리자가 화면에서 본 그림(seenVersion)과 지금 가린 모습이 다르면 확인한 것이 아니다
        if (seenVersion != screenshot.getVersion()) {
            throw new StepCaptureException("가린 곳이 바뀌었어요. 다시 확인해 주세요.");
        }
        if (!confirmed) {
            throw new StepCaptureException("개인정보를 모두 가렸는지 확인해 주세요.");
        }
        Dimension size = renderer.size(screenshot.getData());
        if (x < 0 || y < 0 || width < MaskBoxes.MIN_SIZE || height < MaskBoxes.MIN_SIZE
                || (long) x + width > size.width || (long) y + height > size.height) {
            throw new StepCaptureException("누를 곳을 그림 위에 끌어서 그려 주세요.");
        }
        StepCapture plan = StepCapture.ofPlan(new StepCapture.Plan(step.image(), x, y, width, height, screenshot.getVersion()));
        replaceStep(submission, result, index, step.withCapture(plan));
    }

    @Transactional
    public void removePlan(Long submissionId, int index) {
        Submission submission = pendingSubmission(submissionId);
        AiStepsResult result = steps(submission);
        replaceStep(submission, result, index, step(result, index).withCapture(null));
    }

    /**
     * 정해 둔 계획 중 지금 가린 모습과 달라진 단계 번호(0부터). 승인하면 빠지므로 검토 화면에서 미리 알린다.
     * 캡처가 없거나, 가림 끝이 아니거나, 판 번호가 다르면 달라진 것으로 본다.
     */
    public Set<Integer> stalePlans(Submission submission) {
        if (submission.getAiStepsJson() == null) return Set.of();
        List<AiStep> steps;
        try {
            steps = aiStepsJson.read(submission.getAiStepsJson(), SubmissionScreenshotProcessor.MAX_FILES).steps();
        } catch (StepParseException e) {
            return Set.of();
        }
        Set<Integer> stale = new HashSet<>();
        for (int index = 0; index < steps.size(); index++) {
            StepCapture capture = steps.get(index).capture();
            if (capture == null || capture.plan() == null) continue;
            StepCapture.Plan plan = capture.plan();
            SubmissionScreenshot screenshot = screenshots
                    .findBySubmissionIdAndImageOrder(submission.getId(), plan.order()).orElse(null);
            if (screenshot == null || screenshot.effectiveMaskStatus() != MaskStatus.DONE
                    || screenshot.getVersion() != plan.version()) {
                stale.add(index);
            }
        }
        return stale;
    }

    /** 지금 네모 목록과 계획의 누를 곳으로 그린 미리보기. 계획이 없으면 404 */
    public byte[] preview(Long submissionId, int index) {
        Submission submission = pendingSubmission(submissionId);
        AiStep step = step(steps(submission), index);
        if (step.capture() == null || step.capture().plan() == null) throw notFound();
        SubmissionScreenshot screenshot = maskedScreenshot(submissionId, step);
        return renderer.renderWithTarget(screenshot.getData(), boxes(screenshot), target(step.capture().plan()));
    }

    public record Materialized(List<AiStep> steps, int skipped) {
    }

    /**
     * 승인할 때(원본 캡처를 지우기 전에) 계획이 붙은 단계마다 안내용 이미지를 만들어 이미지 번호로 바꾼다.
     * 캡처가 가림 끝이 아니거나, 확인한 뒤 네모 목록이 바뀌었으면(판 번호가 다르면) 그 단계는 캡처 없이 두고 센다.
     * 계획이 없는 단계와 이미지 번호가 이미 붙은 단계도 capture를 비운다(제보 JSON의 값은 공개 안내로 옮기지 않는다).
     */
    @Transactional
    public Materialized materialize(Long submissionId, List<AiStep> steps) {
        List<AiStep> result = new ArrayList<>();
        int skipped = 0;
        for (AiStep step : steps) {
            StepCapture.Plan plan = step.capture() == null ? null : step.capture().plan();
            if (plan == null) {
                result.add(step.withCapture(null));
                continue;
            }
            Long captureId = createCapture(submissionId, plan);
            if (captureId == null) {
                skipped++;
                result.add(step.withCapture(null));
            } else {
                result.add(step.withCapture(StepCapture.ofId(captureId)));
            }
        }
        return new Materialized(List.copyOf(result), skipped);
    }

    private Long createCapture(Long submissionId, StepCapture.Plan plan) {
        SubmissionScreenshot screenshot = screenshots.findBySubmissionIdAndImageOrder(submissionId, plan.order()).orElse(null);
        if (screenshot == null || screenshot.effectiveMaskStatus() != MaskStatus.DONE
                || screenshot.getVersion() != plan.version()) {
            return null;
        }
        List<MaskBox> boxes;
        try {
            boxes = masksJson.read(screenshot.getMasksJson());
        } catch (IllegalStateException e) {
            return null;
        }
        byte[] image = renderer.renderWithTarget(screenshot.getData(), boxes, target(plan));
        return captures.save(new GuideCapture(image)).getId();
    }

    /** 안 쓰게 된 안내 캡처를 지운다 (없는 번호는 건너뛴다) */
    @Transactional
    public void deleteCaptures(Collection<Long> ids) {
        Set<Long> unique = new HashSet<>(ids);
        unique.remove(null);
        if (!unique.isEmpty()) captures.deleteAllById(unique);
    }

    /** 결제처 안내 그림 JSON에 들어 있는 캡처 번호. 읽을 수 없으면 빈 집합 */
    public Set<Long> captureIds(String illustrationJson) {
        if (illustrationJson == null) return Set.of();
        try {
            Set<Long> ids = new HashSet<>();
            for (AiStep step : aiStepsJson.read(illustrationJson).steps()) {
                if (step.capture() != null && step.capture().id() != null) ids.add(step.capture().id());
            }
            return ids;
        } catch (StepParseException e) {
            return Set.of();
        }
    }

    static MaskBox target(StepCapture.Plan plan) {
        return new MaskBox(plan.x(), plan.y(), plan.width(), plan.height(), MaskKind.OTHER, MaskSource.ADMIN, false);
    }

    private void replaceStep(Submission submission, AiStepsResult result, int index, AiStep step) {
        List<AiStep> steps = new ArrayList<>(result.steps());
        steps.set(index, step);
        submission.updateAiSteps(aiStepsJson.write(new AiStepsResult(result.service(), steps)));
    }

    private Submission pendingSubmission(Long submissionId) {
        Submission submission = submissions.findById(submissionId).orElseThrow(StepCaptureService::notFound);
        if (!submission.isPending()) throw new ResponseStatusException(HttpStatus.CONFLICT, "검토가 끝난 제보예요.");
        return submission;
    }

    private AiStepsResult steps(Submission submission) {
        if (submission.getAiStepsJson() == null) throw notFound();
        try {
            return aiStepsJson.read(submission.getAiStepsJson(), SubmissionScreenshotProcessor.MAX_FILES);
        } catch (StepParseException e) {
            throw notFound();
        }
    }

    private static AiStep step(AiStepsResult result, int index) {
        if (index < 0 || index >= result.steps().size()) throw notFound();
        return result.steps().get(index);
    }

    // 단계에 붙은 캡처가 개인정보 가리기를 마친 것이어야 한다
    private SubmissionScreenshot maskedScreenshot(Long submissionId, AiStep step) {
        if (step.image() == null) throw notFound();
        SubmissionScreenshot screenshot = screenshots.findBySubmissionIdAndImageOrder(submissionId, step.image())
                .orElseThrow(StepCaptureService::notFound);
        if (screenshot.effectiveMaskStatus() != MaskStatus.DONE) throw conflict();
        boxes(screenshot);
        return screenshot;
    }

    private List<MaskBox> boxes(SubmissionScreenshot screenshot) {
        try {
            return masksJson.read(screenshot.getMasksJson());
        } catch (IllegalStateException e) {
            throw conflict();
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private static ResponseStatusException conflict() {
        return new ResponseStatusException(HttpStatus.CONFLICT, "캡처의 개인정보 가리기가 끝나지 않았어요.");
    }
}
