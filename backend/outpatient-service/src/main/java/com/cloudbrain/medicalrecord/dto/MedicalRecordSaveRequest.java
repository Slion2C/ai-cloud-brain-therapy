package com.cloudbrain.medicalrecord.dto;

public record MedicalRecordSaveRequest(
        Long consultationId,
        String chiefComplaint,
        String presentIllness,
        String pastHistory,
        String physicalExam,
        String diagnosis,
        String treatmentAdvice,
        Boolean aiGenerated,
        String diagnosisCode,
        String diagnosisCodeSystem
) {
    /** Without a structured diagnosis code (older clients). */
    public MedicalRecordSaveRequest(Long consultationId, String chiefComplaint, String presentIllness, String pastHistory,
                                    String physicalExam, String diagnosis, String treatmentAdvice, Boolean aiGenerated) {
        this(consultationId, chiefComplaint, presentIllness, pastHistory, physicalExam, diagnosis, treatmentAdvice, aiGenerated, null, null);
    }
}
