package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Duration;

@Entity
@Table(name = "notification_delivery", uniqueConstraints = @UniqueConstraint(
        name = "uk_notification_subscription_date_channel",
        columnNames = {"user_subscription_id", "billing_date", "channel"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationDelivery {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_subscription_id", nullable = false)
    private UserSubscription userSubscription;
    @Column(name = "billing_date", nullable = false)
    private LocalDate billingDate;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private NotificationChannel channel;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private NotificationStatus status = NotificationStatus.PENDING;
    @Column(nullable = false, length = 500)
    private String message;
    @Column(nullable = false)
    private int attemptCount;
    private Instant lastAttemptAt;
    private Instant sentAt;
    @Column(length = 300)
    private String lastError;
    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public NotificationDelivery(UserSubscription userSubscription, LocalDate billingDate,
                                NotificationChannel channel, String message) {
        this.userSubscription = userSubscription;
        this.billingDate = billingDate;
        this.channel = channel;
        this.message = message;
    }

    public void beginAttempt() {
        this.status = NotificationStatus.PENDING;
        this.attemptCount++;
        this.lastAttemptAt = Instant.now();
        this.lastError = null;
    }

    public boolean canAttempt(Instant now) {
        return status != NotificationStatus.SENT && attemptCount < 3
                && (lastAttemptAt == null || lastAttemptAt.isBefore(now.minus(Duration.ofHours(12))));
    }

    public void updateMessage(String message) { this.message = message; }

    public void markSent() {
        this.status = NotificationStatus.SENT;
        this.sentAt = Instant.now();
        this.lastError = null;
    }

    public void markFailed(String error) {
        this.status = NotificationStatus.FAILED;
        this.lastError = error == null ? "발송에 실패했어요." : error.substring(0, Math.min(300, error.length()));
    }
}
