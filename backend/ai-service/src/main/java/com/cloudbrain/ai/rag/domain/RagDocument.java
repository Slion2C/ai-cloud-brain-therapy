package com.cloudbrain.ai.rag.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "rag_document")
public class RagDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 128)
    private String title;

    @Column(nullable = false, length = 64)
    private String docType;

    @Column(length = 255)
    private String source;

    @Column(length = 255)
    private String originalFilename;

    private Long fileSize;

    @Column(nullable = false, length = 64)
    private String scene = "GENERAL";

    @Column(nullable = false, length = 32)
    private String status = "READY";

    @Column(nullable = false)
    private Integer chunkCount = 0;

    @Column(nullable = false, length = 32)
    private String vectorStatus = "PENDING";

    private LocalDateTime vectorSyncedAt;

    @Column(length = 1000)
    private String vectorErrorMessage;

    @Column(nullable = false, length = 32)
    private String version = "v1";

    /** Medical review state from V56: UNREVIEWED, REVIEWED or EXPIRED. */
    @Column(name = "review_status", nullable = false, length = 16)
    private String reviewStatus = "UNREVIEWED";

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt = LocalDateTime.now();

    protected RagDocument() {
    }

    public RagDocument(String title, String docType, String source) {
        this.title = title;
        this.docType = docType;
        this.source = source;
    }

    public void update(String docType, String source) {
        this.docType = docType;
        this.source = source;
        touch();
    }

    public void updateUpload(String title,
                             String docType,
                             String source,
                             String version,
                             String scene,
                             String originalFilename,
                             Long fileSize,
                             Integer chunkCount) {
        this.title = title;
        this.docType = docType;
        this.source = source;
        this.version = version;
        this.scene = scene;
        this.originalFilename = originalFilename;
        this.fileSize = fileSize;
        this.chunkCount = chunkCount;
        this.status = "READY";
        this.vectorStatus = "PENDING";
        this.vectorErrorMessage = null;
        this.vectorSyncedAt = null;
        this.enabled = true;
        touch();
    }

    public void updateChunkCount(int chunkCount) {
        this.chunkCount = chunkCount;
        touch();
    }

    public void updateEnabled(Boolean enabled) {
        this.enabled = enabled;
        touch();
    }

    public void markVectorSynced() {
        this.vectorStatus = "SYNCED";
        this.vectorSyncedAt = LocalDateTime.now();
        this.vectorErrorMessage = null;
        touch();
    }

    public void markVectorFailed(String errorMessage) {
        this.vectorStatus = "VECTOR_FAILED";
        this.vectorErrorMessage = limit(errorMessage);
        touch();
    }

    public void markVectorPending() {
        this.vectorStatus = "PENDING";
        this.vectorSyncedAt = null;
        this.vectorErrorMessage = null;
        touch();
    }

    private void touch() {
        this.updatedAt = LocalDateTime.now();
    }

    private String limit(String value) {
        if (value == null) {
            return null;
        }
        return value.length() > 1000 ? value.substring(0, 1000) : value;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDocType() {
        return docType;
    }

    public String getSource() {
        return source;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public String getScene() {
        return scene;
    }

    public String getStatus() {
        return status;
    }

    public Integer getChunkCount() {
        return chunkCount;
    }

    public String getVectorStatus() {
        return vectorStatus;
    }

    public LocalDateTime getVectorSyncedAt() {
        return vectorSyncedAt;
    }

    public String getVectorErrorMessage() {
        return vectorErrorMessage;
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
    public String getReviewStatus() {
        return reviewStatus;
    }
}
