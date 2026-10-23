package com.cloudbrain.pharmacy.dto;

import java.time.LocalDate;

public record PharmacyBatchSaveRequest(
        Long batchId,
        Long drugId,
        String batchNo,
        String manufacturer,
        LocalDate productionDate,
        LocalDate expireDate,
        String packageUnit,
        String minUnit,
        Integer conversionRate,
        Integer packageQuantity,
        String location,
        Boolean enabled,
        String remark
) {
}
