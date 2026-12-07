package com.whtngml.subscription_cancel_guide.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "user_alert_preference", uniqueConstraints = @UniqueConstraint(
        name = "uk_alert_preference_user", columnNames = "user_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserAlertPreference {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser owner;
    @Column(length = 320)
    private String emailAddress;
    @Column(nullable = false)
    private boolean emailEnabled;
    @Column(nullable = false)
    private int reminderDays = 3;
    private Instant emailConsentAt;

    @Column(nullable = false)
    private boolean aiPlanAdviceEnabled;

    private Instant aiConsentAt;

    public UserAlertPreference(AppUser owner) { this.owner = owner; }

    public void updateEmail(String emailAddress, boolean emailEnabled, int reminderDays) {
        this.emailAddress = emailAddress;
        this.emailEnabled = emailEnabled;
        this.reminderDays = reminderDays;
        this.emailConsentAt = emailEnabled ? Instant.now() : null;
    }

    public void updateAiConsent(boolean enabled) {
        this.aiPlanAdviceEnabled = enabled;
        this.aiConsentAt = enabled ? Instant.now() : null;
    }
}
