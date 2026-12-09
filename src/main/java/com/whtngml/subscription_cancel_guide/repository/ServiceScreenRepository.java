package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.ServiceScreen;
import com.whtngml.subscription_cancel_guide.dto.ScreenSpec;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ServiceScreenRepository extends JpaRepository<ServiceScreen, Long> {

    Optional<ServiceScreen> findBySubscription_IdAndFrameAndName(Long subscriptionId, ScreenSpec.Frame frame, String name);

    List<ServiceScreen> findAllBySubscription_IdOrderByFrameAscNameAsc(Long subscriptionId);

    Optional<ServiceScreen> findByIdAndSubscription_Id(Long id, Long subscriptionId);

    void deleteAllBySubscription_Id(Long subscriptionId);
}
