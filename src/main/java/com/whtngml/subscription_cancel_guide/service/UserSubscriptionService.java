package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.BillingPeriod;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import com.whtngml.subscription_cancel_guide.domain.SubscriptionPlan;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import com.whtngml.subscription_cancel_guide.domain.SubscriptionUsageRecord;
import com.whtngml.subscription_cancel_guide.dto.UserSubscriptionForm;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionPlanRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionRepository;
import com.whtngml.subscription_cancel_guide.repository.UserSubscriptionRepository;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionUsageRecordRepository;
import com.whtngml.subscription_cancel_guide.repository.NotificationDeliveryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class UserSubscriptionService {
    private final UserSubscriptionRepository userSubscriptions;
    private final SubscriptionPlanRepository plans;
    private final SubscriptionRepository services;
    private final SubscriptionUsageRecordRepository usageRecords;
    private final NotificationDeliveryRepository deliveries;

    public UserSubscriptionService(UserSubscriptionRepository userSubscriptions,
                                   SubscriptionPlanRepository plans,
                                   SubscriptionRepository services,
                                   SubscriptionUsageRecordRepository usageRecords,
                                   NotificationDeliveryRepository deliveries) {
        this.userSubscriptions = userSubscriptions;
        this.plans = plans;
        this.services = services;
        this.usageRecords = usageRecords;
        this.deliveries = deliveries;
    }

    @Transactional(readOnly = true)
    public List<UserSubscription> list(AppUser owner) {
        return userSubscriptions.findAllByOwner_IdOrderByNextBillingDateAsc(owner.getId());
    }

    @Transactional(readOnly = true)
    public UserSubscription get(AppUser owner, Long id) {
        return userSubscriptions.findByIdAndOwner_Id(id, owner.getId())
                .orElseThrow(() -> new IllegalArgumentException("내 구독 정보를 찾을 수 없습니다."));
    }

    @Transactional
    public UserSubscription create(AppUser owner, UserSubscriptionForm form) {
        ResolvedEntry entry = resolve(form);
        UserSubscription saved = userSubscriptions.save(new UserSubscription(owner, entry.service(), entry.plan(),
                entry.serviceName(), entry.planName(), monthlyEquivalent(form.getBillingAmountKrw(), form.getBillingPeriod()),
                form.getBillingAmountKrw(), form.getBillingPeriod(), form.getNextBillingDate(), form.getPaymentRoute(),
                form.getMonthlyUsageCount(), form.isInAppAlertEnabled(), form.isEmailAlertEnabled()));
        saveCurrentMonthUsage(saved, form.getMonthlyUsageCount());
        return saved;
    }

    @Transactional
    public UserSubscription update(AppUser owner, Long id, UserSubscriptionForm form) {
        UserSubscription saved = get(owner, id);
        ResolvedEntry entry = resolve(form);
        saved.update(entry.service(), entry.plan(), entry.serviceName(), entry.planName(),
                monthlyEquivalent(form.getBillingAmountKrw(), form.getBillingPeriod()), form.getBillingAmountKrw(),
                form.getBillingPeriod(), form.getNextBillingDate(), form.getPaymentRoute(), form.getMonthlyUsageCount(),
                form.isInAppAlertEnabled(), form.isEmailAlertEnabled());
        saveCurrentMonthUsage(saved, form.getMonthlyUsageCount());
        return saved;
    }

    @Transactional
    public void markCanceled(AppUser owner, Long id) {
        get(owner, id).markCanceled(LocalDate.now(ZoneId.of("Asia/Seoul")));
    }

    @Transactional
    public void delete(AppUser owner, Long id) {
        UserSubscription saved = get(owner, id);
        usageRecords.deleteAllByUserSubscription_Id(id);
        deliveries.deleteAllByUserSubscription_Id(id);
        userSubscriptions.delete(saved);
    }

    @Transactional
    public void updateAlerts(AppUser owner, Long id, boolean inAppEnabled, boolean emailEnabled) {
        get(owner, id).updateAlertChannels(inAppEnabled, emailEnabled);
    }

    public static BigDecimal monthlyEquivalent(BigDecimal amount, BillingPeriod period) {
        return period == BillingPeriod.YEARLY
                ? amount.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP)
                : amount.setScale(2, RoundingMode.HALF_UP);
    }

    private ResolvedEntry resolve(UserSubscriptionForm form) {
        if (form.getPlanId() != null) {
            SubscriptionPlan plan = plans.findById(form.getPlanId())
                    .filter(SubscriptionPlan::isActive)
                    .orElseThrow(() -> new IllegalArgumentException("선택한 요금제를 찾을 수 없습니다."));
            Subscription service = plan.getSubscription();
            return new ResolvedEntry(service, plan, service.getName(), plan.getName());
        }
        String serviceName = clean(form.getServiceName());
        String planName = clean(form.getPlanName());
        if (serviceName == null || planName == null) {
            throw new IllegalArgumentException("직접 등록할 때는 서비스와 요금제 이름을 모두 입력해 주세요.");
        }
        Subscription knownService = services.findFirstByNameIgnoreCase(serviceName).orElse(null);
        return new ResolvedEntry(knownService, null, serviceName, planName);
    }

    private void saveCurrentMonthUsage(UserSubscription subscription, Integer count) {
        if (count == null) return;
        LocalDate month = LocalDate.now(ZoneId.of("Asia/Seoul")).withDayOfMonth(1);
        SubscriptionUsageRecord record = usageRecords
                .findByUserSubscription_IdAndPeriodStart(subscription.getId(), month)
                .map(existing -> { existing.update(count); return existing; })
                .orElseGet(() -> new SubscriptionUsageRecord(subscription, month, count));
        usageRecords.save(record);
    }

    private static String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private record ResolvedEntry(Subscription service, SubscriptionPlan plan, String serviceName, String planName) { }
}
