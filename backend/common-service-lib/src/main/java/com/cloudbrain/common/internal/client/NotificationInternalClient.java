package com.cloudbrain.common.internal.client;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.InternalRestClientFactory;
import com.cloudbrain.common.internal.InternalServiceEndpointsProperties;
import org.springframework.core.ParameterizedTypeReference;

import java.time.LocalDateTime;
import java.util.List;

public class NotificationInternalClient extends AbstractInternalClient {

    public NotificationInternalClient(InternalRestClientFactory restClientFactory,
                                      InternalServiceEndpointsProperties endpoints) {
        super(restClientFactory, endpoints.baseUrl("notification-service"));
    }

    public NotificationResponse create(CreateNotificationRequest request) {
        return post("/internal/notifications", request,
                new ParameterizedTypeReference<Result<NotificationResponse>>() {});
    }

    public Long unreadCount(String receiverType, Long receiverId) {
        return get("/internal/notifications/unread-count?receiverType=" + receiverType + "&receiverId=" + receiverId,
                new ParameterizedTypeReference<Result<Long>>() {});
    }

    public List<NotificationTemplateSummary> adminNotificationTemplates(String keyword) {
        return get("/internal/admin/notification-templates?keyword=" + encode(keyword),
                new ParameterizedTypeReference<Result<List<NotificationTemplateSummary>>>() {});
    }

    public NotificationTemplateSummary adminNotificationTemplate(Long id) {
        return get("/internal/admin/notification-templates/" + id,
                new ParameterizedTypeReference<Result<NotificationTemplateSummary>>() {});
    }

    public NotificationTemplateSummary adminSaveNotificationTemplate(NotificationTemplateSaveRequest request) {
        return post("/internal/admin/notification-templates/save", request,
                new ParameterizedTypeReference<Result<NotificationTemplateSummary>>() {});
    }

    public NotificationTemplateSummary adminUpdateNotificationTemplateStatus(NotificationTemplateStatusRequest request) {
        return post("/internal/admin/notification-templates/status", request,
                new ParameterizedTypeReference<Result<NotificationTemplateSummary>>() {});
    }

    public List<NotificationAuditSummary> adminNotificationAudit(String receiverType, String messageType,
                                                                 String status, String deliveryStatus,
                                                                 String keyword) {
        return get("/internal/admin/notification-audit?receiverType=" + encode(receiverType)
                        + "&messageType=" + encode(messageType)
                        + "&status=" + encode(status)
                        + "&deliveryStatus=" + encode(deliveryStatus)
                        + "&keyword=" + encode(keyword),
                new ParameterizedTypeReference<Result<List<NotificationAuditSummary>>>() {});
    }

    public record CreateNotificationRequest(String receiverType, Long receiverId, String messageType,
                                            String title, String content) {
    }

    public record NotificationResponse(Long id, String eventId, String receiverType, Long receiverId,
                                       String messageType, String title, String content, String status,
                                       String deliveryStatus, int retryCount, LocalDateTime createdAt) {
    }

    public record NotificationTemplateSummary(Long id, String messageType, String receiverType, String sceneName,
                                              String titleTemplate, String contentTemplate,
                                              Boolean templateEnabled, Boolean websocketEnabled,
                                              Boolean sseEnabled, String remark, String updatedBy,
                                              LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record NotificationTemplateSaveRequest(Long id, String messageType, String receiverType,
                                                  String sceneName, String titleTemplate, String contentTemplate,
                                                  Boolean templateEnabled, Boolean websocketEnabled,
                                                  Boolean sseEnabled, String remark) {
    }

    public record NotificationTemplateStatusRequest(Long id, Boolean templateEnabled,
                                                    Boolean websocketEnabled, Boolean sseEnabled) {
    }

    public record NotificationAuditSummary(Long id, String eventId, String receiverType, Long receiverId,
                                           String messageType, String title, String content, String status,
                                           String deliveryStatus, Integer retryCount, LocalDateTime lastAttemptAt,
                                           LocalDateTime deliveredAt, LocalDateTime ackedAt,
                                           String lastError, LocalDateTime createdAt) {
    }
}
