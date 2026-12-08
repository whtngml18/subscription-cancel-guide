package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServiceSearchAlias {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subscription_id", nullable = false)
    private Subscription subscription;

    // MySQL 전용 enum 칸이 아닌 문자 칸으로 저장해, 별칭 종류를 늘려도 칸을 바꿀 필요가 없게 한다
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private SearchAliasType type;

    @Column(name = "alias_value", nullable = false, length = 250)
    private String value;

    public ServiceSearchAlias(Subscription subscription) {
        this.subscription = subscription;
    }

    public void update(SearchAliasType type, String value) {
        this.type = type;
        this.value = value;
    }
}

