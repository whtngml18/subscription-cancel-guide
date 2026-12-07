package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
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

    @Enumerated(EnumType.STRING)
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

