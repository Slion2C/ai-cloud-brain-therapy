package com.cloudbrain.notification.websocket;

import java.time.LocalDateTime;

public record NotificationWebSocketEvent(
        String type,
        Long id,
        String eventId,
        String messageType,
        String title,
        String content,
        String status,
        String deliveryStatus,
        int retryCount,
        long unreadCount,
        LocalDateTime createdAt,
        LocalDateTime readAt,
        LocalDateTime ackedAt,
        LocalDateTime eventTime
) {
}
