package com.cloudbrain.medicalrecord.dto;

public record InternalMedicalRecordStatus(
        Long registrationId,
        boolean hasMedicalRecord,
        Long currentMedicalRecordId
) {
}
