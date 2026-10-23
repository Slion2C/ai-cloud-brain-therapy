package com.cloudbrain.clinicalai.dto;

public record ClinicalResultAiInterpretationRequest(
        Long orderId,
        String summary,
        String resultSummary,
        String abnormalFlags,
        String doctorInterpretation
) {
    public String normalizedSummary() {
        return summary != null ? summary : resultSummary;
    }
}
