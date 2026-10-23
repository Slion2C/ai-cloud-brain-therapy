package com.cloudbrain.notification.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.notification.domain.NotificationMessage;
import com.cloudbrain.notification.service.NotificationService;
import com.cloudbrain.notification.service.NotificationStreamRegistry;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationStreamRegistry notificationStreamRegistry;

    public NotificationController(NotificationService notificationService,
                                  NotificationStreamRegistry notificationStreamRegistry) {
        this.notificationService = notificationService;
        this.notificationStreamRegistry = notificationStreamRegistry;
    }

    @GetMapping
    public Result<NotificationListResponse> list(HttpServletRequest request) {
        NotificationReceiver receiver = resolveReceiver(request);
        List<NotificationResponse> messages = notificationService.list(receiver.receiverType(), receiver.receiverId())
                .stream()
                .map(NotificationResponse::from)
                .toList();
        long unreadCount = notificationService.unreadCount(receiver.receiverType(), receiver.receiverId());
        return Result.success(new NotificationListResponse(unreadCount, messages));
    }

    @PostMapping("/{notificationId}/read")
    public Result<NotificationResponse> markRead(@PathVariable Long notificationId, HttpServletRequest request) {
        NotificationReceiver receiver = resolveReceiver(request);
        NotificationMessage message = notificationService.markRead(
                receiver.receiverType(), receiver.receiverId(), notificationId);
        return Result.success(NotificationResponse.from(message));
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(HttpServletRequest request) {
        NotificationReceiver receiver = resolveReceiver(request);
        long unreadCount = notificationService.unreadCount(receiver.receiverType(), receiver.receiverId());
        return notificationStreamRegistry.subscribe(receiver.receiverType(), receiver.receiverId(), unreadCount);
    }

    private NotificationReceiver resolveReceiver(HttpServletRequest request) {
        Object role = request.getAttribute("tokenRole");
        Object subject = request.getAttribute("tokenSubject");
        if (role == null || subject == null) {
            throw new BusinessException(401, "未登录或 Token 缺失");
        }
        Long receiverId = Long.valueOf(String.valueOf(subject));
        String receiverType = switch (String.valueOf(role)) {
            case "PATIENT" -> "PATIENT";
            case "DOCTOR_USER" -> "DOCTOR";
            case "ADMIN_USER" -> "ADMIN";
            default -> throw new BusinessException(403, "暂不支持该角色的通知");
        };
        return new NotificationReceiver(receiverType, receiverId);
    }

    private record NotificationReceiver(String receiverType, Long receiverId) {
    }

    public record NotificationListResponse(long unreadCount, List<NotificationResponse> messages) {
    }

    public record NotificationResponse(Long id,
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
                                       String priority,
                                       String targetType,
                                       Long targetId,
                                       String targetPath,
                                       boolean requiresAck,
                                       LocalDateTime expiresAt) {
        static NotificationResponse from(NotificationMessage message) {
            String priority = criticalMessage(message) ? "CRITICAL" : "NORMAL";
            String targetPath = targetPath(message);
            return new NotificationResponse(message.getId(), message.getEventId(), message.getReceiverType(),
                    message.getReceiverId(), message.getMessageType(), message.getTitle(), message.getContent(),
                    message.getStatus(), message.getDeliveryStatus(), message.getRetryCount(), message.getCreatedAt(),
                    message.getReadAt(), message.getDeliveredAt(), message.getAckedAt(), priority,
                    targetType(message), targetId(message), targetPath, "CRITICAL".equals(priority), null);
        }

        private static boolean criticalMessage(NotificationMessage message) {
            String type = message.getMessageType() == null ? "" : message.getMessageType().toUpperCase();
            String text = ((message.getTitle() == null ? "" : message.getTitle()) + " "
                    + (message.getContent() == null ? "" : message.getContent()));
            return type.contains("CRITICAL") || type.contains("URGENT") || text.contains("危急值") || text.contains("危急");
        }

        private static String targetType(NotificationMessage message) {
            String type = message.getMessageType() == null ? "" : message.getMessageType().toUpperCase();
            if (type.contains("EXAM")) return "EXAM";
            if (type.contains("LAB") || type.contains("CRITICAL")) return "LAB";
            if (type.contains("REGISTRATION")) return "REGISTRATION";
            if (type.contains("PRESCRIPTION")) return "PRESCRIPTION";
            if (type.contains("MEDICAL_RECORD")) return "MEDICAL_RECORD";
            if ("TRAINING_CONSENT_REQUEST".equals(type)) return "TRAINING_CONSENT";
            return null;
        }

        private static Long targetId(NotificationMessage message) {
            return null;
        }

        private static String targetPath(NotificationMessage message) {
            String target = targetType(message);
            return switch (target == null ? "" : target) {
                case "EXAM", "LAB" -> "/records/test-results";
                case "REGISTRATION" -> "/records";
                case "PRESCRIPTION" -> "/records/prescriptions";
                case "MEDICAL_RECORD" -> "/records/medical";
                case "TRAINING_CONSENT" -> "/profile/training-consents";
                default -> null;
            };
        }
    }

    @PostMapping("/{notificationId}/ack")
    public Result<NotificationResponse> acknowledge(@PathVariable Long notificationId, HttpServletRequest request) {
        NotificationReceiver receiver = resolveReceiver(request);
        NotificationMessage message = notificationService.ack(
                receiver.receiverType(), receiver.receiverId(), notificationId);
        return Result.success(NotificationResponse.from(message));
    }
}
