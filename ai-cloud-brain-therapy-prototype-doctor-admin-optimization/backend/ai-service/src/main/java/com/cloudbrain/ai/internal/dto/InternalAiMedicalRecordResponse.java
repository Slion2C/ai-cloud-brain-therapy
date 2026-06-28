package com.cloudbrain.ai.internal.dto;

public record InternalAiMedicalRecordResponse(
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
