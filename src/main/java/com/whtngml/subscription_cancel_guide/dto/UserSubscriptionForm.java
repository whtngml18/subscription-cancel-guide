package com.whtngml.subscription_cancel_guide.dto;

import com.whtngml.subscription_cancel_guide.domain.BillingPeriod;
import com.whtngml.subscription_cancel_guide.domain.PaymentRoute;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter @Setter
public class UserSubscriptionForm {
    private Long planId;

    @Size(max = 100, message = "서비스 이름은 100자까지 입력할 수 있어요.")
    private String serviceName;

    @Size(max = 100, message = "요금제 이름은 100자까지 입력할 수 있어요.")
    private String planName;

    @NotNull(message = "실제 결제 금액을 입력해 주세요.")
    @DecimalMin(value = "0.01", message = "결제 금액은 0원보다 커야 해요.")
    private BigDecimal billingAmountKrw;

    @NotNull(message = "결제 주기를 선택해 주세요.")
    private BillingPeriod billingPeriod = BillingPeriod.MONTHLY;

    @NotNull(message = "다음 결제일을 입력해 주세요.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate nextBillingDate;

    @NotNull(message = "결제처를 선택해 주세요.")
    private PaymentRoute paymentRoute = PaymentRoute.WEBSITE;

    @Min(value = 0, message = "이용 횟수는 0 이상이어야 해요.")
    @Max(value = 10000, message = "월 이용 횟수는 10,000 이하로 입력해 주세요.")
    private Integer monthlyUsageCount;

    private boolean inAppAlertEnabled;

    private boolean emailAlertEnabled;

    public static UserSubscriptionForm from(UserSubscription subscription) {
        UserSubscriptionForm form = new UserSubscriptionForm();
        form.setPlanId(subscription.getPlan() == null ? null : subscription.getPlan().getId());
        form.setServiceName(subscription.getServiceName());
        form.setPlanName(subscription.getPlanName());
        form.setBillingAmountKrw(subscription.getBillingAmountKrw());
        form.setBillingPeriod(subscription.getBillingPeriod());
        form.setNextBillingDate(subscription.getNextBillingDate());
        form.setPaymentRoute(subscription.getPaymentRoute());
        form.setMonthlyUsageCount(subscription.getMonthlyUsageCount());
        form.setInAppAlertEnabled(subscription.isInAppAlertEnabled());
        form.setEmailAlertEnabled(subscription.isEmailAlertEnabled());
        return form;
    }
}
