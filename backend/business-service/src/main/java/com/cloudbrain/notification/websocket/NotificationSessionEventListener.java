package com.cloudbrain.notification.websocket;

import com.cloudbrain.notification.service.NotificationDeliveryService;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;

import java.security.Principal;

@Component
public class NotificationSessionEventListener {

    private final NotificationDeliveryService notificationDeliveryService;

    public NotificationSessionEventListener(NotificationDeliveryService notificationDeliveryService) {
        this.notificationDeliveryService = notificationDeliveryService;
    }

    @EventListener
    public void replayUndeliveredOnSubscribe(SessionSubscribeEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        if (!"/user/queue/notifications".equals(accessor.getDestination())) {
            return;
        }
        Principal principal = accessor.getUser();
        if (principal instanceof NotificationPrincipal notificationPrincipal) {
            notificationDeliveryService.replayUndelivered(
                    notificationPrincipal.receiverType(), notificationPrincipal.receiverId());
        }
    }
}
