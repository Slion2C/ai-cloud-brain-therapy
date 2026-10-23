package com.cloudbrain.pharmacy.dto;

public record PharmacyBatchAdjustRequest(
        Long batchId,
        String adjustType,
        Integer quantity,
        String unit,
        String reason,
        String operatorName
) {
}
