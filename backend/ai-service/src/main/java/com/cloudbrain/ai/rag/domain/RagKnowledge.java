package com.cloudbrain.ai.rag.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "rag_knowledge")
public class RagKnowledge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String scene;

    @Column(nullable = false, length = 64)
    private String primaryKeyword;

    @Column(length = 500)
    private String synonymsJson;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, length = 1000)
    private String content;

    @Column(nullable = false, length = 64)
    private String departmentName;

    @Column(nullable = false, length = 20)
    private String riskLevel;

    @Column(nullable = false)
    private Integer priority = 0;

    /** Provenance from V56; existing rows say "团队编写，无外部出处". */
    @Column(length = 255)
    private String source;

    @Column(length = 32)
    private String version;

    /** Medical review state from V56: UNREVIEWED, REVIEWED or EXPIRED. */
    @Column(name = "review_status", nullable = false, length = 16)
    private String reviewStatus = "UNREVIEWED";

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(length = 100)
    private String vectorId;

    @Column(nullable = false)
    private Boolean vectorSynced = false;

    private LocalDateTime vectorSyncedAt;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected RagKnowledge() {
    }

    public RagKnowledge(String scene,
                        String primaryKeyword,
                        String synonymsJson,
                        String title,
                        String content,
                        String departmentName,
                        String riskLevel,
                        Integer priority) {
        this.scene = scene;
        this.primaryKeyword = primaryKeyword;
        this.synonymsJson = synonymsJson;
        this.title = title;
        this.content = content;
        this.departmentName = departmentName;
        this.riskLevel = riskLevel;
        this.priority = priority;
    }

    public Long getId() {
        return id;
    }

    public String getScene() {
        return scene;
    }

    public String getPrimaryKeyword() {
        return primaryKeyword;
    }

    public String getSynonymsJson() {
        return synonymsJson;
    }

    public String getTitle() {
        return title;
    }

    public String getContent() {
        return content;
    }

    public String getDepartmentName() {
        return departmentName;
    }

    public String getRiskLevel() {
        return riskLevel;
    }

    public Integer getPriority() {
        return priority;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public String getVectorId() {
        return vectorId;
    }

    public Boolean getVectorSynced() {
        return vectorSynced;
    }

    public void markVectorSynced(String vectorId) {
        this.vectorId = vectorId;
        this.vectorSynced = true;
        this.vectorSyncedAt = LocalDateTime.now();
    }
    public String getSource() {
        return source;
    }

    public String getVersion() {
        return version;
    }

    public String getReviewStatus() {
        return reviewStatus;
    }
}
