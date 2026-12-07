package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubscriptionPlan {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subscription_id", nullable = false)
    private Subscription subscription;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private BillingPeriod period;

    @Column(precision = 19, scale = 4)
    private BigDecimal monthlyEquivalentKrw;

    @Column(nullable = false, length = 500)
    private String sourceUrl;

    @Column(nullable = false)
    private LocalDate verifiedAt;

    @Column(length = 1000)
    private String benefits;

    @Column(nullable = false)
    private boolean active;

    public SubscriptionPlan(Subscription subscription) {
        this.subscription = subscription;
    }

    public void update(String name, BigDecimal amount, String currency, BillingPeriod period,
                       BigDecimal monthlyEquivalentKrw, String sourceUrl, LocalDate verifiedAt,
                       String benefits, boolean active) {
        this.name = name;
        this.amount = amount;
        this.currency = currency;
        this.period = period;
        this.monthlyEquivalentKrw = monthlyEquivalentKrw;
        this.sourceUrl = sourceUrl;
        this.verifiedAt = verifiedAt;
        this.benefits = benefits;
        this.active = active;
    }
}

