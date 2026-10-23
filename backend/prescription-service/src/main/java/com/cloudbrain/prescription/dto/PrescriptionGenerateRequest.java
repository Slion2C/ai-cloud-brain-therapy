package com.cloudbrain.prescription.dto;

public record PrescriptionGenerateRequest(
        Long registrationId,
        Long patientId,
        String chiefComplaint,
        String presentIllness,
        String initialDiagnosis
) {
}
