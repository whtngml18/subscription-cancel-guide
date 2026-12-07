package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/** 사용자가 직접 관리하는 결제 정보. 공개 서비스·요금제 데이터와 분리해 보관한다. */
@Entity
@Table(name = "user_subscription")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserSubscription {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser owner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "service_id")
    private Subscription service;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "plan_id")
    private SubscriptionPlan plan;

    @Column(nullable = false, length = 100)
    private String serviceName;

    @Column(nullable = false, length = 100)
    private String planName;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal monthlyCostKrw;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal billingAmountKrw;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private BillingPeriod billingPeriod;

    @Column(nullable = false)
    private LocalDate nextBillingDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentRoute paymentRoute;

    @Column(nullable = false)
    private boolean active = true;

    private LocalDate canceledAt;

    private Integer monthlyUsageCount;

    @Column(nullable = false)
    private boolean inAppAlertEnabled;

    @Column(nullable = false)
    private boolean emailAlertEnabled;

    public UserSubscription(AppUser owner, Subscription service, SubscriptionPlan plan,
                            String serviceName, String planName, BigDecimal monthlyCostKrw,
                            BigDecimal billingAmountKrw, BillingPeriod billingPeriod,
                            LocalDate nextBillingDate, PaymentRoute paymentRoute, Integer monthlyUsageCount,
                            boolean inAppAlertEnabled, boolean emailAlertEnabled) {
        this.owner = owner;
        this.service = service;
        this.plan = plan;
        this.serviceName = serviceName;
        this.planName = planName;
        this.monthlyCostKrw = monthlyCostKrw;
        this.billingAmountKrw = billingAmountKrw;
        this.billingPeriod = billingPeriod;
        this.nextBillingDate = nextBillingDate;
        this.paymentRoute = paymentRoute;
        this.monthlyUsageCount = monthlyUsageCount;
        this.inAppAlertEnabled = inAppAlertEnabled;
        this.emailAlertEnabled = emailAlertEnabled;
    }

    public void update(Subscription service, SubscriptionPlan plan, String serviceName, String planName,
                       BigDecimal monthlyCostKrw, BigDecimal billingAmountKrw, BillingPeriod billingPeriod,
                       LocalDate nextBillingDate, PaymentRoute paymentRoute,
                       Integer monthlyUsageCount, boolean inAppAlertEnabled, boolean emailAlertEnabled) {
        this.service = service;
        this.plan = plan;
        this.serviceName = serviceName;
        this.planName = planName;
        this.monthlyCostKrw = monthlyCostKrw;
        this.billingAmountKrw = billingAmountKrw;
        this.billingPeriod = billingPeriod;
        this.nextBillingDate = nextBillingDate;
        this.paymentRoute = paymentRoute;
        this.monthlyUsageCount = monthlyUsageCount;
        this.inAppAlertEnabled = inAppAlertEnabled;
        this.emailAlertEnabled = emailAlertEnabled;
    }

    public void markCanceled(LocalDate date) {
        this.active = false;
        this.canceledAt = date;
    }

    public void updateMonthlyUsageCount(Integer monthlyUsageCount) {
        this.monthlyUsageCount = monthlyUsageCount;
    }

    public void updateAlertChannels(boolean inAppEnabled, boolean emailEnabled) {
        this.inAppAlertEnabled = inAppEnabled;
        this.emailAlertEnabled = emailEnabled;
    }

    public BigDecimal getEstimatedCostPerUseKrw() {
        if (monthlyUsageCount == null || monthlyUsageCount <= 0) return null;
        return monthlyCostKrw.divide(BigDecimal.valueOf(monthlyUsageCount), 0, RoundingMode.HALF_UP);
    }
}
