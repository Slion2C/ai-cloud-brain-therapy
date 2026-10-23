package com.cloudbrain.pharmacy.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "pharmacy_inventory")
public class PharmacyInventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 128)
    private String drugName;

    @Column(nullable = false, length = 128)
    private String specification;

    @Column(nullable = false)
    private Integer stockQuantity;

    @Column(nullable = false)
    private Integer warningThreshold;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected PharmacyInventory() {
    }

    public PharmacyInventory(String drugName, String specification, Integer stockQuantity, Integer warningThreshold) {
        this.drugName = drugName;
        this.specification = specification;
        this.stockQuantity = stockQuantity == null ? 0 : stockQuantity;
        this.warningThreshold = warningThreshold == null ? 10 : warningThreshold;
    }

    public void setStockQuantity(Integer stockQuantity) {
        this.stockQuantity = stockQuantity == null ? 0 : stockQuantity;
        this.updatedAt = LocalDateTime.now();
    }

    public void setWarningThreshold(Integer warningThreshold) {
        this.warningThreshold = warningThreshold == null ? this.warningThreshold : warningThreshold;
        this.updatedAt = LocalDateTime.now();
    }

    public void updateBasicInfo(String drugName, String specification, Integer stockQuantity, Integer warningThreshold) {
        this.drugName = drugName;
        this.specification = specification;
        setStockQuantity(stockQuantity);
        setWarningThreshold(warningThreshold);
        this.updatedAt = LocalDateTime.now();
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled == null ? this.enabled : enabled;
        this.updatedAt = LocalDateTime.now();
    }

    public void decrease(int quantity) {
        this.stockQuantity -= quantity;
        this.updatedAt = LocalDateTime.now();
    }

    public void increase(int quantity) {
        this.stockQuantity += quantity;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getDrugName() { return drugName; }
    public String getSpecification() { return specification; }
    public Integer getStockQuantity() { return stockQuantity; }
    public Integer getWarningThreshold() { return warningThreshold; }
    public Boolean getEnabled() { return enabled; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
