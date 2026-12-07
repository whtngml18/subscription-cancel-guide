package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.ai.PlanAdviceClient;
import com.whtngml.subscription_cancel_guide.domain.AppUser;
import org.springframework.stereotype.Service;

@Service
public class PlanRecommendationService {
    private final PlanAdviceContextService contexts;
    private final PlanAdviceClient adviceClient;
    private final UserAlertPreferenceService preferences;

    public PlanRecommendationService(PlanAdviceContextService contexts, PlanAdviceClient adviceClient,
                                     UserAlertPreferenceService preferences) {
        this.contexts = contexts;
        this.adviceClient = adviceClient;
        this.preferences = preferences;
    }

    public String advise(AppUser owner, Long userSubscriptionId) {
        if (!preferences.aiPlanAdviceEnabled(owner)) {
            return "AI 요금제 비교를 사용하려면 알림 설정에서 정보 제공에 동의해 주세요.";
        }
        if (!adviceClient.isAvailable()) {
            return "AI 추천 연결이 아직 설정되지 않았어요. 등록한 요금제와 이용 횟수로 직접 비교해 주세요.";
        }
        PlanAdviceContextService.ContextResult result = contexts.build(owner, userSubscriptionId);
        if (!result.available()) return result.unavailableReason();
        return adviceClient.advise(result.context());
    }
}
