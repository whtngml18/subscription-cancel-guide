package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "subscription_usage_record", uniqueConstraints = @UniqueConstraint(
        name = "uk_usage_subscription_period", columnNames = {"user_subscription_id", "period_start"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SubscriptionUsageRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_subscription_id", nullable = false)
    private UserSubscription userSubscription;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    @Column(nullable = false)
    private int usageCount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UsageRecordSource source = UsageRecordSource.MANUAL;

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    public SubscriptionUsageRecord(UserSubscription userSubscription, LocalDate periodStart, int usageCount) {
        this.userSubscription = userSubscription;
        this.periodStart = periodStart.withDayOfMonth(1);
        this.usageCount = usageCount;
        this.source = UsageRecordSource.MANUAL;
        this.updatedAt = LocalDateTime.now();
    }

    public void update(int usageCount) {
        this.usageCount = usageCount;
        this.updatedAt = LocalDateTime.now();
    }
}
