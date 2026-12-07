package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.ai.PlanAdviceClient;
import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.dto.PlanAdviceContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PlanRecommendationServiceTest {
    private PlanAdviceContextService contexts;
    private PlanAdviceClient adviceClient;
    private UserAlertPreferenceService preferences;
    private PlanRecommendationService service;

    @BeforeEach
    void setUp() {
        contexts = mock(PlanAdviceContextService.class);
        adviceClient = mock(PlanAdviceClient.class);
        preferences = mock(UserAlertPreferenceService.class);
        service = new PlanRecommendationService(contexts, adviceClient, preferences);
    }

    @Test
    void consentOffNeverBuildsContextOrCallsAi() {
        AppUser owner = mock(AppUser.class);
        when(preferences.aiPlanAdviceEnabled(owner)).thenReturn(false);

        String result = service.advise(owner, 22L);

        assertEquals("AI 요금제 비교를 사용하려면 알림 설정에서 정보 제공에 동의해 주세요.", result);
        verifyNoInteractions(contexts, adviceClient);
    }

    @Test
    void missingVerifiedComparisonFactsNeverCallsAi() {
        AppUser owner = mock(AppUser.class);
        when(preferences.aiPlanAdviceEnabled(owner)).thenReturn(true);
        when(adviceClient.isAvailable()).thenReturn(true);
        when(contexts.build(owner, 22L)).thenReturn(
                PlanAdviceContextService.ContextResult.unavailable("검증된 요금제 근거가 부족해요."));

        assertEquals("검증된 요금제 근거가 부족해요.", service.advise(owner, 22L));

        verify(contexts).build(owner, 22L);
        verify(adviceClient, never()).advise(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void sendsOnlyTheSelectedOwnersComparisonContextAfterExplicitConsent() {
        AppUser owner = mock(AppUser.class);
        PlanAdviceContext context = new PlanAdviceContext("서비스", "현재 요금제", BigDecimal.valueOf(10000), 4,
                "현재 혜택", LocalDate.of(2026, 12, 1),
                List.of(new PlanAdviceContext.AlternativePlan("대안", BigDecimal.valueOf(15000),
                        BigDecimal.valueOf(5000), "대안 혜택", LocalDate.of(2026, 12, 1))));
        when(preferences.aiPlanAdviceEnabled(owner)).thenReturn(true);
        when(adviceClient.isAvailable()).thenReturn(true);
        when(contexts.build(owner, 22L)).thenReturn(PlanAdviceContextService.ContextResult.available(context));
        when(adviceClient.advise(context)).thenReturn("현재 요금제를 유지해도 좋아요.");

        assertEquals("현재 요금제를 유지해도 좋아요.", service.advise(owner, 22L));

        verify(contexts).build(owner, 22L);
        verify(adviceClient).advise(context);
    }
}
