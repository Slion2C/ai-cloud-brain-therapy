package com.cloudbrain.registration.dto;

public record VisitActionsResponse(
        boolean canStartConsultation,
        boolean canEditConsultation,
        boolean canCreateExamOrder,
        boolean canCreateLabOrder,
        boolean canCreatePrescription,
        boolean canConfirmVisit,
        boolean readonly,
        Long currentMedicalRecordId,
        Long currentPrescriptionId
) {
}
