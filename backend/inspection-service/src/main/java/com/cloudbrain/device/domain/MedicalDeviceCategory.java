package com.cloudbrain.device.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "medical_device_category")
public class MedicalDeviceCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "category_code", nullable = false, unique = true, length = 64)
    private String categoryCode;

    @Column(name = "category_name", nullable = false, unique = true, length = 100)
    private String categoryName;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(length = 500)
    private String remark;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected MedicalDeviceCategory() {
    }

    public MedicalDeviceCategory(String categoryCode, String categoryName, Boolean enabled, String remark) {
        update(categoryCode, categoryName, enabled, remark);
    }

    public void update(String categoryCode, String categoryName, Boolean enabled, String remark) {
        this.categoryCode = categoryCode;
        this.categoryName = categoryName;
        if (enabled != null) {
            this.enabled = enabled;
        }
        this.remark = remark;
        touch();
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
        touch();
    }

    private void touch() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getCategoryCode() { return categoryCode; }
    public String getCategoryName() { return categoryName; }
    public Boolean getEnabled() { return enabled; }
    public String getRemark() { return remark; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
