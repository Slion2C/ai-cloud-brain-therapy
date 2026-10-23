package com.cloudbrain.rule.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "clinical_indicator_rule")
public class ClinicalIndicatorRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 16)
    private String resultType;

    @Column(nullable = false, length = 128)
    private String itemName;

    @Column(nullable = false, length = 128)
    private String indicatorName;

    @Column(length = 128)
    private String normalRange;

    @Column(length = 1024)
    private String abnormalKeywords;

    @Column(length = 32)
    private String riskLevel;

    @Column(columnDefinition = "TEXT")
    private String explanation;

    @Column(columnDefinition = "TEXT")
    private String suggestion;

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

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected ClinicalIndicatorRule() {
    }

    public ClinicalIndicatorRule(String resultType, String itemName, String indicatorName) {
        this.resultType = resultType;
        this.itemName = itemName;
        this.indicatorName = indicatorName;
    }

    public void update(String resultType, String itemName, String indicatorName, String normalRange,
                       String abnormalKeywords, String riskLevel, String explanation, String suggestion,
                       Boolean enabled) {
        this.resultType = resultType;
        this.itemName = itemName;
        this.indicatorName = indicatorName;
        this.normalRange = normalRange;
        this.abnormalKeywords = abnormalKeywords;
        this.riskLevel = riskLevel;
        this.explanation = explanation;
        this.suggestion = suggestion;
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

    public String getResultType() {
        return resultType;
    }

    public String getItemName() {
        return itemName;
    }

    public String getIndicatorName() {
        return indicatorName;
    }

    public String getNormalRange() {
        return normalRange;
    }

    public String getAbnormalKeywords() {
        return abnormalKeywords;
    }

    public String getRiskLevel() {
        return riskLevel;
    }

    public String getExplanation() {
        return explanation;
    }

    public String getSuggestion() {
        return suggestion;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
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
