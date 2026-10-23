package com.cloudbrain.pharmacy.dto;

import java.time.LocalDateTime;
import java.util.List;

public record PharmacyBatchReturnResponse(
        Long prescriptionId,
        String prescriptionStatus,
        List<Long> transactionIds,
        List<Item> items,
        LocalDateTime returnedAt
) {
    public record Item(
            Long drugId,
            String drugName,
            Long batchId,
            String batchNo,
            Integer returnedMinUnitQuantity,
            Integer leftMinUnitQuantity
    ) {
    }
}
