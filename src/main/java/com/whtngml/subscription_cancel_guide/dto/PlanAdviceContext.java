package com.whtngml.subscription_cancel_guide.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PlanAdviceContext(
        String serviceName,
        String selectedPlan,
        BigDecimal actualMonthlyCostKrw,
        int monthlyUsageCount,
        String currentBenefits,
        LocalDate verifiedAt,
        List<AlternativePlan> alternatives) {
    public record AlternativePlan(String name, BigDecimal monthlyCostKrw, BigDecimal monthlyDifferenceKrw,
                                  String benefits, LocalDate verifiedAt) { }
}
