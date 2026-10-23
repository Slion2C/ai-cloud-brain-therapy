package com.cloudbrain.ai.internal.dto;

public record InternalAiMedicalRecordRequest(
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
        String initialDiagnosis,
        String note,
        String triageSummary,
        String historicalRecordSummary,
        String clinicalResultSummary,
        String transcriptSegments
) {
}
