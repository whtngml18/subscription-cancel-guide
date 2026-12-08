package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.SearchMiss;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SearchMissRepository extends JpaRepository<SearchMiss, Long> {
    Optional<SearchMiss> findByQuery(String query);

    List<SearchMiss> findTop100ByOrderByCountDescLastSeenAtDesc();
}
