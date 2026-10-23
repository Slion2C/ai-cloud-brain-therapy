package com.cloudbrain.pharmacy.dto;

import java.time.LocalDateTime;

public record PharmacyBatchAdjustResponse(
        Long batchId,
        Integer beforeMinUnitQuantity,
        Integer afterMinUnitQuantity,
        Long transactionId,
        String transactionType,
        LocalDateTime updatedAt
) {
}
