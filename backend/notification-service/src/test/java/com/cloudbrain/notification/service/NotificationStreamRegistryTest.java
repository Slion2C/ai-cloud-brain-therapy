package com.cloudbrain.notification.service;

import com.cloudbrain.notification.domain.NotificationMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationStreamRegistryTest {

    private NotificationStreamRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new NotificationStreamRegistry();
    }

    @Test
    void subscribeReturnsEmitter() {
        SseEmitter emitter = registry.subscribe("PATIENT", 1L, 0);
        assertThat(emitter).isNotNull();
    }

    @Test
    void subscribeMultipleTimesAddsMultipleEmitters() {
        registry.subscribe("PATIENT", 1L, 0);
        registry.subscribe("PATIENT", 1L, 0);

        // Publish should not throw even with multiple emitters
        var msg = new NotificationMessage("PATIENT", 1L, "TYPE", "title", "content");
        registry.publish(msg, 1);
    }

    @Test
    void publishToUnregisteredReceiverDoesNothing() {
        var msg = new NotificationMessage("DOCTOR", 2L, "TYPE", "title", "content");
        registry.publish(msg, 0);
    }

    @Test
    void publishSendsToCorrectReceiver() {
        registry.subscribe("PATIENT", 1L, 0);
        var msg = new NotificationMessage("PATIENT", 1L, "TYPE", "title", "content");
        registry.publish(msg, 2);
    }

    @Test
    void recordsHaveCorrectFields() {
        var msg = new NotificationMessage("DOCTOR", 3L, "TYPE", "Test Title", "Test Content");
        var event = NotificationStreamRegistry.NotificationEvent.from(msg, 5);

        assertThat(event.id()).isEqualTo(msg.getId());
        assertThat(event.messageType()).isEqualTo("TYPE");
        assertThat(event.title()).isEqualTo("Test Title");
        assertThat(event.content()).isEqualTo("Test Content");
        assertThat(event.unreadCount()).isEqualTo(5);
    }

    @Test
    void streamEventRecords() {
        var event = new NotificationStreamRegistry.StreamEvent("CONNECTED", 0, "connected", null);
        assertThat(event.type()).isEqualTo("CONNECTED");
        assertThat(event.message()).isEqualTo("connected");
    }
}
