package com.cloudbrain.notification.template.controller;

import com.cloudbrain.admin.domain.AdminAccount;
import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.Result;
import com.cloudbrain.notification.repository.NotificationMessageRepository;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminNotificationTemplateController {

    private final CurrentAdminService currentAdminService;
    private final NotificationTemplateService notificationTemplateService;
    private final NotificationMessageRepository notificationMessageRepository;

    public AdminNotificationTemplateController(CurrentAdminService currentAdminService,
                                               NotificationTemplateService notificationTemplateService,
                                               NotificationMessageRepository notificationMessageRepository) {
        this.currentAdminService = currentAdminService;
        this.notificationTemplateService = notificationTemplateService;
        this.notificationMessageRepository = notificationMessageRepository;
    }

    @GetMapping("/notification-templates")
    public Result<List<TemplateResponse>> templates(@RequestHeader("Authorization") String authorization,
                                                    @RequestParam(required = false) String keyword) {
        requireAdmin(authorization);
        return Result.success(notificationTemplateService.list(keyword).stream()
                .map(TemplateResponse::from)
                .toList());
    }

    @GetMapping("/notification-templates/{id}")
    public Result<TemplateResponse> template(@RequestHeader("Authorization") String authorization,
                                             @PathVariable Long id) {
        requireAdmin(authorization);
        return Result.success(TemplateResponse.from(notificationTemplateService.get(id)));
    }

    @PostMapping("/notification-templates/save")
    public Result<TemplateResponse> save(@RequestHeader("Authorization") String authorization,
                                         @RequestBody TemplateSaveRequest request) {
        AdminAccount admin = requireAdmin(authorization);
        return Result.success(TemplateResponse.from(
                notificationTemplateService.save(request, admin.getUsername())
        ));
    }

    @PostMapping("/notification-templates/status")
    public Result<TemplateResponse> status(@RequestHeader("Authorization") String authorization,
                                           @RequestBody TemplateStatusRequest request) {
        AdminAccount admin = requireAdmin(authorization);
        return Result.success(TemplateResponse.from(notificationTemplateService.updateStatus(
                request.id(),
                request.templateEnabled(),
                request.websocketEnabled(),
                request.sseEnabled(),
                admin.getUsername()
        )));
    }

    @GetMapping("/notification-audit")
    public Result<List<NotificationAuditResponse>> audit(@RequestHeader("Authorization") String authorization,
                                                         @RequestParam(required = false) String receiverType,
                                                         @RequestParam(required = false) String messageType,
                                                         @RequestParam(required = false) String status,
                                                         @RequestParam(required = false) String deliveryStatus,
                                                         @RequestParam(required = false) String keyword) {
        requireAdmin(authorization);
        return Result.success(notificationMessageRepository.searchForAdmin(
                        normalize(receiverType),
                        normalize(messageType),
                        normalize(status),
                        normalize(deliveryStatus),
                        normalize(keyword),
                        PageRequest.of(0, 100, Sort.by(Sort.Direction.DESC, "createdAt"))
                ).stream()
                .map(NotificationAuditResponse::from)
                .toList());
    }

    private AdminAccount requireAdmin(String authorization) {
        return currentAdminService.requireAdmin(authorization);
    }

    private String normalize(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }
}
