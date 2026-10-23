package com.cloudbrain.notification.template.dto;

import com.cloudbrain.notification.domain.NotificationMessage;
import com.cloudbrain.notification.template.domain.NotificationTemplate;

import java.time.LocalDateTime;

public final class NotificationTemplateDtos {

    private NotificationTemplateDtos() {
    }

    public record TemplateSaveRequest(
            Long id,
            String messageType,
            String receiverType,
            String sceneName,
            String titleTemplate,
            String contentTemplate,
            Boolean templateEnabled,
            Boolean websocketEnabled,
            Boolean sseEnabled,
            String remark
    ) {
    }

    public record TemplateStatusRequest(
            Long id,
            Boolean templateEnabled,
            Boolean websocketEnabled,
            Boolean sseEnabled
    ) {
    }

    public record TemplateResponse(
            Long id,
            String messageType,
            String receiverType,
            String sceneName,
            String titleTemplate,
            String contentTemplate,
            Boolean templateEnabled,
            Boolean websocketEnabled,
            Boolean sseEnabled,
            String remark,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            String updatedBy
    ) {
        public static TemplateResponse from(NotificationTemplate template) {
            return new TemplateResponse(
                    template.getId(),
                    template.getMessageType(),
                    template.getReceiverType(),
                    template.getSceneName(),
                    template.getTitleTemplate(),
                    template.getContentTemplate(),
                    template.getTemplateEnabled(),
                    template.getWebsocketEnabled(),
                    template.getSseEnabled(),
                    template.getRemark(),
                    template.getCreatedAt(),
                    template.getUpdatedAt(),
                    template.getUpdatedBy()
            );
        }
    }

    public record NotificationAuditResponse(
            Long id,
            String eventId,
            String receiverType,
            Long receiverId,
            String messageType,
            String title,
            String content,
            String status,
            String deliveryStatus,
            int retryCount,
            LocalDateTime createdAt,
            LocalDateTime readAt,
            LocalDateTime deliveredAt,
            LocalDateTime ackedAt,
            String lastError
    ) {
        public static NotificationAuditResponse from(NotificationMessage message) {
            return new NotificationAuditResponse(
                    message.getId(),
                    message.getEventId(),
                    message.getReceiverType(),
                    message.getReceiverId(),
                    message.getMessageType(),
                    message.getTitle(),
                    message.getContent(),
                    message.getStatus(),
                    message.getDeliveryStatus(),
                    message.getRetryCount(),
                    message.getCreatedAt(),
                    message.getReadAt(),
                    message.getDeliveredAt(),
                    message.getAckedAt(),
                    message.getLastError()
            );
        }
    }

    public record RenderedNotification(String title, String content) {
    }
}
