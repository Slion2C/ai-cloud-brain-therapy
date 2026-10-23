package com.cloudbrain.notification.service;

import com.cloudbrain.notification.domain.NotificationMessage;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public class NotificationStreamRegistry {

    private static final long STREAM_TIMEOUT_MILLIS = 30 * 60 * 1000L;

    private final Map<String, CopyOnWriteArrayList<SseEmitter>> emitters = new ConcurrentHashMap<>();

    public SseEmitter subscribe(String receiverType, Long receiverId, long unreadCount) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MILLIS);
        String key = key(receiverType, receiverId);
        emitters.computeIfAbsent(key, ignored -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> remove(key, emitter));
        emitter.onTimeout(() -> remove(key, emitter));
        emitter.onError(ignored -> remove(key, emitter));
        sendOrComplete(emitter, "connected", new StreamEvent("CONNECTED", unreadCount, "通知流已连接", LocalDateTime.now()));
        return emitter;
    }

    public void publish(NotificationMessage message, long unreadCount) {
        String key = key(message.getReceiverType(), message.getReceiverId());
        List<SseEmitter> receiverEmitters = emitters.getOrDefault(key, new CopyOnWriteArrayList<>());
        for (SseEmitter emitter : receiverEmitters) {
            sendOrComplete(emitter, "notification", NotificationEvent.from(message, unreadCount));
        }
    }

    private void sendOrComplete(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (IOException | IllegalStateException exception) {
            emitter.completeWithError(exception);
        }
    }

    private void remove(String key, SseEmitter emitter) {
        List<SseEmitter> receiverEmitters = emitters.get(key);
        if (receiverEmitters == null) {
            return;
        }
        receiverEmitters.remove(emitter);
        if (receiverEmitters.isEmpty()) {
            emitters.remove(key);
        }
    }

    private String key(String receiverType, Long receiverId) {
        return receiverType + ":" + receiverId;
    }

    public record StreamEvent(String type, long unreadCount, String message, LocalDateTime time) {
    }

    public record NotificationEvent(Long id,
                                    String eventId,
                                    String messageType,
                                    String title,
                                    String content,
                                    String deliveryStatus,
                                    int retryCount,
                                    long unreadCount,
                                    LocalDateTime createdAt) {
        static NotificationEvent from(NotificationMessage message, long unreadCount) {
            return new NotificationEvent(message.getId(), message.getEventId(), message.getMessageType(),
                    message.getTitle(), message.getContent(), message.getDeliveryStatus(), message.getRetryCount(),
                    unreadCount, message.getCreatedAt());
        }
    }
}
