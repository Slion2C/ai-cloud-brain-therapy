package com.cloudbrain.pharmacy.dto;

import java.time.LocalDateTime;

public record PharmacyBatchStatusResponse(
        Long batchId,
        Boolean enabled,
        LocalDateTime updatedAt
) {
}
