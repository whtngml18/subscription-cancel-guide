package com.whtngml.subscription_cancel_guide.service;

import com.whtngml.subscription_cancel_guide.domain.NotificationChannel;
import com.whtngml.subscription_cancel_guide.domain.NotificationDelivery;
import com.whtngml.subscription_cancel_guide.domain.UserSubscription;
import com.whtngml.subscription_cancel_guide.repository.NotificationDeliveryRepository;
import com.whtngml.subscription_cancel_guide.repository.UserSubscriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;

@Service
public class NotificationDeliveryService {
    private final NotificationDeliveryRepository deliveries;
    private final UserSubscriptionRepository subscriptions;

    public NotificationDeliveryService(NotificationDeliveryRepository deliveries, UserSubscriptionRepository subscriptions) {
        this.deliveries = deliveries;
        this.subscriptions = subscriptions;
    }

    @Transactional
    public void createInAppIfAbsent(Long subscriptionId, LocalDate billingDate, String message) {
        UserSubscription subscription = lock(subscriptionId);
        NotificationDelivery delivery = deliveries.findByUserSubscription_IdAndBillingDateAndChannel(
                subscriptionId, billingDate, NotificationChannel.IN_APP).orElse(null);
        if (delivery == null) {
            delivery = new NotificationDelivery(subscription, billingDate, NotificationChannel.IN_APP, message);
            delivery.beginAttempt();
            delivery.markSent();
            deliveries.save(delivery);
        }
    }

    @Transactional
    public boolean reserveEmailAttempt(Long subscriptionId, LocalDate billingDate, String message) {
        UserSubscription subscription = lock(subscriptionId);
        NotificationDelivery delivery = deliveries.findByUserSubscription_IdAndBillingDateAndChannel(
                subscriptionId, billingDate, NotificationChannel.EMAIL).orElse(null);
        if (delivery == null) delivery = new NotificationDelivery(subscription, billingDate, NotificationChannel.EMAIL, message);
        else if (!delivery.canAttempt(Instant.now())) return false;
        delivery.updateMessage(message);
        delivery.beginAttempt();
        deliveries.saveAndFlush(delivery);
        return true;
    }

    @Transactional
    public void markEmailSent(Long subscriptionId, LocalDate billingDate) {
        deliveries.findByUserSubscription_IdAndBillingDateAndChannel(subscriptionId, billingDate, NotificationChannel.EMAIL)
                .ifPresent(NotificationDelivery::markSent);
    }

    @Transactional
    public void markEmailFailed(Long subscriptionId, LocalDate billingDate, String reason) {
        deliveries.findByUserSubscription_IdAndBillingDateAndChannel(subscriptionId, billingDate, NotificationChannel.EMAIL)
                .ifPresent(delivery -> delivery.markFailed(reason));
    }

    private UserSubscription lock(Long id) {
        return subscriptions.findForNotificationLock(id)
                .orElseThrow(() -> new IllegalArgumentException("구독 정보를 찾을 수 없습니다."));
    }
}
