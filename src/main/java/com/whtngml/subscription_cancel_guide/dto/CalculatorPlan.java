package com.whtngml.subscription_cancel_guide.dto;
import com.whtngml.subscription_cancel_guide.domain.*;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
public record CalculatorPlan(Long id,Long serviceId,String serviceName,String name,String currency,
 BillingPeriod period,BigDecimal amount,BigDecimal monthlyKrw,String benefits,boolean verified,Long iconId,
 String categoryName,String serviceSlug) {
 public String amountLabel(){return NumberFormat.getNumberInstance(Locale.KOREA).format(amount)+" "+currency+(period==BillingPeriod.YEARLY?"/년":"/월");}
 public String monthlyLabel(){return monthlyKrw==null?"원화 환산 확인 필요":"월 "+NumberFormat.getIntegerInstance(Locale.KOREA).format(monthlyKrw)+"원";}
}
