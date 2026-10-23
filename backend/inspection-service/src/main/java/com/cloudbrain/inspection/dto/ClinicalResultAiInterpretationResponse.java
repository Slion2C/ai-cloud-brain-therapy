package com.cloudbrain.inspection.dto;

import com.cloudbrain.common.ai.AiEvidenceSummary;
import java.util.List;
import java.util.Map;

public record ClinicalResultAiInterpretationResponse(
        String aiInterpretation,
        boolean modelUsed,
        boolean mockUsed,
        List<Map<String, String>> sources,
        AiEvidenceSummary evidenceSummary
) {
    public ClinicalResultAiInterpretationResponse(String aiInterpretation, boolean modelUsed, boolean mockUsed,
                                                  List<Map<String, String>> sources) {
        this(aiInterpretation, modelUsed, mockUsed, sources, null);
    }
}
