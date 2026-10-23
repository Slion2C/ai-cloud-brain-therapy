package com.cloudbrain.registration.dto;

public record DoctorPatientQueueResponse(
        Long registrationId,
        Long patientId,
        String patientName,
        Integer age,
        String gender,
        String chiefComplaint,
        String riskLevel,
        String queueNo,
        String status,
        String statusLabel,
        Long triageId
) {
}
