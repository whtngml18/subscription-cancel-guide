package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.SubscriptionUsageRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SubscriptionUsageRecordRepository extends JpaRepository<SubscriptionUsageRecord, Long> {
    List<SubscriptionUsageRecord> findTop24ByUserSubscription_IdOrderByPeriodStartDesc(Long subscriptionId);
    Optional<SubscriptionUsageRecord> findByUserSubscription_IdAndPeriodStart(Long subscriptionId, LocalDate periodStart);
    void deleteAllByUserSubscription_Id(Long subscriptionId);
}
