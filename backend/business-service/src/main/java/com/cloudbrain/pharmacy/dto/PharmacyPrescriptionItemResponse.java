package com.cloudbrain.pharmacy.dto;

import com.cloudbrain.prescription.domain.PrescriptionItem;

public record PharmacyPrescriptionItemResponse(
        Long itemId,
        String drugName,
        String specification,
        String dosage,
        String frequency,
        String usageMethod,
        String quantity,
        String notes,
        Integer stockQuantity,
        Boolean stockEnough
) {
    public static PharmacyPrescriptionItemResponse of(PrescriptionItem item) {
        return new PharmacyPrescriptionItemResponse(
                item.getId(),
                item.getDrugName(),
                item.getSpecification(),
                item.getDosage(),
                item.getFrequency(),
                item.getUsageMethod(),
                item.getQuantity(),
                item.getNotes(),
                null,
                null
        );
    }

    public PharmacyPrescriptionItemResponse withStock(Integer stockQuantity, Boolean stockEnough) {
        return new PharmacyPrescriptionItemResponse(
                itemId,
                drugName,
                specification,
                dosage,
                frequency,
                usageMethod,
                quantity,
                notes,
                stockQuantity,
                stockEnough
        );
    }
}
