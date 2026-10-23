package com.cloudbrain.prescription.dto;

import com.cloudbrain.prescription.domain.PrescriptionItem;

public record PrescriptionItemResponse(
        Long itemId,
        String drugName,
        String specification,
        String dosage,
        String frequency,
        String usageMethod,
        String quantity,
        String notes
) {
    public static PrescriptionItemResponse of(PrescriptionItem item) {
        return new PrescriptionItemResponse(
                item.getId(),
                item.getDrugName(),
                item.getSpecification(),
                item.getDosage(),
                item.getFrequency(),
                item.getUsageMethod(),
                item.getQuantity(),
                item.getNotes()
        );
    }
}
