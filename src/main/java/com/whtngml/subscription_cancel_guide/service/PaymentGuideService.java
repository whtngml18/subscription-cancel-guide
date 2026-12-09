package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.ai.AiStepsJson;
import com.whtngml.subscription_cancel_guide.ai.StepParseException;
import com.whtngml.subscription_cancel_guide.domain.GuideDevice;
import com.whtngml.subscription_cancel_guide.domain.GuideMode;
import com.whtngml.subscription_cancel_guide.domain.PaymentGuide;
import com.whtngml.subscription_cancel_guide.domain.PaymentRoute;
import com.whtngml.subscription_cancel_guide.domain.Submission;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.dto.AiStep;
import com.whtngml.subscription_cancel_guide.dto.AiStepsResult;
import com.whtngml.subscription_cancel_guide.dto.GuideStepForm;
import com.whtngml.subscription_cancel_guide.dto.PaymentGuideForm;
import com.whtngml.subscription_cancel_guide.repository.PaymentGuideRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentGuideService {
    private final SubscriptionRepository subscriptions;
    private final PaymentGuideRepository guides;
    private final Validator validator;
    private final AiStepsJson aiStepsJson;
    private final StepCaptureService stepCaptures;
    private final EntityManager entityManager;

    public PaymentGuideForm form(Long subscriptionId) {
        subscriptions.findById(subscriptionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        PaymentGuideForm form = new PaymentGuideForm();
        for (PaymentGuide guide : guides.findAllBySubscription_IdOrderByRouteAscModeAscIdAsc(subscriptionId)) {
            var row = new PaymentGuideForm.Row();
            row.setId(guide.getId());
            row.setRoute(guide.getRoute());
            row.setMode(guide.getMode());
            row.setDevice(guide.getDevice());
            row.setTitle(guide.getTitle());
            row.setInstructions(guide.getInstructions());
            row.setCaution(guide.getCaution());
            row.setOfficialUrl(guide.getOfficialUrl());
            row.setVerifiedAt(guide.getVerifiedAt());
            form.getRows().add(row);
        }
        return form;
    }

    @Transactional
    public void save(Long subscriptionId, PaymentGuideForm form) {
        if (!validator.validate(form).isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Subscription subscription = lockSubscription(subscriptionId);
        var old = guides.findAllBySubscription_IdOrderByRouteAscModeAscIdAsc(subscriptionId)
                .stream().collect(Collectors.toMap(PaymentGuide::getId, guide -> guide));
        Set<Long> kept = new HashSet<>();
        Set<GuideKey> keys = new HashSet<>();
        for (PaymentGuideForm.Row row : form.getRows()) {
            if (row.empty()) continue;
            var key = new GuideKey(row.getRoute(), row.getMode(), row.getDevice());
            if (!keys.add(key)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "같은 결제처·안내 종류·기기의 안내는 하나만 등록할 수 있어요.");
            }
            PaymentGuide guide = row.getId() == null ? new PaymentGuide(subscription) : old.get(row.getId());
            if (guide == null || (row.getId() != null && kept.contains(row.getId()))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            }
            guide.update(row.getRoute(), row.getMode(), row.getDevice(), row.getTitle().strip(),
                    row.getInstructions().strip(), blank(row.getCaution()), blank(row.getOfficialUrl()), row.getVerifiedAt());
            guides.save(guide);
            kept.add(guide.getId());
        }
        List<PaymentGuide> removed = old.values().stream().filter(guide -> !kept.contains(guide.getId())).toList();
        Set<Long> removedCaptures = new HashSet<>();
        removed.forEach(guide -> removedCaptures.addAll(stepCaptures.captureIds(guide.getIllustrationJson())));
        guides.deleteAll(removed);
        stepCaptures.deleteCaptures(removedCaptures);
    }

    // 같은 서비스라도 결제처·안내 종류·기기가 일치하는 한 항목만 변경한다.
    @Transactional
    public void publishReport(Submission report, List<AiStep> steps) {
        Subscription subscription = lockSubscription(report.getSubscription().getId());
        PaymentGuide guide = guides.findAllBySubscription_IdAndModeOrderByRouteAscIdAsc(subscription.getId(), report.getGuideMode())
                .stream().filter(item -> item.getRoute() == report.getPaymentRoute() && item.getDevice() == report.getGuideDevice())
                .findFirst().orElseGet(() -> new PaymentGuide(subscription));
        String title = report.getGuideDevice().getPublicLabel() + " " + report.getGuideMode().getLabel();
        guide.update(report.getPaymentRoute(), report.getGuideMode(), report.getGuideDevice(), title,
                report.getRawText(), report.getCaution(), report.getOfficialGuideUrl(), LocalDate.now(ZoneId.of("Asia/Seoul")));

        Set<Long> oldCaptures = stepCaptures.captureIds(guide.getIllustrationJson());
        String illustrations = null;
        if (steps != null && !steps.isEmpty()) {
            // 캡처 번호와 검토 메모는 공개 안내에 옮기지 않는다(한 번 읽어 다듬음). 실제 캡처는 승인 때 만든 이미지 번호만 남는다
            illustrations = aiStepsJson.write(aiStepsJson.read(aiStepsJson.write(new AiStepsResult(null, steps))));
        }
        guide.attachIllustrations(illustrations);
        guides.save(guide);
        Set<Long> unused = new HashSet<>(oldCaptures);
        unused.removeAll(stepCaptures.captureIds(illustrations));
        stepCaptures.deleteCaptures(unused);
    }

    public Map<Long, List<GuideStepForm>> illustrations(List<PaymentGuide> paymentGuides) {
        Map<Long, List<GuideStepForm>> result = new HashMap<>();
        for (PaymentGuide guide : paymentGuides) {
            if (guide.getIllustrationJson() == null) continue;
            try {
                result.put(guide.getId(), aiStepsJson.read(guide.getIllustrationJson()).steps()
                        .stream().map(AiStep::toForm).toList());
            } catch (StepParseException exception) {
                log.warn("공개 안내 그림을 읽지 못함 (안내 {}): {}", guide.getId(), exception.getMessage());
            }
        }
        return result;
    }

    private Subscription lockSubscription(Long id) {
        Subscription subscription = entityManager.find(Subscription.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (subscription == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return subscription;
    }

    private String blank(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private record GuideKey(PaymentRoute route, GuideMode mode, GuideDevice device) {}
}
