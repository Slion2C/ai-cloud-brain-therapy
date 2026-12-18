package com.cloudbrain.notification.service;

import com.cloudbrain.notification.config.NotificationProperties;
import com.cloudbrain.notification.dto.NotificationBroadcastEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class NotificationRedisPublisher {

    private static final Logger log = LoggerFactory.getLogger(NotificationRedisPublisher.class);

    private final NotificationProperties notificationProperties;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    public NotificationRedisPublisher(NotificationProperties notificationProperties,
                                      StringRedisTemplate stringRedisTemplate,
                                      ObjectMapper objectMapper) {
        this.notificationProperties = notificationProperties;
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
    }

    public boolean publish(NotificationBroadcastEvent event) {
        if (!notificationProperties.getCluster().isEnabled()) {
            return false;
        }
        try {
            String payload = objectMapper.writeValueAsString(event);
            stringRedisTemplate.convertAndSend(notificationProperties.getCluster().getTopic(), payload);
            return true;
        } catch (JsonProcessingException exception) {
            log.warn("Notification broadcast payload serialization failed: type={}",
                    exception.getClass().getName());
            return false;
        } catch (RuntimeException exception) {
            log.warn("Notification Redis publish failed: {}",
                    com.cloudbrain.common.security.SensitiveDataRedactor.redact(exception.getMessage()));
            return false;
        }
    }
}
