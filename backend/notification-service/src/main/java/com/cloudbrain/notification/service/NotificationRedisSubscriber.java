package com.cloudbrain.notification.service;

import com.cloudbrain.notification.config.NotificationProperties;
import com.cloudbrain.notification.dto.NotificationBroadcastEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Component
public class NotificationRedisSubscriber implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(NotificationRedisSubscriber.class);

    private final NotificationProperties notificationProperties;
    private final RedisConnectionFactory redisConnectionFactory;
    private final ObjectMapper objectMapper;
    private final NotificationDeliveryService notificationDeliveryService;
    private final ExecutorService executorService = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "notification-redis-subscriber");
        thread.setDaemon(true);
        return thread;
    });

    private volatile boolean running;
    private volatile RedisConnection activeConnection;

    public NotificationRedisSubscriber(NotificationProperties notificationProperties,
                                       RedisConnectionFactory redisConnectionFactory,
                                       ObjectMapper objectMapper,
                                       NotificationDeliveryService notificationDeliveryService) {
        this.notificationProperties = notificationProperties;
        this.redisConnectionFactory = redisConnectionFactory;
        this.objectMapper = objectMapper;
        this.notificationDeliveryService = notificationDeliveryService;
    }

    @Override
    public void start() {
        if (!notificationProperties.getCluster().isEnabled() || running) {
            return;
        }
        running = true;
        executorService.submit(this::subscribeLoop);
    }

    @Override
    public void stop() {
        running = false;
        RedisConnection connection = activeConnection;
        if (connection != null) {
            try {
                connection.close();
            } catch (RuntimeException ignored) {
            }
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }

    @PreDestroy
    public void shutdown() {
        stop();
        executorService.shutdownNow();
    }

    private void subscribeLoop() {
        byte[] topic = notificationProperties.getCluster().getTopic().getBytes(StandardCharsets.UTF_8);
        MessageListener listener = this::handleMessage;
        while (running) {
            try (RedisConnection connection = redisConnectionFactory.getConnection()) {
                activeConnection = connection;
                connection.subscribe(listener, topic);
            } catch (RuntimeException exception) {
                if (running) {
                    log.warn("Notification Redis subscribe failed, retrying later: {}",
                            com.cloudbrain.common.security.SensitiveDataRedactor.redact(exception.getMessage()));
                    sleepQuietly();
                }
            } finally {
                activeConnection = null;
            }
        }
    }

    private void handleMessage(Message message, byte[] pattern) {
        try {
            String payload = new String(message.getBody(), StandardCharsets.UTF_8);
            NotificationBroadcastEvent event = objectMapper.readValue(payload, NotificationBroadcastEvent.class);
            notificationDeliveryService.deliverBroadcast(event);
        } catch (Exception exception) {
            log.warn("Notification Redis message handling failed: {}",
                    com.cloudbrain.common.security.SensitiveDataRedactor.redact(exception.getMessage()));
        }
    }

    private void sleepQuietly() {
        try {
            Thread.sleep(5000);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
