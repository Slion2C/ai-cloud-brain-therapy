package com.cloudbrain.pharmacy.dto;

import java.util.List;

public record PharmacyBatchListResponse(
        Long total,
        List<PharmacyBatchResponse> items
) {
}
