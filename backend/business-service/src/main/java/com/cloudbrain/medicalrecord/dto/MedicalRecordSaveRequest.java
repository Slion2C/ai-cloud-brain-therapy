package com.cloudbrain.medicalrecord.dto;

public record MedicalRecordSaveRequest(
        Long consultationId,
        String chiefComplaint,
        String presentIllness,
        String pastHistory,
        String physicalExam,
        String diagnosis,
        String treatmentAdvice,
        Boolean aiGenerated
) {
}
