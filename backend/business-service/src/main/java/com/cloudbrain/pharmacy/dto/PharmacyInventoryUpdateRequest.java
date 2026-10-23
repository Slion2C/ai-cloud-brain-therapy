package com.cloudbrain.pharmacy.dto;

public record PharmacyInventoryUpdateRequest(
        Long inventoryId,
        Integer stockQuantity,
        Integer warningThreshold,
        String remark
) {
}
