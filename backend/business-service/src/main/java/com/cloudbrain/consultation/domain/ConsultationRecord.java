package com.cloudbrain.consultation.domain;

import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.registration.domain.Registration;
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
@Table(name = "consultation_record")
public class ConsultationRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registration_id", nullable = false)
    private Registration registration;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id", nullable = false)
    private Doctor doctor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id", nullable = false)
    private Department department;

    @Column(nullable = false, length = 1000)
    private String chiefComplaint;

    @Column(length = 2000)
    private String presentIllness;

    @Column(length = 2000)
    private String pastHistory;

    @Column(length = 2000)
    private String physicalExam;

    @Column(length = 1000)
    private String initialDiagnosis;

    @Column(length = 2000)
    private String note;

    @Column(nullable = false, length = 30)
    private String status = "SAVED";

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt;

    protected ConsultationRecord() {
    }

    public ConsultationRecord(Registration registration,
                              Patient patient,
                              Doctor doctor,
                              Department department,
                              String chiefComplaint,
                              String presentIllness,
                              String pastHistory,
                              String physicalExam,
                              String initialDiagnosis,
                              String note) {
        this.registration = registration;
        this.patient = patient;
        this.doctor = doctor;
        this.department = department;
        update(chiefComplaint, presentIllness, pastHistory, physicalExam, initialDiagnosis, note);
    }

    public void update(String chiefComplaint,
                       String presentIllness,
                       String pastHistory,
                       String physicalExam,
                       String initialDiagnosis,
                       String note) {
        this.chiefComplaint = chiefComplaint;
        this.presentIllness = presentIllness;
        this.pastHistory = pastHistory;
        this.physicalExam = physicalExam;
        this.initialDiagnosis = initialDiagnosis;
        this.note = note;
        this.status = "SAVED";
        this.updatedAt = LocalDateTime.now();
    }

    public void markRecordGenerated() {
        this.status = "RECORD_GENERATED";
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Registration getRegistration() { return registration; }
    public Patient getPatient() { return patient; }
    public Doctor getDoctor() { return doctor; }
    public Department getDepartment() { return department; }
    public String getChiefComplaint() { return chiefComplaint; }
    public String getPresentIllness() { return presentIllness; }
    public String getPastHistory() { return pastHistory; }
    public String getPhysicalExam() { return physicalExam; }
    public String getInitialDiagnosis() { return initialDiagnosis; }
    public String getNote() { return note; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
