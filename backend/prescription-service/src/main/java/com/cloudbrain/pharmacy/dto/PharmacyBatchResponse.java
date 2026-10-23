package com.cloudbrain.pharmacy.dto;

import com.cloudbrain.pharmacy.domain.PharmacyInventoryBatch;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record PharmacyBatchResponse(
        Long batchId,
        Long drugId,
        String drugName,
        String specification,
        String batchNo,
        String manufacturer,
        LocalDate productionDate,
        LocalDate expireDate,
        String packageUnit,
        String minUnit,
        Integer conversionRate,
        Integer packageQuantity,
        Integer minUnitQuantity,
        Integer lockedMinUnitQuantity,
        Boolean enabled,
        String expireStatus,
        String location,
        LocalDateTime updatedAt
) {
    public static PharmacyBatchResponse of(PharmacyInventoryBatch batch) {
        return new PharmacyBatchResponse(
                batch.getId(),
                batch.getInventory().getId(),
                batch.getInventory().getDrugName(),
                batch.getInventory().getSpecification(),
                batch.getBatchNo(),
                batch.getManufacturer(),
                batch.getProductionDate(),
                batch.getExpireDate(),
                batch.getPackageUnit(),
                batch.getMinUnit(),
                batch.getConversionRate(),
                batch.getPackageQuantity(),
                batch.getMinUnitQuantity(),
                batch.getLockedMinUnitQuantity(),
                batch.getEnabled(),
                batch.expireStatus(LocalDate.now()),
                batch.getLocation(),
                batch.getUpdatedAt()
        );
    }
}
