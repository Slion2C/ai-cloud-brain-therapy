package com.cloudbrain.notification.dto;

import java.time.LocalDateTime;

public record NotificationBroadcastEvent(
        String eventType,
        Long notificationId,
        String eventId,
        String receiverType,
        Long receiverId,
        LocalDateTime publishedAt
) {
    public static NotificationBroadcastEvent notification(Long notificationId,
                                                          String eventId,
                                                          String receiverType,
                                                          Long receiverId) {
        return new NotificationBroadcastEvent("NOTIFICATION", notificationId, eventId, receiverType, receiverId,
                LocalDateTime.now());
    }

    public static NotificationBroadcastEvent read(Long notificationId,
                                                  String eventId,
                                                  String receiverType,
                                                  Long receiverId) {
        return new NotificationBroadcastEvent("READ", notificationId, eventId, receiverType, receiverId,
                LocalDateTime.now());
    }
}
