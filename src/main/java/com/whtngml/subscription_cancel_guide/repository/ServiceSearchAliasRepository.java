package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.ServiceSearchAlias;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ServiceSearchAliasRepository extends JpaRepository<ServiceSearchAlias, Long> {
    List<ServiceSearchAlias> findAllBySubscription_IdOrderById(Long subscriptionId);
    void deleteAllBySubscription_Id(Long subscriptionId);
}

