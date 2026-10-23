package com.cloudbrain.notification.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.notification.config.NotificationProperties;
import com.cloudbrain.notification.domain.NotificationMessage;
import com.cloudbrain.notification.dto.NotificationBroadcastEvent;
import com.cloudbrain.notification.repository.NotificationMessageRepository;
import com.cloudbrain.notification.template.service.NotificationTemplateService;
import com.cloudbrain.notification.websocket.NotificationWebSocketPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotificationDeliveryService {

    private static final List<String> OFFLINE_REPLAY_STATUSES = List.of("PENDING", "DELIVERED", "FAILED");

    private final NotificationMessageRepository notificationMessageRepository;
    private final NotificationStreamRegistry notificationStreamRegistry;
    private final NotificationWebSocketPublisher notificationWebSocketPublisher;
    private final NotificationRedisPublisher notificationRedisPublisher;
    private final NotificationProperties notificationProperties;
    private final NotificationTemplateService notificationTemplateService;

    public NotificationDeliveryService(NotificationMessageRepository notificationMessageRepository,
                                       NotificationStreamRegistry notificationStreamRegistry,
                                       NotificationWebSocketPublisher notificationWebSocketPublisher,
                                       NotificationRedisPublisher notificationRedisPublisher,
                                       NotificationProperties notificationProperties,
                                       NotificationTemplateService notificationTemplateService) {
        this.notificationMessageRepository = notificationMessageRepository;
        this.notificationStreamRegistry = notificationStreamRegistry;
        this.notificationWebSocketPublisher = notificationWebSocketPublisher;
        this.notificationRedisPublisher = notificationRedisPublisher;
        this.notificationProperties = notificationProperties;
        this.notificationTemplateService = notificationTemplateService;
    }

    public void publishCreated(NotificationMessage message) {
        runAfterCommit(() -> {
            NotificationBroadcastEvent event = NotificationBroadcastEvent.notification(
                    message.getId(), message.getEventId(), message.getReceiverType(), message.getReceiverId());
            notificationRedisPublisher.publish(event);
            // Redis publish only confirms broker acceptance. Deliver on this instance as a
            // fallback when its subscriber is down; the event timestamp makes this idempotent.
            deliverLocalNotification(message.getId(), event.publishedAt());
        });
    }

    public void publishRead(NotificationMessage message) {
        runAfterCommit(() -> {
            NotificationBroadcastEvent event = NotificationBroadcastEvent.read(
                    message.getId(), message.getEventId(), message.getReceiverType(), message.getReceiverId());
            boolean published = notificationRedisPublisher.publish(event);
            if (!published) {
                deliverLocalRead(message.getId());
            }
        });
    }

    @Transactional
    public void deliverBroadcast(NotificationBroadcastEvent event) {
        if (event == null || event.notificationId() == null) {
            return;
        }
        if ("READ".equals(event.eventType())) {
            deliverLocalRead(event.notificationId());
            return;
        }
        deliverLocalNotification(event.notificationId(), event.publishedAt());
    }

    @Transactional
    public void deliverLocalNotification(Long notificationId) {
        deliverLocalNotification(notificationId, null);
    }

    @Transactional
    public void deliverLocalNotification(Long notificationId, LocalDateTime eventPublishedAt) {
        NotificationMessage message = notificationMessageRepository.findById(notificationId).orElse(null);
        if (message == null || "ACKED".equals(message.getDeliveryStatus())) {
            return;
        }
        if (eventPublishedAt != null && message.getLastAttemptAt() != null
                && !message.getLastAttemptAt().isBefore(eventPublishedAt)) {
            return;
        }
        try {
            long unreadCount = unreadCount(message);
            if (notificationTemplateService.sseEnabled(message.getReceiverType(), message.getMessageType())) {
                notificationStreamRegistry.publish(message, unreadCount);
            }
            if (notificationTemplateService.websocketEnabled(message.getReceiverType(), message.getMessageType())) {
                notificationWebSocketPublisher.publish(message, unreadCount);
            }
            message.recordDeliveryAttempt(notificationProperties.getRetry().getMaxAttempts());
        } catch (RuntimeException exception) {
            message.recordDeliveryFailure(exception.getMessage(), notificationProperties.getRetry().getMaxAttempts());
        }
        notificationMessageRepository.save(message);
    }

    @Transactional
    public void deliverLocalRead(Long notificationId) {
        NotificationMessage message = notificationMessageRepository.findById(notificationId).orElse(null);
        if (message == null) {
            return;
        }
        if (!notificationTemplateService.websocketEnabled(message.getReceiverType(), message.getMessageType())) {
            return;
        }
        notificationWebSocketPublisher.publishRead(message, unreadCount(message));
    }

    @Transactional
    public NotificationMessage ack(String receiverType, Long receiverId, Long notificationId) {
        NotificationMessage message = notificationMessageRepository.findById(notificationId)
                .orElseThrow(() -> new BusinessException(404, "通知不存在"));
        if (!message.belongsTo(receiverType, receiverId)) {
            throw new BusinessException(403, "无权确认该通知");
        }
        message.markAcked();
        return notificationMessageRepository.save(message);
    }

    @Transactional
    public void replayUndelivered(String receiverType, Long receiverId) {
        List<NotificationMessage> messages = notificationMessageRepository
                .findTop50ByReceiverTypeAndReceiverIdAndDeliveryStatusInAndAckedAtIsNullOrderByCreatedAtDesc(
                        receiverType, receiverId, OFFLINE_REPLAY_STATUSES);
        for (int index = messages.size() - 1; index >= 0; index--) {
            deliverLocalNotification(messages.get(index).getId());
        }
    }

    @Transactional
    public void retryDueNotifications() {
        List<NotificationMessage> dueMessages = notificationMessageRepository.findDueForRetry(
                LocalDateTime.now(), notificationProperties.getRetry().getMaxAttempts());
        for (NotificationMessage message : dueMessages) {
            NotificationBroadcastEvent event = NotificationBroadcastEvent.notification(
                    message.getId(), message.getEventId(), message.getReceiverType(), message.getReceiverId());
            notificationRedisPublisher.publish(event);
            // A successful Redis publish is not proof that a subscriber consumed it.
            // Local delivery either completes the notification or records its own retry state.
            deliverLocalNotification(message.getId(), event.publishedAt());
        }
    }

    private long unreadCount(NotificationMessage message) {
        return notificationMessageRepository.countByReceiverTypeAndReceiverIdAndStatus(
                message.getReceiverType(), message.getReceiverId(), "UNREAD");
    }

    private void runAfterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
