package com.cloudbrain.notification.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.notification.domain.NotificationMessage;
import com.cloudbrain.notification.service.NotificationService;
import com.cloudbrain.notification.websocket.NotificationAckCommand;
import com.cloudbrain.notification.websocket.NotificationPrincipal;
import com.cloudbrain.notification.websocket.NotificationReadCommand;
import com.cloudbrain.notification.websocket.NotificationWebSocketEvent;
import com.cloudbrain.notification.websocket.NotificationWebSocketPublisher;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.time.LocalDateTime;

@Controller
public class NotificationWebSocketController {

    private final NotificationService notificationService;
    private final NotificationWebSocketPublisher notificationWebSocketPublisher;

    public NotificationWebSocketController(NotificationService notificationService,
                                           NotificationWebSocketPublisher notificationWebSocketPublisher) {
        this.notificationService = notificationService;
        this.notificationWebSocketPublisher = notificationWebSocketPublisher;
    }

    @MessageMapping("/notifications/read")
    @SendToUser("/queue/notifications")
    public NotificationWebSocketEvent markRead(NotificationReadCommand command, Principal principal) {
        NotificationPrincipal receiver = requireNotificationPrincipal(principal);
        if (command == null || command.notificationId() == null) {
            throw new BusinessException(400, "通知 ID 不能为空");
        }
        NotificationMessage message = notificationService.markRead(
                receiver.receiverType(), receiver.receiverId(), command.notificationId());
        long unreadCount = notificationService.unreadCount(receiver.receiverType(), receiver.receiverId());
        return notificationWebSocketPublisher.fromMessage("READ", message, unreadCount);
    }

    @MessageMapping("/notifications/ack")
    @SendToUser("/queue/notifications")
    public NotificationWebSocketEvent ack(NotificationAckCommand command, Principal principal) {
        NotificationPrincipal receiver = requireNotificationPrincipal(principal);
        if (command == null || command.notificationId() == null) {
            throw new BusinessException(400, "通知 ID 不能为空");
        }
        NotificationMessage message = notificationService.ack(
                receiver.receiverType(), receiver.receiverId(), command.notificationId());
        long unreadCount = notificationService.unreadCount(receiver.receiverType(), receiver.receiverId());
        return notificationWebSocketPublisher.fromMessage("ACK", message, unreadCount);
    }

    @MessageMapping("/notifications/ping")
    @SendToUser("/queue/notifications")
    public NotificationWebSocketEvent ping(Principal principal) {
        NotificationPrincipal receiver = requireNotificationPrincipal(principal);
        long unreadCount = notificationService.unreadCount(receiver.receiverType(), receiver.receiverId());
        return new NotificationWebSocketEvent(
                "PONG",
                null,
                null,
                "PONG",
                "心跳正常",
                "WebSocket 连接正常",
                null,
                null,
                0,
                unreadCount,
                null,
                null,
                null,
                LocalDateTime.now()
        );
    }

    private NotificationPrincipal requireNotificationPrincipal(Principal principal) {
        if (principal instanceof NotificationPrincipal notificationPrincipal) {
            return notificationPrincipal;
        }
        throw new BusinessException(401, "WebSocket 未认证");
    }
}
