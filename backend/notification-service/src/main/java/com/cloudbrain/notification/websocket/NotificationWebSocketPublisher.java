package com.cloudbrain.notification.websocket;

import com.cloudbrain.notification.domain.NotificationMessage;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class NotificationWebSocketPublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public NotificationWebSocketPublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void publish(NotificationMessage message, long unreadCount) {
        messagingTemplate.convertAndSendToUser(
                message.getReceiverType() + ":" + message.getReceiverId(),
                "/queue/notifications",
                fromMessage("NOTIFICATION", message, unreadCount)
        );
    }

    public void publishRead(NotificationMessage message, long unreadCount) {
        messagingTemplate.convertAndSendToUser(
                message.getReceiverType() + ":" + message.getReceiverId(),
                "/queue/notifications",
                fromMessage("READ", message, unreadCount)
        );
    }

    public NotificationWebSocketEvent fromMessage(String type, NotificationMessage message, long unreadCount) {
        return new NotificationWebSocketEvent(
                type,
                message.getId(),
                message.getEventId(),
                message.getMessageType(),
                message.getTitle(),
                message.getContent(),
                message.getStatus(),
                message.getDeliveryStatus(),
                message.getRetryCount(),
                unreadCount,
                message.getCreatedAt(),
                message.getReadAt(),
                message.getAckedAt(),
                LocalDateTime.now()
        );
    }
}
