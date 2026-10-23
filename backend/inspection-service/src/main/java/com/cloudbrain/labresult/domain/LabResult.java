package com.cloudbrain.labresult.domain;

import com.cloudbrain.department.domain.Department;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.laborder.domain.LabOrder;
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
@Table(name = "lab_result")
public class LabResult {
    @jakarta.persistence.Column(columnDefinition="LONGTEXT") private String snapshotJson;
    private Long acceptedDraftId,acceptedComparisonId;
    public String getSnapshotJson(){return snapshotJson;}
    public Long getAcceptedDraftId(){return acceptedDraftId;}
    public Long getAcceptedComparisonId(){return acceptedComparisonId;}
    public void acceptWorkflow(String snapshot,Long draft,Long comparison){snapshotJson=snapshot;acceptedDraftId=draft;acceptedComparisonId=comparison;}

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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lab_order_id")
    private LabOrder labOrder;

    private String labNo;
    private String labItemName;
    private String sampleType;
    private LocalDateTime labTime;
    private String resultSummary;
    private String abnormalFlags;
    private String doctorInterpretation;
    private String aiInterpretation;
    private String source;
    private LocalDateTime createdAt;

    protected LabResult() {
    }

    public LabResult(Patient patient,
                     Doctor doctor,
                     Department department,
                     Registration registration,
                     LabOrder labOrder,
                     String labNo,
                     String labItemName,
                     String sampleType,
                     LocalDateTime labTime,
                     String resultSummary,
                     String abnormalFlags,
                     String doctorInterpretation,
                     String aiInterpretation,
                     String source) {
        this.patient = patient;
        this.doctor = doctor;
        this.department = department;
        this.registration = registration;
        this.labOrder = labOrder;
        this.labNo = labNo;
        this.labItemName = labItemName;
        this.sampleType = sampleType;
        this.labTime = labTime;
        this.resultSummary = resultSummary;
        this.abnormalFlags = abnormalFlags;
        this.doctorInterpretation = doctorInterpretation;
        this.aiInterpretation = aiInterpretation;
        this.source = source;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Patient getPatient() { return patient; }
    public Doctor getDoctor() { return doctor; }
    public Department getDepartment() { return department; }
    public Registration getRegistration() { return registration; }
    public LabOrder getLabOrder() { return labOrder; }
    public String getLabNo() { return labNo; }
    public String getLabItemName() { return labItemName; }
    public String getSampleType() { return sampleType; }
    public LocalDateTime getLabTime() { return labTime; }
    public String getResultSummary() { return resultSummary; }
    public String getAbnormalFlags() { return abnormalFlags; }
    public String getDoctorInterpretation() { return doctorInterpretation; }
    public String getAiInterpretation() { return aiInterpretation; }
    public String getSource() { return source; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
