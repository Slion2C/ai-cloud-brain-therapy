package com.cloudbrain.inspection.dto;

import java.util.List;
import java.util.Map;

public record ClinicalResultAiInterpretationResponse(
        String aiInterpretation,
        boolean modelUsed,
        boolean mockUsed,
        List<Map<String, String>> sources
) {
}
