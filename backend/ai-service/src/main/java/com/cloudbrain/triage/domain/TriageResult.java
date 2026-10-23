package com.cloudbrain.triage.domain;

import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.patient.domain.Patient;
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
@Table(name = "triage_result")
public class TriageResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id")
    private TriageSession session;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @Column(nullable = false, length = 1000)
    private String symptomDescription;

    @Column(nullable = false, length = 100)
    private String duration;

    private Integer age;

    @Column(length = 10)
    private String gender;

    @Column(length = 500)
    private String pastHistory;

    @Column(length = 500)
    private String allergyHistory;

    @Column(length = 500)
    private String currentMedication;

    private Boolean fever;

    private Integer painLevel;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recommended_department_id")
    private Department recommendedDepartment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recommended_doctor_id")
    private Doctor recommendedDoctor;

    @Column(nullable = false, length = 20)
    private String status = "DRAFT";

    @Column(nullable = false, length = 20)
    private String riskLevel;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(nullable = false, length = 2000)
    private String suggestionsJson;

    @Column(nullable = false)
    private Boolean mockUsed = true;

    @Column(nullable = false)
    private Boolean modelUsed = false;

    @Column(nullable = false)
    private Boolean ragUsed = false;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected TriageResult() {
    }

    public TriageResult(TriageSession session,
                        Patient patient,
                        String symptomDescription,
                        String duration,
                        Integer age,
                        String gender,
                        String pastHistory,
                        String allergyHistory,
                        String currentMedication,
                        Boolean fever,
                        Integer painLevel,
                        Department recommendedDepartment,
                        String riskLevel,
                        String reason,
                        String suggestionsJson,
                        Boolean mockUsed,
                        Boolean modelUsed,
                        Boolean ragUsed) {
        this.session = session;
        this.patient = patient;
        this.symptomDescription = symptomDescription;
        this.duration = duration;
        this.age = age;
        this.gender = gender;
        this.pastHistory = pastHistory;
        this.allergyHistory = allergyHistory;
        this.currentMedication = currentMedication;
        this.fever = fever;
        this.painLevel = painLevel;
        this.recommendedDepartment = recommendedDepartment;
        this.riskLevel = riskLevel;
        this.reason = reason;
        this.suggestionsJson = suggestionsJson;
        this.mockUsed = mockUsed;
        this.modelUsed = modelUsed;
        this.ragUsed = ragUsed;
    }

    public Long getId() {
        return id;
    }

    public TriageSession getSession() {
        return session;
    }

    public Patient getPatient() {
        return patient;
    }

    public String getRiskLevel() {
        return riskLevel;
    }

    public Boolean getMockUsed() {
        return mockUsed;
    }

    public Boolean getModelUsed() {
        return modelUsed;
    }

    public Boolean getRagUsed() {
        return ragUsed;
    }

    public String getStatus() {
        return status;
    }

    public String getSymptomDescription() {
        return symptomDescription;
    }

    public String getDuration() {
        return duration;
    }

    public Integer getAge() {
        return age;
    }

    public String getGender() {
        return gender;
    }

    public String getPastHistory() {
        return pastHistory;
    }

    public String getAllergyHistory() {
        return allergyHistory;
    }

    public String getCurrentMedication() {
        return currentMedication;
    }

    public Boolean getFever() {
        return fever;
    }

    public Integer getPainLevel() {
        return painLevel;
    }

    public Department getRecommendedDepartment() {
        return recommendedDepartment;
    }

    public Doctor getRecommendedDoctor() {
        return recommendedDoctor;
    }

    public String getReason() {
        return reason;
    }

    public String getSuggestionsJson() {
        return suggestionsJson;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void confirm(Doctor doctor) {
        this.status = "CONFIRMED";
        this.recommendedDoctor = doctor;
    }

    public void recommendDoctor(Doctor doctor) {
        this.recommendedDoctor = doctor;
    }
}
