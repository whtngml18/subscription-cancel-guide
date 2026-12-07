package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.NotificationChannel;
import com.whtngml.subscription_cancel_guide.domain.NotificationDelivery;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {
    Optional<NotificationDelivery> findByUserSubscription_IdAndBillingDateAndChannel(
            Long subscriptionId, java.time.LocalDate billingDate, NotificationChannel channel);

    boolean existsByUserSubscription_IdAndBillingDateAndChannel(
            Long subscriptionId, java.time.LocalDate billingDate, NotificationChannel channel);

    @EntityGraph(attributePaths = "userSubscription")
    List<NotificationDelivery> findTop20ByUserSubscription_Owner_IdOrderByCreatedAtDesc(Long ownerId);
    void deleteAllByUserSubscription_Id(Long subscriptionId);
}
