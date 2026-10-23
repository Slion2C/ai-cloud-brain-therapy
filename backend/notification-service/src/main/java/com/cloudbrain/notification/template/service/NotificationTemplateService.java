package com.cloudbrain.notification.template.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.notification.template.domain.NotificationTemplate;
import com.cloudbrain.notification.template.dto.NotificationTemplateDtos.RenderedNotification;
import com.cloudbrain.notification.template.dto.NotificationTemplateDtos.TemplateSaveRequest;
import com.cloudbrain.notification.template.repository.NotificationTemplateRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class NotificationTemplateService {

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\$\\{([A-Za-z0-9_]+)}");

    private final NotificationTemplateRepository notificationTemplateRepository;

    public NotificationTemplateService(NotificationTemplateRepository notificationTemplateRepository) {
        this.notificationTemplateRepository = notificationTemplateRepository;
    }

    @Transactional(readOnly = true)
    public List<NotificationTemplate> list(String keyword) {
        String normalized = normalizeOptional(keyword);
        if (normalized == null) {
            return notificationTemplateRepository.findAll(Sort.by(Sort.Direction.ASC, "id"));
        }
        return notificationTemplateRepository
                .findByMessageTypeContainingIgnoreCaseOrSceneNameContainingIgnoreCaseOrderByIdAsc(
                        normalized, normalized);
    }

    @Transactional(readOnly = true)
    public NotificationTemplate get(Long id) {
        if (id == null) {
            throw new BusinessException(400, "notification template id is required");
        }
        return notificationTemplateRepository.findById(id)
                .orElseThrow(() -> new BusinessException(404, "notification template not found"));
    }

    @Transactional
    public NotificationTemplate save(TemplateSaveRequest request, String updatedBy) {
        if (request == null) {
            throw new BusinessException(400, "notification template request is required");
        }
        String messageType = normalizeRequired(request.messageType(), "messageType is required");
        String receiverType = normalizeRequired(request.receiverType(), "receiverType is required");
        String sceneName = normalizeRequired(request.sceneName(), "sceneName is required");
        String titleTemplate = normalizeRequired(request.titleTemplate(), "titleTemplate is required");
        String contentTemplate = normalizeRequired(request.contentTemplate(), "contentTemplate is required");
        String remark = normalizeOptional(request.remark());

        NotificationTemplate template;
        if (request.id() == null) {
            notificationTemplateRepository.findByMessageTypeAndReceiverType(messageType, receiverType)
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "template already exists for messageType and receiverType");
                    });
            template = new NotificationTemplate(messageType, receiverType, sceneName, titleTemplate, contentTemplate, remark);
        } else {
            template = get(request.id());
            if (!template.getMessageType().equals(messageType) || !template.getReceiverType().equals(receiverType)) {
                throw new BusinessException(400, "messageType and receiverType cannot be changed");
            }
        }

        template.update(
                sceneName,
                titleTemplate,
                contentTemplate,
                defaultTrue(request.templateEnabled()),
                defaultTrue(request.websocketEnabled()),
                defaultTrue(request.sseEnabled()),
                remark,
                updatedBy
        );
        return notificationTemplateRepository.save(template);
    }

    @Transactional
    public NotificationTemplate updateStatus(Long id,
                                             Boolean templateEnabled,
                                             Boolean websocketEnabled,
                                             Boolean sseEnabled,
                                             String updatedBy) {
        NotificationTemplate template = get(id);
        template.updateStatus(templateEnabled, websocketEnabled, sseEnabled, updatedBy);
        return notificationTemplateRepository.save(template);
    }

    @Transactional(readOnly = true)
    public RenderedNotification render(String receiverType,
                                       Long receiverId,
                                       String messageType,
                                       String fallbackTitle,
                                       String fallbackContent) {
        return notificationTemplateRepository.findByMessageTypeAndReceiverType(messageType, receiverType)
                .filter(template -> Boolean.TRUE.equals(template.getTemplateEnabled()))
                .map(template -> {
                    Map<String, String> variables = new HashMap<>();
                    variables.put("title", safe(fallbackTitle));
                    variables.put("content", safe(fallbackContent));
                    variables.put("receiverType", safe(receiverType));
                    variables.put("receiverId", receiverId == null ? "" : String.valueOf(receiverId));
                    variables.put("messageType", safe(messageType));
                    return new RenderedNotification(
                            renderTemplate(template.getTitleTemplate(), variables),
                            renderTemplate(template.getContentTemplate(), variables)
                    );
                })
                .orElseGet(() -> new RenderedNotification(fallbackTitle, fallbackContent));
    }

    @Transactional(readOnly = true)
    public boolean websocketEnabled(String receiverType, String messageType) {
        return notificationTemplateRepository.findByMessageTypeAndReceiverType(messageType, receiverType)
                .map(template -> Boolean.TRUE.equals(template.getWebsocketEnabled()))
                .orElse(true);
    }

    @Transactional(readOnly = true)
    public boolean sseEnabled(String receiverType, String messageType) {
        return notificationTemplateRepository.findByMessageTypeAndReceiverType(messageType, receiverType)
                .map(template -> Boolean.TRUE.equals(template.getSseEnabled()))
                .orElse(true);
    }

    private String renderTemplate(String template, Map<String, String> variables) {
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(safe(template));
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            String replacement = variables.getOrDefault(matcher.group(1), "");
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    private boolean defaultTrue(Boolean value) {
        return value == null || Boolean.TRUE.equals(value);
    }

    private String normalizeRequired(String value, String message) {
        String normalized = normalizeOptional(value);
        if (normalized == null) {
            throw new BusinessException(400, message);
        }
        return normalized;
    }

    private String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
