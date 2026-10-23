package com.cloudbrain.medicalrecord.dto;

public record MedicalRecordGenerateRequest(
        Long consultationId,
        String transcriptSegments
) {
}
