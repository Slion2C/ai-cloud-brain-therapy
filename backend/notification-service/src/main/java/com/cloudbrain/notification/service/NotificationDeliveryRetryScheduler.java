package com.cloudbrain.notification.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class NotificationDeliveryRetryScheduler {

    private final NotificationDeliveryService notificationDeliveryService;

    public NotificationDeliveryRetryScheduler(NotificationDeliveryService notificationDeliveryService) {
        this.notificationDeliveryService = notificationDeliveryService;
    }

    @Scheduled(fixedDelayString = "${cloudbrain.notification.retry.scan-interval-seconds:30}000")
    public void retryDueNotifications() {
        notificationDeliveryService.retryDueNotifications();
    }
}
