package com.whtngml.subscription_cancel_guide.repository;

import com.whtngml.subscription_cancel_guide.domain.Category;
import com.whtngml.subscription_cancel_guide.domain.Subscription;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    // 요금제·검색 표기를 저장하는 동안 같은 서비스를 다른 요청이 동시에 고치지 못하게 잠근다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Subscription s where s.id = :id")
    Optional<Subscription> findForCatalogUpdate(@Param("id") Long id);

    Optional<Subscription> findBySlug(String slug);

    // 홈 전체 목록: 카테고리를 함께 읽어 서비스마다 추가 조회가 생기지 않게 한다
    @EntityGraph(attributePaths = "category")
    List<Subscription> findAllByOrderByNameAsc();

    Page<Subscription> findAllByCategory(Category category, Pageable pageable);

    Page<Subscription> findByNameContainingIgnoreCaseOrSlugContainingIgnoreCase(String name, String slug, Pageable pageable);

    Optional<Subscription> findFirstByNameIgnoreCase(String name);

    boolean existsBySlug(String slug);

    long countByCategory(Category category);

    // 이 아이콘이 서비스에 연결돼 있는지 (공개 /icons/{id}에서 확인)
    boolean existsByIcon_Id(Long iconId);

    boolean existsBySlugAndIdNot(String slug, Long id);
}
