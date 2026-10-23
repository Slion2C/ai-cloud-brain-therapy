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

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "medical_device_maintenance")
public class MedicalDeviceMaintenance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "device_id", nullable = false)
    private MedicalDevice device;

    @Column(name = "maintenance_type", nullable = false, length = 64)
    private String maintenanceType;

    @Column(length = 1000)
    private String description;

    @Column(length = 1000)
    private String result;

    @Column(name = "operator_name", length = 100)
    private String operatorName;

    @Column(name = "maintenance_time", nullable = false)
    private LocalDateTime maintenanceTime;

    private LocalDate nextMaintenanceDate;

    @Column(length = 1000)
    private String remark;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected MedicalDeviceMaintenance() {
    }

    public MedicalDeviceMaintenance(MedicalDevice device, String maintenanceType, String description, String result,
                                    String operatorName, LocalDateTime maintenanceTime,
                                    LocalDate nextMaintenanceDate, String remark) {
        this.device = device;
        this.maintenanceType = maintenanceType;
        this.description = description;
        this.result = result;
        this.operatorName = operatorName;
        this.maintenanceTime = maintenanceTime;
        this.nextMaintenanceDate = nextMaintenanceDate;
        this.remark = remark;
    }

    public Long getId() { return id; }
    public MedicalDevice getDevice() { return device; }
    public String getMaintenanceType() { return maintenanceType; }
    public String getDescription() { return description; }
    public String getResult() { return result; }
    public String getOperatorName() { return operatorName; }
    public LocalDateTime getMaintenanceTime() { return maintenanceTime; }
    public LocalDate getNextMaintenanceDate() { return nextMaintenanceDate; }
    public String getRemark() { return remark; }
}
