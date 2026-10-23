package com.cloudbrain.notification.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.notification.domain.NotificationMessage;
import com.cloudbrain.notification.repository.NotificationMessageRepository;
import com.cloudbrain.notification.template.dto.NotificationTemplateDtos.RenderedNotification;
import com.cloudbrain.notification.template.service.NotificationTemplateService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {

    private static final String STATUS_UNREAD = "UNREAD";

    private final NotificationMessageRepository notificationMessageRepository;
    private final NotificationDeliveryService notificationDeliveryService;
    private final NotificationTemplateService notificationTemplateService;

    public NotificationService(NotificationMessageRepository notificationMessageRepository,
                               NotificationDeliveryService notificationDeliveryService,
                               NotificationTemplateService notificationTemplateService) {
        this.notificationMessageRepository = notificationMessageRepository;
        this.notificationDeliveryService = notificationDeliveryService;
        this.notificationTemplateService = notificationTemplateService;
    }

    @Transactional
    public NotificationMessage create(String receiverType, Long receiverId, String messageType, String title, String content) {
        RenderedNotification rendered = notificationTemplateService.render(receiverType, receiverId, messageType, title, content);
        NotificationMessage saved = notificationMessageRepository.save(
                new NotificationMessage(receiverType, receiverId, messageType, rendered.title(), rendered.content())
        );
        notificationDeliveryService.publishCreated(saved);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<NotificationMessage> list(String receiverType, Long receiverId) {
        return notificationMessageRepository.findTop50ByReceiverTypeAndReceiverIdOrderByCreatedAtDesc(receiverType, receiverId);
    }

    @Transactional(readOnly = true)
    public List<NotificationMessage> list(String receiverType, Long receiverId, boolean unreadOnly) {
        if (!unreadOnly) {
            return list(receiverType, receiverId);
        }
        return list(receiverType, receiverId).stream()
                .filter(message -> STATUS_UNREAD.equals(message.getStatus()))
                .toList();
    }

    @Transactional
    public NotificationMessage markRead(String receiverType, Long receiverId, Long id) {
        NotificationMessage message = notificationMessageRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "通知不存在"));
        if (!message.belongsTo(receiverType, receiverId)) {
            throw new BusinessException(403, "无权操作该通知");
        }
        message.markRead();
        NotificationMessage saved = notificationMessageRepository.save(message);
        notificationDeliveryService.publishRead(saved);
        return saved;
    }

    @Transactional
    public NotificationMessage markRead(Long id, String receiverType, Long receiverId) {
        return markRead(receiverType, receiverId, id);
    }

    @Transactional
    public NotificationMessage ack(String receiverType, Long receiverId, Long id) {
        return notificationDeliveryService.ack(receiverType, receiverId, id);
    }

    @Transactional(readOnly = true)
    public long unreadCount(String receiverType, Long receiverId) {
        return notificationMessageRepository.countByReceiverTypeAndReceiverIdAndStatus(receiverType, receiverId, STATUS_UNREAD);
    }
}
