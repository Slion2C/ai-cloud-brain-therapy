package com.cloudbrain.device.domain;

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
@Table(name = "medical_device_usage_record")
public class MedicalDeviceUsageRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "device_id", nullable = false)
    private MedicalDevice device;

    private Long examOrderId;

    @Column(name = "lab_order_id")
    private Long labOrderId;

    @Column(length = 64)
    private String examOrderNo;

    @Column(length = 100)
    private String patientName;

    @Column(length = 100)
    private String doctorName;

    @Column(nullable = false)
    private LocalDateTime usedAt;

    @Column(length = 32)
    private String resultStatus;

    @Column(nullable = false, length = 32)
    private String source = "LEGACY";

    private Long doctorId;
    private Long operatorAccountId;

    @Column(length = 100)
    private String operatorName;

    private Long completedByAccountId;

    @Column(length = 100)
    private String completedByName;

    private LocalDateTime completedAt;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected MedicalDeviceUsageRecord() {
    }

    public MedicalDeviceUsageRecord(MedicalDevice device, Long examOrderId, String examOrderNo,
                                    String patientName, String doctorName, LocalDateTime usedAt,
                                    String resultStatus) {
        this.device = device;
        this.examOrderId = examOrderId;
        this.examOrderNo = examOrderNo;
        this.patientName = patientName;
        this.doctorName = doctorName;
        this.usedAt = usedAt;
        this.resultStatus = resultStatus;
    }

    public MedicalDeviceUsageRecord(MedicalDevice device, com.cloudbrain.examorder.domain.ExamOrder order,
                                    Long operatorAccountId, String operatorName) {
        this.device = device;
        this.examOrderId = order.getId();
        this.examOrderNo = order.getOrderNo();
        this.patientName = order.getPatient().getName();
        this.doctorId = order.getDoctor() == null ? null : order.getDoctor().getId();
        this.doctorName = order.getDoctor() == null ? null : order.getDoctor().getName();
        this.operatorAccountId = operatorAccountId;
        this.operatorName = operatorName;
        this.usedAt = LocalDateTime.now();
        this.resultStatus = "PROCESSING";
        this.source = "DOCTOR_WORKFLOW";
    }

    public MedicalDeviceUsageRecord(MedicalDevice device, com.cloudbrain.laborder.domain.LabOrder order,
                                    Long operatorAccountId, String operatorName) {
        this.device = device;
        this.labOrderId = order.getId();
        this.examOrderNo = order.getOrderNo();
        this.patientName = order.getPatient().getName();
        this.doctorName = order.getDoctor() == null ? null : order.getDoctor().getName();
        this.operatorAccountId = operatorAccountId;
        this.operatorName = operatorName;
        this.usedAt = LocalDateTime.now();
        this.resultStatus = "PROCESSING";
        this.source = "LAB_WORKFLOW";
    }

    public void complete(Long accountId, String name, LocalDateTime time) {
        if (completedAt != null) return;
        completedAt = time == null ? LocalDateTime.now() : time;
        completedByAccountId = accountId;
        completedByName = name;
        resultStatus = "COMPLETED";
    }

    public Long getId() { return id; }
    public MedicalDevice getDevice() { return device; }
    public Long getExamOrderId() { return examOrderId; }
    public Long getLabOrderId() { return labOrderId; }
    public String getExamOrderNo() { return examOrderNo; }
    public String getPatientName() { return patientName; }
    public String getDoctorName() { return doctorName; }
    public LocalDateTime getUsedAt() { return usedAt; }
    public String getResultStatus() { return resultStatus; }
    public String getSource() { return source; }
    public Long getDoctorId() { return doctorId; }
    public Long getOperatorAccountId() { return operatorAccountId; }
    public String getOperatorName() { return operatorName; }
    public Long getCompletedByAccountId() { return completedByAccountId; }
    public String getCompletedByName() { return completedByName; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public Long getDuration() {
        return completedAt == null ? null : Math.max(0, java.time.Duration.between(usedAt, completedAt).toMinutes());
    }
}
