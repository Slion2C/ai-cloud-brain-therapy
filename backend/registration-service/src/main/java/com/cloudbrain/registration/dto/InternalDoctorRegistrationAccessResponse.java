package com.cloudbrain.registration.dto;

public record InternalDoctorRegistrationAccessResponse(
        Long doctorAccountId,
        Long linkedDoctorId,
        Long registrationId,
        Long patientId,
        String status,
        boolean allowed,
        String reason
) {
}
