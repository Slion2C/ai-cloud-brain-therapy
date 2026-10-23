package com.cloudbrain.rule.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "disease_rule")
public class DiseaseRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 128)
    private String diseaseName;

    @Column(length = 512)
    private String aliases;

    @Column(length = 128)
    private String departmentName;

    @Column(length = 1024)
    private String symptomKeywords;

    @Column(length = 32)
    private String riskLevel;

    @Column(columnDefinition = "TEXT")
    private String dietAdvice;

    @Column(columnDefinition = "TEXT")
    private String lifestyleAdvice;

    @Column(columnDefinition = "TEXT")
    private String exerciseAdvice;

    @Column(columnDefinition = "TEXT")
    private String medicationNotes;

    @Column(columnDefinition = "TEXT")
    private String followUpReminder;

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

    protected DiseaseRule() {
    }

    public DiseaseRule(String diseaseName) {
        this.diseaseName = diseaseName;
    }

    public void update(String diseaseName, String aliases, String departmentName, String symptomKeywords,
                       String riskLevel, String dietAdvice, String lifestyleAdvice, String exerciseAdvice,
                       String medicationNotes, String followUpReminder, Boolean enabled) {
        this.diseaseName = diseaseName;
        this.aliases = aliases;
        this.departmentName = departmentName;
        this.symptomKeywords = symptomKeywords;
        this.riskLevel = riskLevel;
        this.dietAdvice = dietAdvice;
        this.lifestyleAdvice = lifestyleAdvice;
        this.exerciseAdvice = exerciseAdvice;
        this.medicationNotes = medicationNotes;
        this.followUpReminder = followUpReminder;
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

    public String getDiseaseName() {
        return diseaseName;
    }

    public String getAliases() {
        return aliases;
    }

    public String getDepartmentName() {
        return departmentName;
    }

    public String getSymptomKeywords() {
        return symptomKeywords;
    }

    public String getRiskLevel() {
        return riskLevel;
    }

    public String getDietAdvice() {
        return dietAdvice;
    }

    public String getLifestyleAdvice() {
        return lifestyleAdvice;
    }

    public String getExerciseAdvice() {
        return exerciseAdvice;
    }

    public String getMedicationNotes() {
        return medicationNotes;
    }

    public String getFollowUpReminder() {
        return followUpReminder;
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
