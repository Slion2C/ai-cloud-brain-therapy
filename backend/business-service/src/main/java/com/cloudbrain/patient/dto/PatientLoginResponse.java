package com.cloudbrain.patient.dto;

public record PatientLoginResponse(
        String token,
        String tokenType,
        Long expiresIn,
        PatientProfile patient
) {
}
