package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.UserAlertPreference;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import com.whtngml.subscription_cancel_guide.repository.UserAlertPreferenceRepository;
import com.whtngml.subscription_cancel_guide.repository.UserSubscriptionRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;

@Component
@ConditionalOnProperty(name = "app.notifications.enabled", havingValue = "true", matchIfMissing = true)
public class SubscriptionReminderScheduler {
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private final UserSubscriptionRepository subscriptions;
    private final UserAlertPreferenceRepository preferences;
    private final NotificationDeliveryService deliveries;
    private final ObjectProvider<EmailNotificationSender> emailSenders;

    public SubscriptionReminderScheduler(UserSubscriptionRepository subscriptions,
                                         UserAlertPreferenceRepository preferences,
                                         NotificationDeliveryService deliveries,
                                         ObjectProvider<EmailNotificationSender> emailSenders) {
        this.subscriptions = subscriptions;
        this.preferences = preferences;
        this.deliveries = deliveries;
        this.emailSenders = emailSenders;
    }

    @Scheduled(cron = "${app.notifications.cron:0 0 9 * * *}", zone = "Asia/Seoul")
    public void sendDueReminders() { process(LocalDate.now(KOREA)); }

    public void process(LocalDate today) {
        EmailNotificationSender emailSender = emailSenders.getIfAvailable();
        for (UserSubscription subscription : subscriptions.findAllForNotifications()) {
            UserAlertPreference preference = preferences.findByOwner_Id(subscription.getOwner().getId()).orElse(null);
            int reminderDays = preference == null ? 3 : preference.getReminderDays();
            LocalDate billingDate = subscription.getNextBillingDate();
            if (!billingDate.minusDays(reminderDays).equals(today)) continue;

            String message = subscription.getServiceName() + " 구독 결제가 " + billingDate + "에 예정되어 있습니다.";
            if (subscription.isInAppAlertEnabled()) {
                deliveries.createInAppIfAbsent(subscription.getId(), billingDate, message);
            }

            if (!subscription.isEmailAlertEnabled() || preference == null || !preference.isEmailEnabled()
                    || preference.getEmailAddress() == null || preference.getEmailAddress().isBlank()
                    || emailSender == null || !emailSender.isReady()) continue;

            if (!deliveries.reserveEmailAttempt(subscription.getId(), billingDate, message)) continue;
            try {
                emailSender.send(preference.getEmailAddress(), subscription.getServiceName(),
                        subscription.getMonthlyCostKrw(), billingDate);
                deliveries.markEmailSent(subscription.getId(), billingDate);
            } catch (RuntimeException exception) {
                deliveries.markEmailFailed(subscription.getId(), billingDate, exception.getClass().getSimpleName());
            }
        }
    }
}
