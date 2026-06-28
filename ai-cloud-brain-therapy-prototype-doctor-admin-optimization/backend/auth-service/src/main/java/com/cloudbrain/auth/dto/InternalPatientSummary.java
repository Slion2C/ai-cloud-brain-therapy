package com.cloudbrain.auth.dto;

import com.cloudbrain.patient.domain.Patient;

public record InternalPatientSummary(
        Long patientId,
        String username,
        String name,
        String phone,
        Integer age,
        String gender,
        String allergyHistory,
        String pastHistory,
        String currentMedication,
        Boolean enabled
) {
    public static InternalPatientSummary from(Patient patient) {
        return new InternalPatientSummary(
                patient.getId(),
                patient.getUsername(),
                patient.getName(),
                patient.getPhone(),
                patient.getAge(),
                patient.getGender(),
                patient.getAllergyHistory(),
                patient.getPastHistory(),
                patient.getCurrentMedication(),
                patient.getEnabled()
        );
    }
}
