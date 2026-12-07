package com.whtngml.subscription_cancel_guide.service;
import com.whtngml.subscription_cancel_guide.dto.CalculatorPlan;import com.whtngml.subscription_cancel_guide.repository.SubscriptionPlanRepository;import lombok.RequiredArgsConstructor;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;
@Service @RequiredArgsConstructor @Transactional(readOnly=true)
public class CalculatorService {
 private final SubscriptionPlanRepository plans;
 public java.util.List<CalculatorPlan> plans(){return plans.findAllByActiveTrueOrderBySubscription_NameAscNameAsc().stream().map(this::toDto).toList();}
 public java.util.List<CalculatorPlan> plansByIds(java.util.List<Long> ids){
  if(ids==null||ids.isEmpty()) return java.util.List.of();
  java.util.Map<Long,CalculatorPlan> available=plans().stream().collect(java.util.stream.Collectors.toMap(CalculatorPlan::id,p->p));
  return ids.stream().distinct().map(available::get).filter(java.util.Objects::nonNull)
    .filter(p->"KRW".equalsIgnoreCase(p.currency())&&p.monthlyKrw()!=null&&p.monthlyKrw().signum()>0).toList();
 }
 private CalculatorPlan toDto(com.whtngml.subscription_cancel_guide.domain.SubscriptionPlan p){var icon=p.getSubscription().getIcon();return new CalculatorPlan(p.getId(),p.getSubscription().getId(),p.getSubscription().getName(),p.getName(),p.getCurrency(),p.getPeriod(),p.getAmount(),p.getMonthlyEquivalentKrw(),p.getBenefits(),true,icon==null?null:icon.getId(),
   p.getSubscription().getCategory()==null?null:p.getSubscription().getCategory().getName(),p.getSubscription().getSlug());}
}
