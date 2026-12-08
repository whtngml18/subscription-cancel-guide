package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 결과가 0건이었던 검색어. 관리자가 별칭을 추가하거나 새 서비스를 등록하는 데 쓴다.
 * 개인정보를 남기지 않도록 검색어(정리한 값과 마지막으로 친 모양)와 횟수·시각만 저장한다.
 */
@Entity
@Table(name = "search_miss", uniqueConstraints = @UniqueConstraint(columnNames = "query_key"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SearchMiss {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** ServiceSearch.normalize로 정리한 검색어 (같은 검색어를 하나로 모은다) */
    @Column(name = "query_key", nullable = false, length = 50)
    private String query;

    /** 사용자가 마지막으로 친 모양. 별칭으로 추가할 때 이 값을 쓴다 */
    @Column(nullable = false, length = 50)
    private String sample;

    @Column(name = "miss_count", nullable = false)
    private int count;

    @Column(nullable = false)
    private LocalDateTime firstSeenAt;

    @Column(nullable = false)
    private LocalDateTime lastSeenAt;

    public SearchMiss(String query, String sample) {
        this.query = query;
        this.sample = sample;
        this.count = 1;
        this.firstSeenAt = LocalDateTime.now();
        this.lastSeenAt = this.firstSeenAt;
    }

    public void hit(String sample) {
        this.sample = sample;
        this.count++;
        this.lastSeenAt = LocalDateTime.now();
    }
}
