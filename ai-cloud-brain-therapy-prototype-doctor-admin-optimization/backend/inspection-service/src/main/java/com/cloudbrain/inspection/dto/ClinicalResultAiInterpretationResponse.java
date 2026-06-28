package com.cloudbrain.inspection.dto;

public record ClinicalResultAiInterpretationResponse(
        String aiInterpretation,
        boolean modelUsed,
        boolean mockUsed
) {
}
