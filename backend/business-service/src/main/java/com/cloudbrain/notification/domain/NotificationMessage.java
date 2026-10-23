package com.cloudbrain.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "notification_message")
public class NotificationMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String receiverType;

    @Column(nullable = false)
    private Long receiverId;

    @Column(nullable = false, length = 64)
    private String messageType;

    @Column(nullable = false, length = 128)
    private String title;
    @Column(columnDefinition = "TEXT")
    private String content;

    @Column(nullable = false, length = 32)
    private String status = "UNREAD";

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime readAt;

    @Column(nullable = false, length = 64, unique = true)
    private String eventId = UUID.randomUUID().toString();

    @Column(nullable = false, length = 32)
    private String deliveryStatus = "PENDING";

    @Column(nullable = false)
    private int retryCount = 0;

    private LocalDateTime lastAttemptAt;

    private LocalDateTime nextRetryAt;

    private LocalDateTime deliveredAt;

    private LocalDateTime ackedAt;

    @Column(length = 512)
    private String lastError;

    protected NotificationMessage() {
    }

    public NotificationMessage(String receiverType,
                               Long receiverId,
                               String messageType,
                               String title,
                               String content) {
        this.receiverType = receiverType;
        this.receiverId = receiverId;
        this.messageType = messageType;
        this.title = title;
        this.content = content;
    }

    public Long getId() {
        return id;
    }

    public String getReceiverType() {
        return receiverType;
    }

    public Long getReceiverId() {
        return receiverId;
    }

    public String getMessageType() {
        return messageType;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public String getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getReadAt() {
        return readAt;
    }

    public String getEventId() {
        return eventId;
    }

    public String getDeliveryStatus() {
        return deliveryStatus;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public LocalDateTime getLastAttemptAt() {
        return lastAttemptAt;
    }

    public LocalDateTime getNextRetryAt() {
        return nextRetryAt;
    }

    public LocalDateTime getDeliveredAt() {
        return deliveredAt;
    }

    public LocalDateTime getAckedAt() {
        return ackedAt;
    }

    public String getLastError() {
        return lastError;
    }

    public void markRead() {
        this.status = "READ";
        this.readAt = LocalDateTime.now();
    }

    public void recordDeliveryAttempt(int maxAttempts) {
        if ("ACKED".equals(deliveryStatus)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        this.retryCount = retryCount + 1;
        this.lastAttemptAt = now;
        if (deliveredAt == null) {
            this.deliveredAt = now;
        }
        this.lastError = null;
        if (retryCount >= maxAttempts) {
            this.deliveryStatus = "FAILED";
            this.nextRetryAt = null;
        } else {
            this.deliveryStatus = "DELIVERED";
            this.nextRetryAt = now.plusSeconds(nextRetryDelaySeconds(retryCount));
        }
    }

    public void recordDeliveryFailure(String error, int maxAttempts) {
        if ("ACKED".equals(deliveryStatus)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        this.retryCount = retryCount + 1;
        this.lastAttemptAt = now;
        this.lastError = trimError(error);
        if (retryCount >= maxAttempts) {
            this.deliveryStatus = "FAILED";
            this.nextRetryAt = null;
        } else {
            this.deliveryStatus = "PENDING";
            this.nextRetryAt = now.plusSeconds(nextRetryDelaySeconds(retryCount));
        }
    }

    public void markAcked() {
        LocalDateTime now = LocalDateTime.now();
        this.deliveryStatus = "ACKED";
        this.ackedAt = now;
        if (deliveredAt == null) {
            this.deliveredAt = now;
        }
        this.nextRetryAt = null;
        this.lastError = null;
    }

    public boolean belongsTo(String receiverType, Long receiverId) {
        return this.receiverType.equals(receiverType) && this.receiverId.equals(receiverId);
    }

    private long nextRetryDelaySeconds(int attempts) {
        if (attempts <= 1) {
            return 30;
        }
        if (attempts == 2) {
            return 60;
        }
        if (attempts == 3) {
            return 300;
        }
        return 900;
    }

    private String trimError(String error) {
        if (error == null) {
            return null;
        }
        return error.length() > 512 ? error.substring(0, 512) : error;
    }
}
