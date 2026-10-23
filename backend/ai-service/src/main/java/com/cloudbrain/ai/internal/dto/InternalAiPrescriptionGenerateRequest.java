package com.cloudbrain.ai.internal.dto;

import java.util.List;

public record InternalAiPrescriptionGenerateRequest(
        Long registrationId,
        Long patientId,
        String patientName,
        Integer age,
        String gender,
        String chiefComplaint,
        String presentIllness,
        String pastHistory,
        String allergyHistory,
        String currentMedication,
        String initialDiagnosis,
        List<AvailableDrug> inventory
) {
    public record AvailableDrug(String drugName, String specification, Integer stockQuantity) {
    }
}
