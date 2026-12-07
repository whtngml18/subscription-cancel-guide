package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.SubscriptionPlan;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, Long> {
    List<SubscriptionPlan> findAllBySubscription_IdOrderById(Long subscriptionId);
    void deleteAllBySubscription_Id(Long subscriptionId);
    List<SubscriptionPlan> findAllByActiveTrue();
 @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "subscription")
 List<SubscriptionPlan> findAllByActiveTrueOrderBySubscription_NameAscNameAsc();
}

