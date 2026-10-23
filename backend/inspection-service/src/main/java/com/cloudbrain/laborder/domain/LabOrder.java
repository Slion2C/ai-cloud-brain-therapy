package com.cloudbrain.laborder.domain;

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
@Table(name = "lab_order")
@org.hibernate.annotations.DynamicUpdate
public class LabOrder {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_PROCESSING = "PROCESSING";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String orderNo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "doctor_id", nullable = false)
    // Legacy imported rows may reference a removed doctor. Keep the order visible;
    // workflow completion rejects the missing association. DynamicUpdate preserves its original FK.
    @org.hibernate.annotations.NotFound(action = org.hibernate.annotations.NotFoundAction.IGNORE)
    private Doctor doctor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id", nullable = false)
    private Department department;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registration_id", nullable = false)
    private Registration registration;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lab_item_id", nullable = false)
    private LabItem labItem;

    @Column(length = 300)
    private String clinicalDiagnosis;

    @Column(length = 500)
    private String purpose;

    @Column(length = 500)
    private String remark;

    @Column(nullable = false, length = 20)
    private String status = STATUS_PENDING;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt;
    private LocalDateTime completedAt;

    protected LabOrder() {
    }

    public LabOrder(String orderNo,
                    Patient patient,
                    Doctor doctor,
                    Department department,
                    Registration registration,
                    LabItem labItem,
                    String clinicalDiagnosis,
                    String purpose,
                    String remark) {
        this.orderNo = orderNo;
        this.patient = patient;
        this.doctor = doctor;
        this.department = department;
        this.registration = registration;
        this.labItem = labItem;
        this.clinicalDiagnosis = clinicalDiagnosis;
        this.purpose = purpose;
        this.remark = remark;
    }

    public Long getId() { return id; }
    public String getOrderNo() { return orderNo; }
    public Patient getPatient() { return patient; }
    public Doctor getDoctor() { return doctor; }
    public Department getDepartment() { return department; }
    public Registration getRegistration() { return registration; }
    public LabItem getLabItem() { return labItem; }
    public String getClinicalDiagnosis() { return clinicalDiagnosis; }
    public String getPurpose() { return purpose; }
    public String getRemark() { return remark; }
    public String getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }

    public void startProcessing() {
        this.status = STATUS_PROCESSING;
        this.updatedAt = LocalDateTime.now();
    }

    public void complete() {
        this.status = STATUS_COMPLETED;
        this.updatedAt = LocalDateTime.now();
        this.completedAt = this.updatedAt;
    }
}
