package com.cloudbrain.notification.dto;

public record InternalNotificationCreateRequest(
        String receiverType,
        Long receiverId,
        String messageType,
        String title,
        String content
) {
}
