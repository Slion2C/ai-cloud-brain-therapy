package com.cloudbrain.ai.rag.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "rag_chunk")
public class RagChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private RagDocument document;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(length = 500)
    private String keywords;

    @Column(nullable = false, length = 64)
    private String scene;

    @Column(length = 128)
    private String vectorId;

    @Column(nullable = false)
    private Integer chunkIndex = 0;

    @Column(nullable = false)
    private Integer startOffset = 0;

    @Column(nullable = false)
    private Integer endOffset = 0;

    @Column(nullable = false)
    private Boolean vectorSynced = false;

    private LocalDateTime vectorSyncedAt;

    @Column(length = 1000)
    private String vectorErrorMessage;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt = LocalDateTime.now();

    protected RagChunk() {
    }

    public RagChunk(RagDocument document, String content, String keywords, String scene) {
        this.document = document;
        this.content = content;
        this.keywords = keywords;
        this.scene = scene;
    }

    public RagChunk(RagDocument document,
                    String content,
                    String keywords,
                    String scene,
                    Integer chunkIndex,
                    Integer startOffset,
                    Integer endOffset) {
        this.document = document;
        this.content = content;
        this.keywords = keywords;
        this.scene = scene;
        this.chunkIndex = chunkIndex;
        this.startOffset = startOffset;
        this.endOffset = endOffset;
    }

    public void update(String content, String keywords, String scene) {
        this.content = content;
        this.keywords = keywords;
        this.scene = scene;
        touch();
    }

    public void updateEnabled(Boolean enabled) {
        this.enabled = enabled;
        touch();
    }

    public void markVectorSynced(String vectorId) {
        this.vectorId = vectorId;
        this.vectorSynced = true;
        this.vectorSyncedAt = LocalDateTime.now();
        this.vectorErrorMessage = null;
        touch();
    }

    public void markVectorFailed(String errorMessage) {
        this.vectorSynced = false;
        this.vectorErrorMessage = limit(errorMessage);
        touch();
    }

    public void markVectorPending() {
        this.vectorSynced = false;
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

    public RagDocument getDocument() {
        return document;
    }

    public String getContent() {
        return content;
    }

    public String getKeywords() {
        return keywords;
    }

    public String getScene() {
        return scene;
    }

    public String getVectorId() {
        return vectorId;
    }

    public Integer getChunkIndex() {
        return chunkIndex;
    }

    public Integer getStartOffset() {
        return startOffset;
    }

    public Integer getEndOffset() {
        return endOffset;
    }

    public Boolean getVectorSynced() {
        return vectorSynced;
    }

    public LocalDateTime getVectorSyncedAt() {
        return vectorSyncedAt;
    }

    public String getVectorErrorMessage() {
        return vectorErrorMessage;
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
