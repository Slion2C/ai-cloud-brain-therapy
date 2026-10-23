package com.cloudbrain.ai.internal.dto;

public record InternalAiHealthAdviceRequest(
        String chiefComplaint,
        String diagnosis,
        String treatmentAdvice,
        String prescriptionDiagnosis,
        String prescriptionReviewSuggestion,
        String examItem,
        String examSummary,
        String abnormalFlags,
        String doctorInterpretation,
        String aiInterpretation
) {
}
