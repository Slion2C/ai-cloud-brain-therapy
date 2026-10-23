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
@Table(name = "medical_device")
public class MedicalDevice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "device_code", nullable = false, unique = true, length = 64)
    private String deviceCode;

    @Column(name = "device_name", nullable = false, length = 120)
    private String deviceName;

    /** Stable capability group used to match an ordered exam to a real device. */
    @Column(name = "group_code", length = 64)
    private String groupCode;

    @Column(name = "group_name", length = 120)
    private String groupName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private MedicalDeviceCategory category;

    @Column(name = "department_id", nullable = false)
    private Long departmentId;

    @Column(name = "department_name", length = 100)
    private String departmentName;

    @Column(length = 128)
    private String manufacturer;

    @Column(length = 128)
    private String model;

    @Column(length = 200)
    private String location;

    @Column(nullable = false, length = 32)
    private String status = "ENABLED";

    private LocalDate purchaseDate;

    @Column(length = 1000)
    private String remark;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected MedicalDevice() {
    }

    public MedicalDevice(String deviceCode, String deviceName, MedicalDeviceCategory category,
                         Long departmentId, String departmentName, String manufacturer, String model,
                         String location, String status, LocalDate purchaseDate, String remark) {
        update(deviceCode, deviceName, category, departmentId, departmentName, manufacturer, model, location,
                status, purchaseDate, remark);
    }

    public void update(String deviceCode, String deviceName, MedicalDeviceCategory category,
                       Long departmentId, String departmentName, String manufacturer, String model,
                       String location, String status, LocalDate purchaseDate, String remark) {
        this.deviceCode = deviceCode;
        this.deviceName = deviceName;
        this.category = category;
        this.departmentId = departmentId;
        this.departmentName = departmentName;
        this.manufacturer = manufacturer;
        this.model = model;
        this.location = location;
        this.status = status;
        this.purchaseDate = purchaseDate;
        this.remark = remark;
        touch();
    }

    public void setCapabilityGroup(String groupCode, String groupName) {
        this.groupCode = groupCode;
        this.groupName = groupName;
        touch();
    }

    public void setStatus(String status) {
        this.status = status;
        touch();
    }

    private void touch() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getDeviceCode() { return deviceCode; }
    public String getDeviceName() { return deviceName; }
    public String getGroupCode() { return groupCode; }
    public String getGroupName() { return groupName; }
    public MedicalDeviceCategory getCategory() { return category; }
    public Long getDepartmentId() { return departmentId; }
    public String getDepartmentName() { return departmentName; }
    public String getManufacturer() { return manufacturer; }
    public String getModel() { return model; }
    public String getLocation() { return location; }
    public String getStatus() { return status; }
    public LocalDate getPurchaseDate() { return purchaseDate; }
    public String getRemark() { return remark; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
