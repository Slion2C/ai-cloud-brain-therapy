package com.cloudbrain.outpatient.auth;

public record CurrentPatientContext(
        Long patientId,
        String username,
        String name,
        Integer age,
        String gender,
        String phone,
        String allergyHistory,
        String pastHistory,
        String currentMedication
) {
}
