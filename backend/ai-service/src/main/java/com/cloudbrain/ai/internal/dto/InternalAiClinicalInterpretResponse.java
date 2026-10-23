package com.cloudbrain.ai.internal.dto;

import java.util.List;
import java.util.Map;

public record InternalAiClinicalInterpretResponse(
        String aiInterpretation,
        boolean modelUsed,
        boolean mockUsed,
        List<Map<String, String>> sources
) {
}
