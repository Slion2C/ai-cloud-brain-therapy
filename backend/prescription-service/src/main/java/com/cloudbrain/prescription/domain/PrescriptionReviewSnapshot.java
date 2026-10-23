package com.cloudbrain.prescription.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.time.LocalDateTime;

@Entity
@Table(name = "pharmacy_review_snapshot",
        uniqueConstraints = @UniqueConstraint(name = "uk_pharmacy_review_stage", columnNames = {"prescription_id", "stage"}))
public class PrescriptionReviewSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prescription_id", nullable = false)
    private Prescription prescription;

    @Column(nullable = false, length = 32)
    private String stage;

    @Column(nullable = false, length = 32)
    private String sourceType;

    @Column(length = 32)
    private String riskLevel;

    @Column(columnDefinition = "TEXT")
    private String reviewResult;

    @Column(columnDefinition = "TEXT")
    private String reviewSuggestion;

    @Column(columnDefinition = "LONGTEXT")
    private String interactionsJson;

    @Column(columnDefinition = "LONGTEXT")
    private String allergyRisksJson;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String ruleFindingsJson;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String inputSnapshotJson;

    @Column(nullable = false, length = 24)
    private String status;

    @Column(nullable = false)
    private Boolean hardBlocked = false;

    @Column(nullable = false)
    private Boolean acknowledged = false;

    private Long acknowledgedBy;
    private LocalDateTime acknowledgedAt;

    @Column(columnDefinition = "TEXT")
    private String reviewNote;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @Version
    @Column(nullable = false)
    private Long rowVersion = 0L;

    protected PrescriptionReviewSnapshot() {
    }

    public PrescriptionReviewSnapshot(Prescription prescription,
                                      String stage,
                                      String sourceType,
                                      String riskLevel,
                                      String reviewResult,
                                      String reviewSuggestion,
                                      String interactionsJson,
                                      String allergyRisksJson,
                                      String ruleFindingsJson,
                                      String inputSnapshotJson,
                                      String status,
                                      Boolean hardBlocked) {
        this.prescription = prescription;
        this.stage = stage;
        this.sourceType = sourceType;
        this.riskLevel = riskLevel;
        this.reviewResult = reviewResult;
        this.reviewSuggestion = reviewSuggestion;
        this.interactionsJson = interactionsJson;
        this.allergyRisksJson = allergyRisksJson;
        this.ruleFindingsJson = ruleFindingsJson;
        this.inputSnapshotJson = inputSnapshotJson;
        this.status = status;
        this.hardBlocked = Boolean.TRUE.equals(hardBlocked);
        this.updatedAt = LocalDateTime.now();
    }

    public void updateEvaluation(String status, boolean hardBlocked, String ruleFindingsJson, String inputSnapshotJson) {
        this.status = status;
        this.hardBlocked = hardBlocked;
        this.ruleFindingsJson = ruleFindingsJson;
        this.inputSnapshotJson = inputSnapshotJson;
        this.updatedAt = LocalDateTime.now();
    }

    public void acknowledge(Long accountId, String note) {
        this.acknowledged = true;
        this.acknowledgedBy = accountId;
        this.acknowledgedAt = LocalDateTime.now();
        this.reviewNote = note == null ? null : note.trim();
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Prescription getPrescription() { return prescription; }
    public String getStage() { return stage; }
    public String getSourceType() { return sourceType; }
    public String getRiskLevel() { return riskLevel; }
    public String getReviewResult() { return reviewResult; }
    public String getReviewSuggestion() { return reviewSuggestion; }
    public String getInteractionsJson() { return interactionsJson; }
    public String getAllergyRisksJson() { return allergyRisksJson; }
    public String getRuleFindingsJson() { return ruleFindingsJson; }
    public String getInputSnapshotJson() { return inputSnapshotJson; }
    public String getStatus() { return status; }
    public Boolean getHardBlocked() { return hardBlocked; }
    public Boolean getAcknowledged() { return acknowledged; }
    public Long getAcknowledgedBy() { return acknowledgedBy; }
    public LocalDateTime getAcknowledgedAt() { return acknowledgedAt; }
    public String getReviewNote() { return reviewNote; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
