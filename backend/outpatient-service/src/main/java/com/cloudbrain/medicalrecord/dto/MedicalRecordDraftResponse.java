package com.cloudbrain.medicalrecord.dto;

public record MedicalRecordDraftResponse(
        Long consultationId,
        Long registrationId,
        Long patientId,
        String patientName,
        Integer age,
        String gender,
        String chiefComplaint,
        String presentIllness,
        String pastHistory,
        String physicalExam,
        String diagnosis,
        String treatmentAdvice,
        boolean modelUsed,
        boolean mockUsed
) {
}
