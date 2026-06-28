package com.cloudbrain.clinicalai.dto;

public record ClinicalResultAiInterpretationResponse(
        String aiInterpretation,
        boolean modelUsed,
        boolean mockUsed
) {
}
