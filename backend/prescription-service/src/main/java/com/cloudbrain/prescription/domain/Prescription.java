package com.cloudbrain.prescription.domain;

import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.domain.Registration;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "prescription")
public class Prescription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id")
    private Doctor doctor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Department department;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registration_id")
    private Registration registration;

    private String prescriptionNo;
    private String diagnosis;
    private String reviewRiskLevel;
    private String reviewResult;
    private String reviewSuggestion;
    @Column(columnDefinition = "LONGTEXT")
    private String reviewInteractionsJson;
    @Column(columnDefinition = "LONGTEXT")
    private String reviewAllergyRisksJson;
    private Boolean reviewModelUsed;
    private Boolean reviewMockUsed;
    private String status;
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "prescription", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PrescriptionItem> items = new ArrayList<>();

    protected Prescription() {
    }

    public Prescription(Patient patient,
                        Doctor doctor,
                        Department department,
                        Registration registration,
                        String prescriptionNo,
                        String diagnosis,
                        String reviewRiskLevel,
                        String reviewResult,
                        String reviewSuggestion,
                        String status,
                        LocalDateTime createdAt) {
        this.patient = patient;
        this.doctor = doctor;
        this.department = department;
        this.registration = registration;
        this.prescriptionNo = prescriptionNo;
        this.diagnosis = diagnosis;
        this.reviewRiskLevel = reviewRiskLevel;
        this.reviewResult = reviewResult;
        this.reviewSuggestion = reviewSuggestion;
        this.status = status;
        this.createdAt = createdAt == null ? LocalDateTime.now() : createdAt;
    }

    public void addItem(PrescriptionItem item) {
        item.attachTo(this);
        this.items.add(item);
    }

    public void markDispensed() {
        this.status = "DISPENSED";
    }

    public void markReturned() {
        this.status = "RETURNED";
    }

    public void markReturnedPartial() {
        this.status = "RETURNED_PARTIAL";
    }

    public Long getId() { return id; }
    public Patient getPatient() { return patient; }
    public Doctor getDoctor() { return doctor; }
    public Department getDepartment() { return department; }
    public Registration getRegistration() { return registration; }
    public String getPrescriptionNo() { return prescriptionNo; }
    public String getDiagnosis() { return diagnosis; }
    public String getReviewRiskLevel() { return reviewRiskLevel; }
    public String getReviewResult() { return reviewResult; }
    public String getReviewSuggestion() { return reviewSuggestion; }
    public String getReviewInteractionsJson() { return reviewInteractionsJson; }
    public String getReviewAllergyRisksJson() { return reviewAllergyRisksJson; }
    public Boolean getReviewModelUsed() { return reviewModelUsed; }
    public Boolean getReviewMockUsed() { return reviewMockUsed; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public List<PrescriptionItem> getItems() { return items; }

    public void setReviewDetails(String interactionsJson,
                                 String allergyRisksJson,
                                 Boolean modelUsed,
                                 Boolean mockUsed) {
        this.reviewInteractionsJson = interactionsJson;
        this.reviewAllergyRisksJson = allergyRisksJson;
        this.reviewModelUsed = modelUsed;
        this.reviewMockUsed = mockUsed;
    }
}
