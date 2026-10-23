package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.service.AdminFacadeService;
import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminNotificationTemplateController {

    private final CurrentAdminService currentAdminService;
    private final AdminFacadeService adminFacadeService;

    public AdminNotificationTemplateController(CurrentAdminService currentAdminService,
                                               AdminFacadeService adminFacadeService) {
        this.currentAdminService = currentAdminService;
        this.adminFacadeService = adminFacadeService;
    }

    @GetMapping("/notification-templates")
    public Result<List<TemplateResponse>> templates(@RequestHeader("Authorization") String authorization,
                                                    @RequestParam(required = false) String keyword) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.notificationTemplates(keyword).stream()
                .map(TemplateResponse::from)
                .toList());
    }

    @GetMapping("/notification-templates/{id}")
    public Result<TemplateResponse> template(@RequestHeader("Authorization") String authorization,
                                             @PathVariable Long id) {
        requireAdmin(authorization);
        return Result.success(TemplateResponse.from(adminFacadeService.notificationTemplate(id)));
    }

    @PostMapping("/notification-templates/save")
    public Result<TemplateResponse> save(@RequestHeader("Authorization") String authorization,
                                         @RequestBody TemplateSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(TemplateResponse.from(adminFacadeService.saveNotificationTemplate(request.toInternal())));
    }

    @PostMapping("/notification-templates/status")
    public Result<TemplateResponse> status(@RequestHeader("Authorization") String authorization,
                                           @RequestBody TemplateStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(TemplateResponse.from(
                adminFacadeService.updateNotificationTemplateStatus(request.toInternal())));
    }

    @GetMapping("/notification-audit")
    public Result<List<NotificationAuditResponse>> audit(@RequestHeader("Authorization") String authorization,
                                                         @RequestParam(required = false) String receiverType,
                                                         @RequestParam(required = false) String messageType,
                                                         @RequestParam(required = false) String status,
                                                         @RequestParam(required = false) String deliveryStatus,
                                                         @RequestParam(required = false) String keyword) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.notificationAudit(receiverType, messageType, status, deliveryStatus,
                        keyword).stream()
                .map(NotificationAuditResponse::from)
                .toList());
    }

    private void requireAdmin(String authorization) {
        currentAdminService.requireAdmin(authorization);
    }

    public record TemplateSaveRequest(Long id,
                                      String messageType,
                                      String receiverType,
                                      String sceneName,
                                      String titleTemplate,
                                      String contentTemplate,
                                      Boolean templateEnabled,
                                      Boolean websocketEnabled,
                                      Boolean sseEnabled,
                                      String remark) {
        NotificationInternalClient.NotificationTemplateSaveRequest toInternal() {
            return new NotificationInternalClient.NotificationTemplateSaveRequest(id, messageType, receiverType,
                    sceneName, titleTemplate, contentTemplate, templateEnabled, websocketEnabled, sseEnabled, remark);
        }
    }

    public record TemplateStatusRequest(Long id,
                                        Boolean templateEnabled,
                                        Boolean websocketEnabled,
                                        Boolean sseEnabled) {
        NotificationInternalClient.NotificationTemplateStatusRequest toInternal() {
            return new NotificationInternalClient.NotificationTemplateStatusRequest(id, templateEnabled,
                    websocketEnabled, sseEnabled);
        }
    }

    public record TemplateResponse(Long id,
                                   String messageType,
                                   String receiverType,
                                   String sceneName,
                                   String titleTemplate,
                                   String contentTemplate,
                                   Boolean templateEnabled,
                                   Boolean websocketEnabled,
                                   Boolean sseEnabled,
                                   String remark,
                                   String updatedBy,
                                   LocalDateTime createdAt,
                                   LocalDateTime updatedAt) {
        static TemplateResponse from(NotificationInternalClient.NotificationTemplateSummary summary) {
            return new TemplateResponse(summary.id(), summary.messageType(), summary.receiverType(),
                    summary.sceneName(), summary.titleTemplate(), summary.contentTemplate(),
                    summary.templateEnabled(), summary.websocketEnabled(), summary.sseEnabled(), summary.remark(),
                    summary.updatedBy(), summary.createdAt(), summary.updatedAt());
        }
    }

    public record NotificationAuditResponse(Long id,
                                            String eventId,
                                            String receiverType,
                                            Long receiverId,
                                            String messageType,
                                            String title,
                                            String content,
                                            String status,
                                            String deliveryStatus,
                                            Integer retryCount,
                                            LocalDateTime lastAttemptAt,
                                            LocalDateTime deliveredAt,
                                            LocalDateTime ackedAt,
                                            String lastError,
                                            LocalDateTime createdAt) {
        static NotificationAuditResponse from(NotificationInternalClient.NotificationAuditSummary summary) {
            return new NotificationAuditResponse(summary.id(), summary.eventId(), summary.receiverType(),
                    summary.receiverId(), summary.messageType(), summary.title(), summary.content(),
                    summary.status(), summary.deliveryStatus(), summary.retryCount(), summary.lastAttemptAt(),
                    summary.deliveredAt(), summary.ackedAt(), summary.lastError(), summary.createdAt());
        }
    }
}
