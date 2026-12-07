package com.whtngml.subscription_cancel_guide.dto;

import java.util.List;

public record CalculatorServiceOption(Long serviceId, String serviceName, Long iconId,
                                      List<CalculatorPlan> plans) {
}
