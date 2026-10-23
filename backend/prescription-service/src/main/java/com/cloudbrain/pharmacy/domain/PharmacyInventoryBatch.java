package com.cloudbrain.pharmacy.domain;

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
@Table(name = "pharmacy_inventory_batch")
public class PharmacyInventoryBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inventory_id", nullable = false)
    private PharmacyInventory inventory;

    @Column(nullable = false, length = 128)
    private String batchNo;

    @Column(length = 128)
    private String manufacturer;

    private LocalDate productionDate;
    private LocalDate expireDate;

    @Column(nullable = false, length = 32)
    private String packageUnit = "盒";

    @Column(nullable = false, length = 32)
    private String minUnit = "粒";

    @Column(nullable = false)
    private Integer conversionRate = 1;

    @Column(nullable = false)
    private Integer packageQuantity = 0;

    @Column(nullable = false)
    private Integer minUnitQuantity = 0;

    @Column(nullable = false)
    private Integer lockedMinUnitQuantity = 0;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(length = 128)
    private String location;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    protected PharmacyInventoryBatch() {
    }

    public PharmacyInventoryBatch(PharmacyInventory inventory,
                                  String batchNo,
                                  String manufacturer,
                                  LocalDate productionDate,
                                  LocalDate expireDate,
                                  String packageUnit,
                                  String minUnit,
                                  Integer conversionRate,
                                  Integer packageQuantity,
                                  String location,
                                  Boolean enabled) {
        this.inventory = inventory;
        updateBasicInfo(batchNo, manufacturer, productionDate, expireDate, packageUnit, minUnit,
                conversionRate, packageQuantity, location, enabled);
    }

    public void updateBasicInfo(String batchNo,
                                String manufacturer,
                                LocalDate productionDate,
                                LocalDate expireDate,
                                String packageUnit,
                                String minUnit,
                                Integer conversionRate,
                                Integer packageQuantity,
                                String location,
                                Boolean enabled) {
        this.batchNo = trim(batchNo);
        this.manufacturer = trim(manufacturer);
        this.productionDate = productionDate;
        this.expireDate = expireDate;
        this.packageUnit = blankToDefault(packageUnit, "盒");
        this.minUnit = blankToDefault(minUnit, "粒");
        this.conversionRate = conversionRate == null ? 1 : conversionRate;
        this.packageQuantity = packageQuantity == null ? 0 : packageQuantity;
        this.minUnitQuantity = this.packageQuantity * this.conversionRate;
        this.location = trim(location);
        if (enabled != null) {
            this.enabled = enabled;
        }
        this.updatedAt = LocalDateTime.now();
    }

    public int availableMinUnitQuantity() {
        return Math.max(0, minUnitQuantity - lockedMinUnitQuantity);
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled == null ? this.enabled : enabled;
        this.updatedAt = LocalDateTime.now();
    }

    public void setMinUnitQuantity(Integer minUnitQuantity) {
        this.minUnitQuantity = Math.max(0, minUnitQuantity == null ? 0 : minUnitQuantity);
        this.packageQuantity = conversionRate == null || conversionRate <= 0 ? this.minUnitQuantity : this.minUnitQuantity / conversionRate;
        this.updatedAt = LocalDateTime.now();
    }

    public void increase(int minUnitQuantity) {
        setMinUnitQuantity(this.minUnitQuantity + minUnitQuantity);
    }

    public void decrease(int minUnitQuantity) {
        setMinUnitQuantity(this.minUnitQuantity - minUnitQuantity);
    }

    public String expireStatus(LocalDate today) {
        if (expireDate == null) {
            return "NORMAL";
        }
        LocalDate base = today == null ? LocalDate.now() : today;
        if (expireDate.isBefore(base)) {
            return "EXPIRED";
        }
        if (!expireDate.isAfter(base.plusDays(30))) {
            return "NEAR_EXPIRE";
        }
        return "NORMAL";
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static String blankToDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    public Long getId() { return id; }
    public PharmacyInventory getInventory() { return inventory; }
    public String getBatchNo() { return batchNo; }
    public String getManufacturer() { return manufacturer; }
    public LocalDate getProductionDate() { return productionDate; }
    public LocalDate getExpireDate() { return expireDate; }
    public String getPackageUnit() { return packageUnit; }
    public String getMinUnit() { return minUnit; }
    public Integer getConversionRate() { return conversionRate; }
    public Integer getPackageQuantity() { return packageQuantity; }
    public Integer getMinUnitQuantity() { return minUnitQuantity; }
    public Integer getLockedMinUnitQuantity() { return lockedMinUnitQuantity; }
    public Boolean getEnabled() { return enabled; }
    public String getLocation() { return location; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
