package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.Category;
import com.whtngml.subscription_cancel_guide.domain.GuideStep;
import com.whtngml.subscription_cancel_guide.domain.IconImage;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.dto.GuideStepForm;
import com.whtngml.subscription_cancel_guide.dto.ScreenSpec;
import com.whtngml.subscription_cancel_guide.dto.SubscriptionForm;
import com.whtngml.subscription_cancel_guide.repository.CategoryRepository;
import com.whtngml.subscription_cancel_guide.repository.FeedbackRepository;
import com.whtngml.subscription_cancel_guide.repository.GuideStepRepository;
import com.whtngml.subscription_cancel_guide.repository.ServiceScreenRepository;
import com.whtngml.subscription_cancel_guide.repository.ServiceSearchAliasRepository;
import com.whtngml.subscription_cancel_guide.repository.SubmissionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionPlanRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GuideAdminService {

    private final CategoryRepository categoryRepository;
    private final CategoryService categoryService;
    private final SubscriptionRepository subscriptionRepository;
    private final GuideStepRepository guideStepRepository;
    private final ServiceScreenRepository serviceScreenRepository;
    private final FeedbackRepository feedbackRepository;
    private final SubmissionRepository submissionRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final ServiceSearchAliasRepository serviceSearchAliasRepository;
    private final com.whtngml.subscription_cancel_guide.repository.PaymentGuideRepository paymentGuideRepository;
    private final StepCaptureService stepCaptures;
    private final com.whtngml.subscription_cancel_guide.repository.ServiceIdentifierRepository serviceIdentifierRepository;

    // ---------- 서비스 ----------

    public Subscription getSubscription(Long id) {
        return subscriptionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public boolean isSlugTaken(String slug, Long excludeId) {
        if (excludeId == null) {
            return subscriptionRepository.existsBySlug(slug);
        }
        return subscriptionRepository.existsBySlugAndIdNot(slug, excludeId);
    }

    @Transactional
    public Long createSubscription(SubscriptionForm form, IconImage icon) {
        Subscription subscription = new Subscription(
                getCategory(form),
                form.getName(),
                form.getSlug(),
                form.getBrandColor(),
                form.getRefundInfo(),
                form.getVerifiedAt()
        );
        applyDetails(subscription, form, icon);
        return subscriptionRepository.save(subscription).getId();
    }

    @Transactional
    public void updateSubscription(Long id, SubscriptionForm form, IconImage icon) {
        Subscription subscription = getSubscription(id);
        subscription.update(
                getCategory(form),
                form.getName(),
                form.getSlug(),
                form.getBrandColor(),
                form.getRefundInfo(),
                form.getVerifiedAt()
        );
        applyDetails(subscription, form, icon);
    }

    // 해지 정보 칸. 빈 글자는 null로 저장하고, 새 아이콘이 없으면 지금 아이콘을 그대로 둔다.
    private void applyDetails(Subscription subscription, SubscriptionForm form, IconImage icon) {
        subscription.updateDetails(form.getChannels(), blankToNull(form.getCaution()), form.getDifficulty(),
                blankToNull(form.getOfficialCancelUrl()), form.getEstimatedMinutes());
        if (icon != null) {
            subscription.changeIcon(icon);
        }
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    @Transactional
    public void deleteSubscription(Long id) {
        Subscription subscription = getSubscription(id);
        // 단계와 결제처 안내에 붙은 실제 캡처도 함께 지운다
        Set<Long> captureIds = new HashSet<>(stepCaptureIds(subscription));
        paymentGuideRepository.findAllBySubscription_IdOrderByRouteAscModeAscIdAsc(id)
                .forEach(guide -> captureIds.addAll(stepCaptures.captureIds(guide.getIllustrationJson())));
        subscriptionPlanRepository.deleteAllBySubscription_Id(id);
        serviceSearchAliasRepository.deleteAllBySubscription_Id(id);
        serviceIdentifierRepository.deleteAllBySubscription_Id(id);
        paymentGuideRepository.deleteAllBySubscription_Id(id);
        guideStepRepository.deleteAllBySubscription(subscription);
        serviceScreenRepository.deleteAllBySubscription_Id(id);
        feedbackRepository.deleteAllBySubscription(subscription);
        submissionRepository.findAllBySubscriptionOrderByCreatedAtDesc(subscription)
                .forEach(Submission::unlink);
        subscriptionRepository.delete(subscription);
        stepCaptures.deleteCaptures(captureIds);
    }

    private List<Long> stepCaptureIds(Subscription subscription) {
        return guideStepRepository.findAllBySubscriptionOrderByStepOrderAsc(subscription).stream()
                .map(GuideStep::getCaptureId).filter(Objects::nonNull).toList();
    }

    // ---------- 해지 단계 ----------

    public List<GuideStep> getSteps(Subscription subscription) {
        return guideStepRepository.findAllBySubscriptionOrderByStepOrderAsc(subscription);
    }

    public GuideStep getStep(Long subscriptionId, Long stepId) {
        return guideStepRepository.findById(stepId)
                .filter(step -> step.getSubscription().getId().equals(subscriptionId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public boolean isStepOrderTaken(Long subscriptionId, int stepOrder, Long excludeStepId) {
        Subscription subscription = getSubscription(subscriptionId);
        if (excludeStepId == null) {
            return guideStepRepository.existsBySubscriptionAndStepOrder(subscription, stepOrder);
        }
        return guideStepRepository.existsBySubscriptionAndStepOrderAndIdNot(subscription, stepOrder, excludeStepId);
    }

    // 관리자 폼으로 만들 때는 요청의 captureId를 쓰지 않는다 (실제 캡처는 승인 때만 붙는다)
    @Transactional
    public void createStep(Long subscriptionId, GuideStepForm form) {
        createStep(subscriptionId, form, null);
    }

    private void createStep(Long subscriptionId, GuideStepForm form, Long captureId) {
        GuideStep step = new GuideStep(
                getSubscription(subscriptionId),
                form.getStepOrder(),
                form.getScreenName(),
                form.getTargetLabel(),
                form.getPosition(),
                form.getDescription(),
                form.getOtherMenus()
        );
        step.updateScreenSpec(checkedSpec(form));
        step.attachCapture(captureId);
        guideStepRepository.save(step);
    }

    // 그림 명세는 검사를 통과한 것만 저장한다 (비었거나 틀리면 예전 그림으로 그린다)
    private static String checkedSpec(GuideStepForm form) {
        ScreenSpec spec = ScreenSpec.readOrNull(form.getScreenSpecJson());
        return spec == null ? null : spec.write();
    }

    // 기존 단계를 모두 지우고 AI가 나눈 단계로 바꾼다
    @Transactional
    public void replaceSteps(Long subscriptionId, List<GuideStepForm> forms) {
        Subscription subscription = getSubscription(subscriptionId);
        Set<Long> unused = new HashSet<>(stepCaptureIds(subscription));
        guideStepRepository.deleteAllBySubscription(subscription);
        forms.forEach(form -> createStep(subscriptionId, form, form.getCaptureId()));
        forms.forEach(form -> unused.remove(form.getCaptureId()));
        stepCaptures.deleteCaptures(unused);
    }

    @Transactional
    public void updateStep(Long subscriptionId, Long stepId, GuideStepForm form) {
        GuideStep step = getStep(subscriptionId, stepId);
        step.update(
                form.getStepOrder(),
                form.getScreenName(),
                form.getTargetLabel(),
                form.getPosition(),
                form.getDescription(),
                form.getOtherMenus()
        );
        step.updateScreenSpec(checkedSpec(form));
    }

    @Transactional
    public void deleteStep(Long subscriptionId, Long stepId) {
        GuideStep step = getStep(subscriptionId, stepId);
        Long captureId = step.getCaptureId();
        guideStepRepository.delete(step);
        stepCaptures.deleteCaptures(java.util.Collections.singleton(captureId));
    }

    /** 단계 수정 화면 [캡처 빼고 그림으로 보여 주기]: 캡처를 떼고 이미지를 지운다 */
    @Transactional
    public void removeCapture(Long subscriptionId, Long stepId) {
        GuideStep step = getStep(subscriptionId, stepId);
        Long captureId = step.getCaptureId();
        step.detachCapture();
        stepCaptures.deleteCaptures(java.util.Collections.singleton(captureId));
    }

    // 새 카테고리면 서비스 저장과 같은 트랜잭션에서 만든다 (서비스 저장이 실패하면 함께 취소된다)
    private Category getCategory(SubscriptionForm form) {
        if (form.isNewCategory()) {
            return categoryService.create(form.getNewCategoryName(), form.getNewCategorySlug());
        }
        return categoryRepository.findById(form.getCategoryId())
                .orElseThrow(() -> new IllegalArgumentException("없는 카테고리예요."));
    }
}
