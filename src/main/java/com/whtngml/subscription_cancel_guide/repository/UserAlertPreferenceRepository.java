package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.UserAlertPreference;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserAlertPreferenceRepository extends JpaRepository<UserAlertPreference, Long> {
    @EntityGraph(attributePaths = "owner")
    Optional<UserAlertPreference> findByOwner_Id(Long ownerId);
}
