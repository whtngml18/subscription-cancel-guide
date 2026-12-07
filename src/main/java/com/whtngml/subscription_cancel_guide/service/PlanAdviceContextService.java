package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.SubscriptionPlan;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import com.whtngml.subscription_cancel_guide.dto.PlanAdviceContext;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionPlanRepository;
import com.whtngml.subscription_cancel_guide.repository.UserSubscriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class PlanAdviceContextService {
    private final UserSubscriptionRepository subscriptions;
    private final SubscriptionPlanRepository plans;

    public PlanAdviceContextService(UserSubscriptionRepository subscriptions, SubscriptionPlanRepository plans) {
        this.subscriptions = subscriptions;
        this.plans = plans;
    }

    @Transactional(readOnly = true)
    public ContextResult build(AppUser owner, Long userSubscriptionId) {
        UserSubscription selected = subscriptions.findByIdAndOwner_Id(userSubscriptionId, owner.getId())
                .orElseThrow(() -> new IllegalArgumentException("내 구독 정보를 찾을 수 없습니다."));
        if (!selected.isActive()) return ContextResult.unavailable("해지 완료된 구독은 요금제를 추천하지 않아요.");
        if (selected.getMonthlyUsageCount() == null || selected.getMonthlyUsageCount() <= 0) {
            return ContextResult.unavailable("요금제 분석을 보려면 월 이용 횟수를 먼저 입력해 주세요.");
        }
        if (selected.getPlan() == null || selected.getService() == null) {
            return ContextResult.unavailable("서비스의 공식 요금제와 혜택이 연결되어 있지 않아 추천 근거가 부족해요.");
        }

        List<SubscriptionPlan> sameServicePlans = plans.findAllBySubscription_IdOrderById(selected.getService().getId());
        SubscriptionPlan currentPlan = selected.getPlan();
        if (!currentPlan.isActive() || currentPlan.getMonthlyEquivalentKrw() == null
                || currentPlan.getMonthlyEquivalentKrw().signum() <= 0 || currentPlan.getVerifiedAt() == null) {
            return ContextResult.unavailable("현재 요금제의 검증된 월 환산 금액이 없어 비교할 수 없어요.");
        }

        List<PlanAdviceContext.AlternativePlan> alternatives = sameServicePlans.stream()
                .filter(SubscriptionPlan::isActive)
                .filter(plan -> !plan.getId().equals(currentPlan.getId()))
                .filter(plan -> plan.getMonthlyEquivalentKrw() != null && plan.getMonthlyEquivalentKrw().signum() > 0
                        && plan.getVerifiedAt() != null)
                .filter(plan -> plan.getBenefits() != null && !plan.getBenefits().isBlank())
                .limit(8)
                .map(plan -> new PlanAdviceContext.AlternativePlan(plan.getName(), plan.getMonthlyEquivalentKrw(),
                        plan.getMonthlyEquivalentKrw().subtract(selected.getMonthlyCostKrw()),
                        truncate(plan.getBenefits(), 400), plan.getVerifiedAt()))
                .toList();
        if (alternatives.isEmpty()) {
            return ContextResult.unavailable("비교 가능한 다른 요금제의 가격·혜택 정보가 아직 부족해요.");
        }

        PlanAdviceContext context = new PlanAdviceContext(selected.getServiceName(), currentPlan.getName(),
                selected.getMonthlyCostKrw(), selected.getMonthlyUsageCount(),
                truncate(currentPlan.getBenefits() == null ? "" : currentPlan.getBenefits(), 400),
                currentPlan.getVerifiedAt(), alternatives);
        return ContextResult.available(context);
    }

    private static String truncate(String value, int maxLength) {
        String cleaned = value.strip();
        return cleaned.length() > maxLength ? cleaned.substring(0, maxLength) : cleaned;
    }

    public record ContextResult(PlanAdviceContext context, String unavailableReason) {
        public static ContextResult available(PlanAdviceContext context) { return new ContextResult(context, null); }
        public static ContextResult unavailable(String reason) { return new ContextResult(null, reason); }
        public boolean available() { return context != null; }
    }
}
