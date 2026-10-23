package com.cloudbrain.notification.template.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "notification_template")
public class NotificationTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String messageType;

    @Column(nullable = false, length = 32)
    private String receiverType;

    @Column(nullable = false, length = 128)
    private String sceneName;

    @Column(nullable = false, length = 128)
    private String titleTemplate;

    @Lob
    @Column(nullable = false, columnDefinition = "TEXT")
    private String contentTemplate;

    @Column(nullable = false)
    private Boolean templateEnabled = true;

    @Column(nullable = false)
    private Boolean websocketEnabled = true;

    @Column(nullable = false)
    private Boolean sseEnabled = true;

    @Column(length = 512)
    private String remark;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @Column(length = 64)
    private String updatedBy;

    protected NotificationTemplate() {
    }

    public NotificationTemplate(String messageType,
                                String receiverType,
                                String sceneName,
                                String titleTemplate,
                                String contentTemplate,
                                String remark) {
        this.messageType = messageType;
        this.receiverType = receiverType;
        this.sceneName = sceneName;
        this.titleTemplate = titleTemplate;
        this.contentTemplate = contentTemplate;
        this.remark = remark;
    }

    public void update(String sceneName,
                       String titleTemplate,
                       String contentTemplate,
                       Boolean templateEnabled,
                       Boolean websocketEnabled,
                       Boolean sseEnabled,
                       String remark,
                       String updatedBy) {
        this.sceneName = sceneName;
        this.titleTemplate = titleTemplate;
        this.contentTemplate = contentTemplate;
        this.templateEnabled = templateEnabled;
        this.websocketEnabled = websocketEnabled;
        this.sseEnabled = sseEnabled;
        this.remark = remark;
        this.updatedBy = updatedBy;
        this.updatedAt = LocalDateTime.now();
    }

    public void updateStatus(Boolean templateEnabled,
                             Boolean websocketEnabled,
                             Boolean sseEnabled,
                             String updatedBy) {
        if (templateEnabled != null) {
            this.templateEnabled = templateEnabled;
        }
        if (websocketEnabled != null) {
            this.websocketEnabled = websocketEnabled;
        }
        if (sseEnabled != null) {
            this.sseEnabled = sseEnabled;
        }
        this.updatedBy = updatedBy;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getMessageType() {
        return messageType;
    }

    public String getReceiverType() {
        return receiverType;
    }

    public String getSceneName() {
        return sceneName;
    }

    public String getTitleTemplate() {
        return titleTemplate;
    }

    public String getContentTemplate() {
        return contentTemplate;
    }

    public Boolean getTemplateEnabled() {
        return templateEnabled;
    }

    public Boolean getWebsocketEnabled() {
        return websocketEnabled;
    }

    public Boolean getSseEnabled() {
        return sseEnabled;
    }

    public String getRemark() {
        return remark;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }
}
