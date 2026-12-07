package com.whtngml.subscription_cancel_guide.controller;

import com.whtngml.subscription_cancel_guide.domain.BillingPeriod;
import com.whtngml.subscription_cancel_guide.dto.CalculatorPlan;
import com.whtngml.subscription_cancel_guide.dto.CalculatorServiceOption;
import com.whtngml.subscription_cancel_guide.service.CalculatorService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.math.BigDecimal;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
@RequiredArgsConstructor
public class CalculatorController {
    private final CalculatorService calculator;

    @GetMapping("/calculator")
    public String calculator(Model model) {
        List<CalculatorPlan> plans = calculator.plans();
        boolean preview = plans.isEmpty();
        if (preview) {
            plans = List.of(
                    new CalculatorPlan(-1L, -1L, "넷플릭스", "스탠다드", "KRW", BillingPeriod.MONTHLY, new BigDecimal("13500"), new BigDecimal("13500"), "동시 시청 2대 · Full HD", false, null, "OTT", null),
                    new CalculatorPlan(-2L, -2L, "멜론", "스트리밍 이용권", "KRW", BillingPeriod.MONTHLY, new BigDecimal("10900"), new BigDecimal("10900"), "음악 무제한 감상", false, null, "음악", null),
                    new CalculatorPlan(-3L, -3L, "티빙", "베이직 · 연간", "KRW", BillingPeriod.YEARLY, new BigDecimal("99000"), new BigDecimal("8250"), "연간 이용권", false, null, "OTT", null),
                    new CalculatorPlan(-4L, -4L, "스포티파이", "프리미엄", "KRW", BillingPeriod.MONTHLY, new BigDecimal("10900"), new BigDecimal("10900"), "음악 무제한 감상", false, null, "음악", null),
                    new CalculatorPlan(-5L, -2L, "멜론", "스트리밍 클럽", "KRW", BillingPeriod.MONTHLY, new BigDecimal("10900"), new BigDecimal("10900"), "음악 무제한 감상", false, null, "음악", null)
            );
        }
        Map<Long, List<CalculatorPlan>> grouped = plans.stream().collect(Collectors.groupingBy(
                CalculatorPlan::serviceId, LinkedHashMap::new, Collectors.toList()));
        List<CalculatorServiceOption> serviceOptions = grouped.values().stream().map(servicePlans -> {
            CalculatorPlan first = servicePlans.get(0);
            return new CalculatorServiceOption(first.serviceId(), first.serviceName(), first.iconId(), servicePlans);
        }).toList();
        model.addAttribute("plans", plans);
        model.addAttribute("serviceOptions", serviceOptions);
        model.addAttribute("previewPrices", preview);
        return "calculator";
    }
}
