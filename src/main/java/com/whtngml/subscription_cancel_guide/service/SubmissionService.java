package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.ai.AiStepsJson;
import com.whtngml.subscription_cancel_guide.ai.StepParseException;
import com.whtngml.subscription_cancel_guide.ai.StepParser;
import com.whtngml.subscription_cancel_guide.dto.AiStepsResult;
import com.whtngml.subscription_cancel_guide.domain.GuideDevice;
import com.whtngml.subscription_cancel_guide.domain.IconImage;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.SubmissionScreenshot;
import com.whtngml.subscription_cancel_guide.domain.SubmissionStatus;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.dto.AiStep;
import com.whtngml.subscription_cancel_guide.dto.GuideStepForm;
import com.whtngml.subscription_cancel_guide.dto.ScreenSpec;
import com.whtngml.subscription_cancel_guide.dto.SubmissionForm;
import com.whtngml.subscription_cancel_guide.dto.SubscriptionForm;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionScreenshotRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.dto.ApprovalResult;
import com.whtngml.subscription_cancel_guide.mask.ScreenshotMasker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SubmissionService {

    private final SubmissionRepository submissionRepository;
    private final SubmissionScreenshotRepository screenshots;
    private final SubscriptionRepository subscriptionRepository;
    private final GuideAdminService guideAdminService;
    private final AiStepsJson aiStepsJson;
    private final StepParser stepParser;
    private final PaymentGuideService paymentGuideService;
    private final ServiceScreenService serviceScreens;
    private final ScreenshotMasker masker;
    private final StepCaptureService stepCaptures;

    @Transactional
    public Long submit(SubmissionForm form, IconImage icon) {
        return submit(form, icon, List.of());
    }

    @Transactional
    public Long submit(SubmissionForm form, IconImage icon, List<byte[]> images) {
        String caution = form.getCaution() == null || form.getCaution().isBlank() ? null : form.getCaution().strip();
        // 안내 그림(AI 단계)은 관리자가 검토할 때 만든다 (generatePicture)
        Submission submission = new Submission(form.getServiceName().strip(), form.getRawText().strip(),
                null, form.getChannels(), caution, icon);
        if (form.hasGuideContext()) {
            submission.recordGuideContext(form.getGuideMode(), form.getPaymentRoute(),
                    form.getGuideDevice(), form.getOfficialGuideUrl());
        }
        submissionRepository.save(submission);
        for (int index = 0; index < images.size(); index++) {
            screenshots.save(new SubmissionScreenshot(submission, index + 1, images.get(index)));
        }
        return submission.getId();
    }

    /**
     * 관리자 검토 화면의 [그림 만들기]: 사용자 글(+ 제보 환경)과 첨부 캡처로 AI가 단계와 그림을 만든다.
     * 캡처는 개인정보 가리기가 끝난 것만, 가린 그림으로 보낸다. 돌려주는 값은 가리기가 안 끝나 뺀 캡처 수.
     * 실패하면 StepParseException을 그대로 던지고, 이전에 만든 단계는 그대로 둔다.
     */
    @Transactional
    public int generatePicture(Long id) {
        Submission submission = getSubmission(id);
        if (!submission.isPending()) throw new ResponseStatusException(HttpStatus.CONFLICT, "검토가 끝난 제보예요.");
        Map<Integer, byte[]> masked = masker.maskedForAi(id);
        List<Integer> sentOrders = List.copyOf(masked.keySet());
        List<byte[]> images = List.copyOf(masked.values());
        int skipped = screenshots.findOrders(id).size() - images.size();
        String rawText = submission.getRawText();
        if (submission.hasGuideContext()) {
            rawText = "[제보 환경: " + submission.getGuideMode().getLabel() + " / "
                    + submission.getPaymentRoute().getGuideLabel() + " / "
                    + submission.getGuideDevice().getLabel() + "]\n" + rawText;
        }
        AiStepsResult result = stepParser.parse(submission.getServiceName(), rawText, images);
        // AI의 캡처 번호는 보낸 목록 안의 순서(1부터)라서 원래 캡처 순서 번호로 바꾼다
        AiStepsResult renumbered = new AiStepsResult(result.service(), result.steps().stream()
                .map(step -> step.image() == null || step.image() < 1 || step.image() > sentOrders.size()
                        ? step : step.withImage(sentOrders.get(step.image() - 1)))
                // "캡처로 보여 주기"는 관리자만 정한다
                .map(step -> step.withCapture(null))
                .toList());
        submission.updateAiSteps(aiStepsJson.write(withScreens(renumbered, submission, !images.isEmpty())));
        return skipped;
    }

    /**
     * 단계마다 그림 명세를 붙인다. AI 명세는 그 단계에만 맞춘 캡처가 있고 누를 곳이 글의 버튼과 같을 때만 쓴다
     * (글이 뼈대). 캡처 한 장을 여러 단계에 붙였다면 보이지 않는 화면을 지어냈을 수 있어 쓰지 않는다.
     * 그다음은 같은 이름 서비스의 화면 모음(같은 틀·같은 화면 이름에 누를 버튼이 있을 때, 누를 곳만 옮김),
     * 그 밖에는 단계 값으로 기본 그림을 만든다. 기기 틀은 제보 환경의 기기를 따른다. 모음은 AI에 보내지 않는다.
     */
    private AiStepsResult withScreens(AiStepsResult result, Submission submission, boolean hasScreenshots) {
        GuideDevice device = submission.hasGuideContext() ? submission.getGuideDevice() : null;
        Long serviceId = findSameNameSubscription(submission).map(Subscription::getId).orElse(null);
        Map<Integer, Long> imageUses = result.steps().stream().filter(step -> step.image() != null)
                .collect(Collectors.groupingBy(AiStep::image, Collectors.counting()));
        List<AiStep> steps = result.steps().stream().map(step -> {
            ScreenSpec spec = step.spec();
            boolean ownCapture = step.image() != null && imageUses.get(step.image()) == 1;
            boolean usable = hasScreenshots && ownCapture && spec != null && step.target().equals(spec.targetLabel());
            if (!usable) {
                ScreenSpec fromCollection = serviceId == null ? null
                        : serviceScreens.match(serviceId, frame(device), step.screen(), step.target()).orElse(null);
                return step.withSpec(fromCollection != null ? fromCollection
                        : ScreenSpec.fromStep(step.screen(), step.target(), step.position(), step.otherMenus(), frame(device)));
            }
            return step.withSpec(device == null || device == GuideDevice.ANY ? spec : spec.withFrame(frame(device)));
        }).toList();
        return new AiStepsResult(result.service(), steps);
    }

    private static ScreenSpec.Frame frame(GuideDevice device) {
        if (device == null) return ScreenSpec.Frame.PHONE_ANDROID;
        return switch (device) {
            case IOS -> ScreenSpec.Frame.PHONE_IOS;
            case DESKTOP -> ScreenSpec.Frame.PC_WEB;
            default -> ScreenSpec.Frame.PHONE_ANDROID;
        };
    }

    public boolean pictureAvailable() {
        return stepParser.isAvailable();
    }

    // 휴대폰 도식으로 보여 주거나 단계로 저장할 AI 단계 (없으면 빈 목록)
    public List<GuideStepForm> getAiSteps(Submission submission) {
        return getReviewSteps(submission).stream().map(AiStep::toForm).toList();
    }

    public List<AiStep> getReviewSteps(Submission submission) {
        if (submission.getAiStepsJson() == null) {
            return List.of();
        }
        try {
            return aiStepsJson.read(submission.getAiStepsJson(), SubmissionScreenshotProcessor.MAX_FILES).steps();
        } catch (StepParseException e) {
            log.warn("저장된 AI 단계를 읽지 못함 (제보 {}): {}", submission.getId(), e.getMessage());
            return List.of();
        }
    }

    // ---------- 관리자 검토 ----------

    public Page<Submission> getPendingPage(Pageable pageable) {
        return submissionRepository.findAllByStatus(SubmissionStatus.PENDING, pageable);
    }

    public long countPending() {
        return submissionRepository.countByStatus(SubmissionStatus.PENDING);
    }

    public Submission getSubmission(Long id) {
        return submissionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public List<Integer> getScreenshotOrders(Long submissionId) {
        return screenshots.findOrders(submissionId);
    }

    @Transactional
    public void deleteExpiredScreenshots(LocalDateTime cutoff) {
        for (Long id : screenshots.findExpiredSubmissionIds(SubmissionStatus.PENDING, cutoff)) {
            submissionRepository.lockById(id)
                    .filter(submission -> submission.isPending() && !submission.getCreatedAt().isAfter(cutoff))
                    .ifPresent(submission -> screenshots.deleteForSubmission(id));
        }
    }

    // 제보한 서비스 이름과 같은 서비스가 이미 있는지
    public Optional<Subscription> findSameNameSubscription(Submission submission) {
        return subscriptionRepository.findFirstByNameIgnoreCase(submission.getServiceName());
    }

    // 서비스 수정 화면에 보여줄 제보 원문
    public List<Submission> getApprovedSubmissions(Subscription subscription) {
        return submissionRepository.findAllBySubscriptionOrderByCreatedAtDesc(subscription);
    }

    // 새 서비스를 만들고 승인한다. 서비스 생성과 승인이 함께 성공하거나 함께 취소된다.
    // 관리자가 폼에서 올린 아이콘(uploadedIcon)이 있으면 그것이 제보 아이콘보다 우선이다.
    @Transactional
    public ApprovalResult approveAsNew(Long submissionId, SubscriptionForm form, IconImage uploadedIcon,
                             boolean importAiSteps, boolean importDetails, boolean importIcon) {
        Submission submission = getPendingSubmission(submissionId);
        Long subscriptionId = guideAdminService.createSubscription(form, uploadedIcon);
        Subscription subscription = guideAdminService.getSubscription(subscriptionId);
        subscription.markAsUserSubmission();
        submission.approve(subscription);
        int skipped = importAiSteps(submission, subscriptionId, importAiSteps);
        importDetails(submission, subscription, importDetails, importIcon && uploadedIcon == null);
        screenshots.deleteForSubmission(submissionId);
        return new ApprovalResult(subscriptionId, skipped);
    }

    // 같은 이름의 기존 서비스에 연결해 승인한다
    @Transactional
    public ApprovalResult approveToExisting(Long submissionId, boolean importAiSteps, boolean importDetails, boolean importIcon) {
        Submission submission = getPendingSubmission(submissionId);
        Subscription subscription = findSameNameSubscription(submission)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "같은 이름의 서비스가 없어요."));
        submission.approve(subscription);
        int skipped = importAiSteps(submission, subscription.getId(), importAiSteps);
        importDetails(submission, subscription, importDetails, importIcon);
        screenshots.deleteForSubmission(submissionId);
        return new ApprovalResult(subscription.getId(), skipped);
    }

    // 체크했고 제보에 값이 있는 칸만 바꾼다 (해지하는 곳·주의할 점은 따로따로)
    private void importDetails(Submission submission, Subscription subscription, boolean importDetails, boolean importIcon) {
        if (importDetails && !submission.hasGuideContext()) {
            boolean hasCaution = submission.getCaution() != null && !submission.getCaution().isBlank();
            subscription.changeChannelsAndCaution(
                    submission.getChannels().isEmpty() ? subscription.getChannels() : submission.getChannels(),
                    hasCaution ? submission.getCaution() : subscription.getCaution());
        }
        if (importIcon && submission.getIcon() != null) {
            subscription.changeIcon(submission.getIcon());
        }
    }

    // 체크했고 AI 단계가 있으면 서비스의 해지 단계를 AI 단계로 바꾼다.
    // "캡처로 보여 주기" 계획은 원본 캡처를 지우기 전에 안내용 이미지로 만든다. 돌려주는 값은 다시 확인이 필요해 뺀 캡처 수
    private int importAiSteps(Submission submission, Long subscriptionId, boolean importAiSteps) {
        if (!importAiSteps) return 0;
        List<AiStep> reviewSteps = getReviewSteps(submission);
        StepCaptureService.Materialized materialized = stepCaptures.materialize(submission.getId(), reviewSteps);
        if (submission.hasGuideContext()) {
            paymentGuideService.publishReport(submission, materialized.steps());
            return materialized.skipped();
        }
        List<GuideStepForm> steps = materialized.steps().stream().map(AiStep::toForm).toList();
        if (!steps.isEmpty()) {
            guideAdminService.replaceSteps(subscriptionId, steps);
        }
        return materialized.skipped();
    }

    @Transactional
    public void reject(Long submissionId) {
        getPendingSubmission(submissionId).reject();
        screenshots.deleteForSubmission(submissionId);
    }

    private Submission getPendingSubmission(Long id) {
        Submission submission = submissionRepository.lockById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!submission.isPending()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 처리한 제보예요.");
        }
        return submission;
    }
}
