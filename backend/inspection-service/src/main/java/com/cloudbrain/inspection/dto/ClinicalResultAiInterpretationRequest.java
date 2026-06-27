package com.cloudbrain.inspection.dto;

public record ClinicalResultAiInterpretationRequest(
        Long orderId,
        String summary,
        String resultSummary,
        String abnormalFlags,
        String doctorInterpretation,
        String aiInterpretation,
        String remark
) {
    public String normalizedSummary() {
        if (summary != null && !summary.isBlank()) {
            return summary;
        }
        return resultSummary;
    }
}
