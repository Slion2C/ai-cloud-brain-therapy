package com.cloudbrain.pharmacy.dto;

import java.time.LocalDateTime;
import java.util.List;

public record PharmacyBatchDispenseResponse(
        Long prescriptionId,
        String prescriptionStatus,
        List<Long> transactionIds,
        List<Item> items,
        LocalDateTime dispensedAt
) {
    public record Item(
            Long drugId,
            String drugName,
            Long batchId,
            String batchNo,
            Integer deductedMinUnitQuantity,
            Integer leftMinUnitQuantity
    ) {
    }
}
