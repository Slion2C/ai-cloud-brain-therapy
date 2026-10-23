package com.cloudbrain.clinicalai.dto;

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
    /** A citation entry: title, source, version, scene and reviewStatus (the knowledge ledger state). */
    public static Map<String, String> source(String title, String source, String version, String scene, String reviewStatus) {
        return Map.of("title", blank(title), "source", blank(source), "version", blank(version), "scene", blank(scene),
                "reviewStatus", reviewStatus == null || reviewStatus.isBlank() ? "UNREVIEWED" : reviewStatus);
    }
    private static String blank(String v) { return v == null ? "" : v.trim(); }
}
