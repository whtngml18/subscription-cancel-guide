package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.*;
import com.whtngml.subscription_cancel_guide.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class SubscriptionReminderSchedulerTest {
    @Autowired SubscriptionReminderScheduler scheduler;
    @Autowired AppUserRepository users;
    @Autowired CategoryRepository categories;
    @Autowired SubscriptionRepository services;
    @Autowired UserSubscriptionRepository subscriptions;
    @Autowired UserAlertPreferenceRepository preferences;
    @Autowired NotificationDeliveryRepository deliveries;
    @MockitoBean EmailNotificationSender emailSender;

    private UserSubscription subscription;
    private LocalDate billingDate;

    @BeforeEach
    void setUp() {
        AppUser user = users.save(new AppUser("test", "reminder-test", "reminder@example.invalid", "알림 테스트"));
        Category category = categories.save(new Category("알림 검증", "reminder-test"));
        Subscription service = services.save(new Subscription(category, "알림 서비스", "reminder-test", null, null, null));
        billingDate = LocalDate.of(2026, 12, 20);
        subscription = subscriptions.save(new UserSubscription(user, service, null,
                "알림 서비스", "기본", new BigDecimal("9900"), new BigDecimal("9900"),
                BillingPeriod.MONTHLY, billingDate, PaymentRoute.WEBSITE, null, true, false));
        preferences.save(new UserAlertPreference(user));
    }

    @Test
    void createsInAppReminderOnlyOnConfiguredReminderDayAndNeverDuplicatesIt() {
        LocalDate reminderDay = billingDate.minusDays(3);

        scheduler.process(reminderDay.minusDays(1));
        assertFalse(deliveries.existsByUserSubscription_IdAndBillingDateAndChannel(
                subscription.getId(), billingDate, NotificationChannel.IN_APP));

        scheduler.process(reminderDay);
        assertTrue(deliveries.existsByUserSubscription_IdAndBillingDateAndChannel(
                subscription.getId(), billingDate, NotificationChannel.IN_APP));
        assertEquals(1, deliveries.findTop20ByUserSubscription_Owner_IdOrderByCreatedAtDesc(
                subscription.getOwner().getId()).size());

        scheduler.process(reminderDay);
        assertEquals(1, deliveries.findTop20ByUserSubscription_Owner_IdOrderByCreatedAtDesc(
                subscription.getOwner().getId()).size());
    }

    @Test
    void sendsEmailOnlyWithUserConsentAndDoesNotRepeatAlreadySentReminder() {
        UserAlertPreference preference = preferences.findByOwner_Id(subscription.getOwner().getId()).orElseThrow();
        preference.updateEmail("recipient@example.invalid", true, 3);
        subscription.updateAlertChannels(true, true);
        when(emailSender.isReady()).thenReturn(true);
        doNothing().when(emailSender).send("recipient@example.invalid", "알림 서비스",
                new BigDecimal("9900"), billingDate);

        LocalDate reminderDay = billingDate.minusDays(3);
        scheduler.process(reminderDay);
        scheduler.process(reminderDay);

        verify(emailSender, times(1)).send("recipient@example.invalid", "알림 서비스",
                new BigDecimal("9900"), billingDate);
        NotificationDelivery emailDelivery = deliveries.findByUserSubscription_IdAndBillingDateAndChannel(
                subscription.getId(), billingDate, NotificationChannel.EMAIL).orElseThrow();
        assertEquals(NotificationStatus.SENT, emailDelivery.getStatus());
        assertEquals(1, emailDelivery.getAttemptCount());
    }

    @Test
    void doesNotSendEmailWhenSubscriptionEmailAlertsAreDisabled() {
        UserAlertPreference preference = preferences.findByOwner_Id(subscription.getOwner().getId()).orElseThrow();
        preference.updateEmail("recipient@example.invalid", true, 3);
        when(emailSender.isReady()).thenReturn(true);

        scheduler.process(billingDate.minusDays(3));

        verify(emailSender, never()).send(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }
}
