package com.cloudbrain.notification.dto;

import com.cloudbrain.notification.domain.NotificationMessage;

import java.time.LocalDateTime;

public record InternalNotificationResponse(
        Long id,
        String eventId,
        String receiverType,
        Long receiverId,
        String messageType,
        String title,
        String content,
        String status,
        String deliveryStatus,
        LocalDateTime createdAt
) {
    public static InternalNotificationResponse from(NotificationMessage message) {
        return new InternalNotificationResponse(
                message.getId(),
                message.getEventId(),
                message.getReceiverType(),
                message.getReceiverId(),
                message.getMessageType(),
                message.getTitle(),
                message.getContent(),
                message.getStatus(),
                message.getDeliveryStatus(),
                message.getCreatedAt()
        );
    }
}
