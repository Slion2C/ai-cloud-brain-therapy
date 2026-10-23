package com.cloudbrain.medicalrecord.domain;

import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.domain.Registration;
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
@Table(name = "medical_record")
public class MedicalRecord {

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

    private String chiefComplaint;
    private String presentIllness;
    private String pastHistory;
    private String physicalExam;
    private String diagnosis;
    private String treatmentAdvice;
    private Boolean aiGenerated;
    private Boolean doctorConfirmed;
    private LocalDateTime visitTime;
    private LocalDateTime createdAt;
    /** Optional ICD-10 code from the imported dictionary (V58); the written diagnosis stays authoritative. */
    private String diagnosisCode;
    private String diagnosisCodeSystem;

    protected MedicalRecord() {
    }

    public MedicalRecord(Patient patient,
                         Doctor doctor,
                         Department department,
                         Registration registration,
                         String chiefComplaint,
                         String presentIllness,
                         String pastHistory,
                         String physicalExam,
                         String diagnosis,
                         String treatmentAdvice,
                         Boolean aiGenerated,
                         Boolean doctorConfirmed,
                         LocalDateTime visitTime) {
        this.patient = patient;
        this.doctor = doctor;
        this.department = department;
        this.registration = registration;
        this.chiefComplaint = chiefComplaint;
        this.presentIllness = presentIllness;
        this.pastHistory = pastHistory;
        this.physicalExam = physicalExam;
        this.diagnosis = diagnosis;
        this.treatmentAdvice = treatmentAdvice;
        this.aiGenerated = aiGenerated;
        this.doctorConfirmed = doctorConfirmed;
        this.visitTime = visitTime;
        this.createdAt = LocalDateTime.now();
    }

    public void updateConfirmedRecord(String chiefComplaint,
                                      String presentIllness,
                                      String pastHistory,
                                      String physicalExam,
                                      String diagnosis,
                                      String treatmentAdvice,
                                      Boolean aiGenerated,
                                      LocalDateTime visitTime) {
        this.chiefComplaint = chiefComplaint;
        this.presentIllness = presentIllness;
        this.pastHistory = pastHistory;
        this.physicalExam = physicalExam;
        this.diagnosis = diagnosis;
        this.treatmentAdvice = treatmentAdvice;
        this.aiGenerated = aiGenerated;
        this.doctorConfirmed = true;
        this.visitTime = visitTime;
    }

    public void code(String code, String system) {
        this.diagnosisCode = code;
        this.diagnosisCodeSystem = code == null ? null : system;
    }
    public String getDiagnosisCode() { return diagnosisCode; }
    public String getDiagnosisCodeSystem() { return diagnosisCodeSystem; }

    public Long getId() { return id; }
    public Patient getPatient() { return patient; }
    public Doctor getDoctor() { return doctor; }
    public Department getDepartment() { return department; }
    public Registration getRegistration() { return registration; }
    public String getChiefComplaint() { return chiefComplaint; }
    public String getPresentIllness() { return presentIllness; }
    public String getPastHistory() { return pastHistory; }
    public String getPhysicalExam() { return physicalExam; }
    public String getDiagnosis() { return diagnosis; }
    public String getTreatmentAdvice() { return treatmentAdvice; }
    public Boolean getAiGenerated() { return aiGenerated; }
    public Boolean getDoctorConfirmed() { return doctorConfirmed; }
    public LocalDateTime getVisitTime() { return visitTime; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
