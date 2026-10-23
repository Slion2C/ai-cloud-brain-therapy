package com.cloudbrain.patient.dto;

import com.cloudbrain.patient.domain.Patient;

import java.time.LocalDateTime;

public record PatientInfoResponse(
        Long patientId,
        String username,
        String name,
        Integer age,
        String gender,
        String phone,
        String allergyHistory,
        String pastHistory,
        String currentMedication,
        LocalDateTime updatedAt
) {
    public static PatientInfoResponse from(Patient patient) {
        return new PatientInfoResponse(
                patient.getId(),
                patient.getUsername(),
                patient.getName(),
                patient.getAge(),
                patient.getGender(),
                patient.getPhone(),
                patient.getAllergyHistory(),
                patient.getPastHistory(),
                patient.getCurrentMedication(),
                patient.getUpdatedAt()
        );
    }
}
