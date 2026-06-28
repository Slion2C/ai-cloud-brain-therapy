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

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected MedicalDeviceUsageRecord() {
    }

    public Long getId() { return id; }
    public MedicalDevice getDevice() { return device; }
    public Long getExamOrderId() { return examOrderId; }
    public String getExamOrderNo() { return examOrderNo; }
    public String getPatientName() { return patientName; }
    public String getDoctorName() { return doctorName; }
    public LocalDateTime getUsedAt() { return usedAt; }
    public String getResultStatus() { return resultStatus; }
}
