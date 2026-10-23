package com.cloudbrain.doctor.dto;

public record DoctorLoginResponse(
        String token,
        String tokenType,
        long expiresIn,
        DoctorAccountResponse doctor
) {
}
