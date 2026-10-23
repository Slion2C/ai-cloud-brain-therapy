package com.cloudbrain.notification.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.notification.dto.InternalNotificationCreateRequest;
import com.cloudbrain.notification.dto.InternalNotificationResponse;
import com.cloudbrain.notification.service.NotificationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/notifications")
public class InternalNotificationController {

    private final NotificationService notificationService;

    public InternalNotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostMapping
    public Result<InternalNotificationResponse> create(@RequestBody InternalNotificationCreateRequest request) {
        return Result.success(InternalNotificationResponse.from(notificationService.create(
                request.receiverType(),
                request.receiverId(),
                request.messageType(),
                request.title(),
                request.content()
        )));
    }

    @GetMapping("/unread-count")
    public Result<Long> unreadCount(@RequestParam String receiverType, @RequestParam Long receiverId) {
        return Result.success(notificationService.unreadCount(receiverType, receiverId));
    }
}
