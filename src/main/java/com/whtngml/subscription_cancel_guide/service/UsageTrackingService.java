package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.SubscriptionUsageRecord;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import com.whtngml.subscription_cancel_guide.dto.UsageRecordForm;
import com.whtngml.subscription_cancel_guide.repository.SubscriptionUsageRecordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UsageTrackingService {
    private final UserSubscriptionService subscriptions;
    private final SubscriptionUsageRecordRepository records;

    @Transactional(readOnly = true)
    public List<SubscriptionUsageRecord> history(AppUser owner, Long subscriptionId) {
        subscriptions.get(owner, subscriptionId);
        return records.findTop24ByUserSubscription_IdOrderByPeriodStartDesc(subscriptionId);
    }

    @Transactional
    public void save(AppUser owner, Long subscriptionId, UsageRecordForm form) {
        UserSubscription subscription = subscriptions.get(owner, subscriptionId);
        LocalDate month = form.getPeriodStart().withDayOfMonth(1);
        SubscriptionUsageRecord record = records.findByUserSubscription_IdAndPeriodStart(subscriptionId, month)
                .map(existing -> { existing.update(form.getUsageCount()); return existing; })
                .orElseGet(() -> new SubscriptionUsageRecord(subscription, month, form.getUsageCount()));
        records.save(record);
        List<SubscriptionUsageRecord> latest = records.findTop24ByUserSubscription_IdOrderByPeriodStartDesc(subscriptionId);
        subscription.updateMonthlyUsageCount(latest.isEmpty() ? null : latest.get(0).getUsageCount());
    }
}
