package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface UserSubscriptionRepository extends JpaRepository<UserSubscription, Long> {
    @EntityGraph(attributePaths = {"service", "plan"})
    List<UserSubscription> findAllByOwner_IdOrderByNextBillingDateAsc(Long ownerId);

    @EntityGraph(attributePaths = {"service", "plan"})
    Optional<UserSubscription> findByIdAndOwner_Id(Long id, Long ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from UserSubscription s where s.id = :id")
    Optional<UserSubscription> findForNotificationLock(@Param("id") Long id);

    @Query("select s from UserSubscription s join fetch s.owner where s.active = true and (s.inAppAlertEnabled = true or s.emailAlertEnabled = true)")
    List<UserSubscription> findAllForNotifications();
}
