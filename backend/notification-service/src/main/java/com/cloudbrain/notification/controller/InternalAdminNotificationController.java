package com.cloudbrain.notification.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.notification.repository.NotificationMessageRepository;
import com.cloudbrain.notification.template.domain.NotificationTemplate;
import com.cloudbrain.notification.template.dto.NotificationTemplateDtos.NotificationAuditResponse;
import com.cloudbrain.notification.template.dto.NotificationTemplateDtos.TemplateResponse;
import com.cloudbrain.notification.template.dto.NotificationTemplateDtos.TemplateSaveRequest;
import com.cloudbrain.notification.template.dto.NotificationTemplateDtos.TemplateStatusRequest;
import com.cloudbrain.notification.template.service.NotificationTemplateService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/internal/admin")
public class InternalAdminNotificationController {

    private final NotificationTemplateService notificationTemplateService;
    private final NotificationMessageRepository notificationMessageRepository;

    public InternalAdminNotificationController(NotificationTemplateService notificationTemplateService,
                                              NotificationMessageRepository notificationMessageRepository) {
        this.notificationTemplateService = notificationTemplateService;
        this.notificationMessageRepository = notificationMessageRepository;
    }

    @GetMapping("/notification-templates")
    public Result<List<TemplateResponse>> templates(@RequestParam(required = false) String keyword) {
        return Result.success(notificationTemplateService.list(keyword).stream()
                .map(TemplateResponse::from)
                .toList());
    }

    @GetMapping("/notification-templates/{id}")
    public Result<TemplateResponse> template(@PathVariable Long id) {
        return Result.success(TemplateResponse.from(notificationTemplateService.get(id)));
    }

    @PostMapping("/notification-templates/save")
    public Result<TemplateResponse> saveTemplate(@RequestBody TemplateSaveRequest request) {
        return Result.success(TemplateResponse.from(notificationTemplateService.save(request, "admin-service")));
    }

    @PostMapping("/notification-templates/status")
    public Result<TemplateResponse> updateStatus(@RequestBody TemplateStatusRequest request) {
        NotificationTemplate template = notificationTemplateService.updateStatus(
                request.id(),
                request.templateEnabled(),
                request.websocketEnabled(),
                request.sseEnabled(),
                "admin-service"
        );
        return Result.success(TemplateResponse.from(template));
    }

    @GetMapping("/notification-audit")
    public Result<List<NotificationAuditResponse>> audit(@RequestParam(required = false) String receiverType,
                                                         @RequestParam(required = false) String messageType,
                                                         @RequestParam(required = false) String status,
                                                         @RequestParam(required = false) String deliveryStatus,
                                                         @RequestParam(required = false) String keyword) {
        return Result.success(notificationMessageRepository.searchForAdmin(
                        normalizeOptional(receiverType),
                        normalizeOptional(messageType),
                        normalizeOptional(status),
                        normalizeOptional(deliveryStatus),
                        normalizeOptional(keyword),
                        PageRequest.of(0, 100, Sort.by(Sort.Direction.DESC, "createdAt"))
                ).stream()
                .map(NotificationAuditResponse::from)
                .toList());
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }
}
