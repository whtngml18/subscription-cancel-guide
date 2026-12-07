package com.whtngml.subscription_cancel_guide.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanAdviceRulesTest {
    @Test
    void doesNotRecommendHigherPlansFromUsageFrequencyAlone() {
        String prompt = PlanAdviceRules.systemPrompt();

        assertTrue(prompt.contains("월 이용 횟수는 이용 빈도일 뿐 특정 기능을 사용했다는 근거가 아닙니다."));
        assertTrue(prompt.contains("횟수만으로 더 비싼 상위 요금제를 추천하지 마세요."));
        assertTrue(prompt.contains("monthlyDifferenceKrw"));
        assertTrue(!prompt.contains("1회 비용"));
    }
}
