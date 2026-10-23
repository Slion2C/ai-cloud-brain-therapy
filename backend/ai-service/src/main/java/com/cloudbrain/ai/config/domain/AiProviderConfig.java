package com.cloudbrain.ai.config.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "ai_provider_config")
public class AiProviderConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "config_type", nullable = false, unique = true, length = 32)
    private String configType;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(name = "base_url", length = 255)
    private String baseUrl;

    @Column(name = "api_key", length = 512)
    private String apiKey;

    @Column(length = 128)
    private String model;

    @Column(name = "timeout_seconds")
    private Integer timeoutSeconds;

    @Column(name = "top_k")
    private Integer topK;

    @Column(name = "sync_on_startup")
    private Boolean syncOnStartup;

    @Column(name = "collection_name", length = 128)
    private String collectionName;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected AiProviderConfig() {
    }

    public AiProviderConfig(String configType) {
        this.configType = configType;
    }

    public void updateLlm(Boolean enabled, String baseUrl, String apiKey, String model, Integer timeoutSeconds) {
        this.enabled = enabled == null || enabled;
        this.baseUrl = normalize(baseUrl);
        if (apiKey != null) {
            this.apiKey = normalize(apiKey);
        }
        this.model = normalize(model);
        this.timeoutSeconds = timeoutSeconds;
        touch();
    }

    public void updateEmbedding(String baseUrl, String apiKey, String model, Integer timeoutSeconds) {
        this.enabled = true;
        this.baseUrl = normalize(baseUrl);
        if (apiKey != null) {
            this.apiKey = normalize(apiKey);
        }
        this.model = normalize(model);
        this.timeoutSeconds = timeoutSeconds;
        touch();
    }

    public void updateRag(Boolean enabled, Boolean syncOnStartup, Integer topK) {
        this.enabled = enabled == null || enabled;
        this.syncOnStartup = syncOnStartup == null || syncOnStartup;
        this.topK = topK;
        touch();
    }

    public void updateChroma(String baseUrl, String collectionName) {
        this.enabled = true;
        this.baseUrl = normalize(baseUrl);
        this.collectionName = normalize(collectionName);
        touch();
    }

    public void updateAsr(String baseUrl, String apiKey, String model, Integer timeoutSeconds) {
        this.enabled = true;
        this.baseUrl = normalize(baseUrl);
        if (apiKey != null) {
            this.apiKey = normalize(apiKey);
        }
        this.model = normalize(model);
        this.timeoutSeconds = timeoutSeconds;
        touch();
    }

    private void touch() {
        this.updatedAt = LocalDateTime.now();
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public Long getId() {
        return id;
    }

    public String getConfigType() {
        return configType;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getModel() {
        return model;
    }

    public Integer getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public Integer getTopK() {
        return topK;
    }

    public Boolean getSyncOnStartup() {
        return syncOnStartup;
    }

    public String getCollectionName() {
        return collectionName;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
