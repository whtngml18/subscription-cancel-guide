package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.IdentifierKind;
import com.whtngml.subscription_cancel_guide.domain.ServiceIdentifier;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ServiceIdentifierRepository extends JpaRepository<ServiceIdentifier, Long> {
    List<ServiceIdentifier> findAllBySubscription_IdOrderByKindAscValueAsc(Long subscriptionId);

    Optional<ServiceIdentifier> findByKindAndValue(IdentifierKind kind, String value);

    List<ServiceIdentifier> findAllBySubscription_IdInAndKindIn(Collection<Long> subscriptionIds, Collection<IdentifierKind> kinds);

    void deleteAllBySubscription_Id(Long subscriptionId);
}
