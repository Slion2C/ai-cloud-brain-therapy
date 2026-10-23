package com.cloudbrain.ai.prompt.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "ai_prompt_template")
public class AiPromptTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String scene;

    @Column(nullable = false, length = 128)
    private String name;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String templateContent;

    @Column(nullable = false, length = 32)
    private String version = "v1";

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected AiPromptTemplate() {
    }

    public AiPromptTemplate(String scene, String name, String templateContent) {
        this.scene = scene;
        this.name = name;
        this.templateContent = templateContent;
    }

    public void updateContent(String name, String templateContent) {
        this.name = name;
        this.templateContent = templateContent;
        this.updatedAt = LocalDateTime.now();
    }

    public void update(String name, String templateContent, String version, Boolean enabled) {
        this.name = name;
        this.templateContent = templateContent;
        if (version != null && !version.isBlank()) {
            this.version = version;
        }
        if (enabled != null) {
            this.enabled = enabled;
        }
        this.updatedAt = LocalDateTime.now();
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getScene() {
        return scene;
    }

    public String getName() {
        return name;
    }

    public String getTemplateContent() {
        return templateContent;
    }

    public String getVersion() {
        return version;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
