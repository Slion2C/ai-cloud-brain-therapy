package com.cloudbrain.pharmacy.dto;

import com.cloudbrain.pharmacy.domain.PharmacyInventory;

import java.time.LocalDateTime;

public record PharmacyInventoryResponse(
        Long inventoryId,
        String drugName,
        String specification,
        Integer stockQuantity,
        Integer warningThreshold,
        String stockStatus,
        Boolean enabled,
        LocalDateTime updatedAt
) {
    public static PharmacyInventoryResponse of(PharmacyInventory inventory) {
        return new PharmacyInventoryResponse(
                inventory.getId(),
                inventory.getDrugName(),
                inventory.getSpecification(),
                inventory.getStockQuantity(),
                inventory.getWarningThreshold(),
                stockStatus(inventory),
                inventory.getEnabled(),
                inventory.getUpdatedAt()
        );
    }

    private static String stockStatus(PharmacyInventory inventory) {
        if (inventory.getStockQuantity() <= inventory.getWarningThreshold()) {
            return "LOW";
        }
        if (inventory.getStockQuantity() <= inventory.getWarningThreshold() * 3) {
            return "WARNING";
        }
        return "NORMAL";
    }
}
