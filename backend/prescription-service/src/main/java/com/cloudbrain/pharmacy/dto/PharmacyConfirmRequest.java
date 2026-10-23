package com.cloudbrain.pharmacy.dto;

import java.util.List;

public record PharmacyConfirmRequest(
        Long prescriptionId,
        String reason,
        String allocationMode,
        List<ItemRequest> items,
        String remark,
        String returnMode,
        Long reviewSnapshotId,
        Boolean reviewAcknowledged,
        String reviewNote
) {
    public record ItemRequest(
            Long prescriptionItemId,
            Long drugId,
            Integer quantity,
            String unit,
            List<BatchAllocation> batchAllocations,
            List<BatchReturn> batchReturns
    ) {
    }

    public record BatchAllocation(
            Long batchId,
            Integer quantity,
            String unit
    ) {
    }

    public record BatchReturn(
            Long batchId,
            Integer quantity,
            String unit
    ) {
    }
}
