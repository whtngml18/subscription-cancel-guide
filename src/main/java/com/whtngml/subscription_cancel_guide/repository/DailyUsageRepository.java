package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.AppUser;
import com.whtngml.subscription_cancel_guide.domain.DailyUsage;
import com.whtngml.subscription_cancel_guide.domain.DeviceSource;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DailyUsageRepository extends JpaRepository<DailyUsage, Long> {
    Optional<DailyUsage> findByUserSubscriptionAndDateAndSource(UserSubscription userSubscription, LocalDate date, DeviceSource source);

    List<DailyUsage> findAllByUserSubscriptionAndDateGreaterThanEqualOrderByDateAsc(UserSubscription userSubscription, LocalDate from);

    @Modifying
    @Query("delete from DailyUsage usage where usage.userSubscription.owner = :owner and usage.source = :source")
    int deleteForOwnerAndSource(AppUser owner, DeviceSource source);
}
