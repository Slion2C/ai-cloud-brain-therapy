package com.cloudbrain.pharmacy.dto;

public record PharmacyBatchStatusRequest(
        Long batchId,
        Boolean enabled,
        String remark
) {
}
