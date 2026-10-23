package com.cloudbrain.ai.log.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "ai_call_log")
public class AiCallLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String scene;

    @Column(length = 128)
    private String model;

    @Column(nullable = false)
    private Boolean modelUsed = false;

    @Column(nullable = false)
    private Boolean mockUsed = false;

    @Column(nullable = false)
    private Boolean ragUsed = false;

    @Lob
    private String requestSummary;

    @Lob
    private String responseSummary;

    @Column(length = 500)
    private String errorMessage;

    /** Structured evidence metadata only; never patient text, images, prompts or raw model output. */
    @Lob
    private String evidenceTraceJson;

    private Long durationMillis;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected AiCallLog() {
    }

    public AiCallLog(String scene,
                     String model,
                     Boolean modelUsed,
                     Boolean mockUsed,
                     Boolean ragUsed,
                     String requestSummary,
                     String responseSummary,
                     String errorMessage,
                     Long durationMillis) {
        this(scene, model, modelUsed, mockUsed, ragUsed, requestSummary, responseSummary, errorMessage, durationMillis, null);
    }

    public AiCallLog(String scene,
                     String model,
                     Boolean modelUsed,
                     Boolean mockUsed,
                     Boolean ragUsed,
                     String requestSummary,
                     String responseSummary,
                     String errorMessage,
                     Long durationMillis,
                     String evidenceTraceJson) {
        this.scene = scene;
        this.model = model;
        this.modelUsed = modelUsed;
        this.mockUsed = mockUsed;
        this.ragUsed = ragUsed;
        this.requestSummary = requestSummary;
        this.responseSummary = responseSummary;
        this.errorMessage = errorMessage;
        this.durationMillis = durationMillis;
        this.evidenceTraceJson = evidenceTraceJson;
    }

    public Long getId() {
        return id;
    }

    public String getScene() {
        return scene;
    }

    public String getModel() {
        return model;
    }

    public Boolean getModelUsed() {
        return modelUsed;
    }

    public Boolean getMockUsed() {
        return mockUsed;
    }

    public Boolean getRagUsed() {
        return ragUsed;
    }

    public String getRequestSummary() {
        return requestSummary;
    }

    public String getResponseSummary() {
        return responseSummary;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getEvidenceTraceJson() {
        return evidenceTraceJson;
    }

    public Long getDurationMillis() {
        return durationMillis;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
