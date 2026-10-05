package com.cloudbrain.common.ai;

import java.util.List;

/**
 * Sanitised, cross-service summary of the evidence gate applied to an AI result.
 * It intentionally contains no patient text, image data, prompt, or model output.
 */
public record AiEvidenceSummary(
        String gate,
        String evidenceMode,
        int claimCount,
        Integer supportedClaimCount,
        int validSourceCount,
        boolean conflict,
        List<String> reasonCodes,
        String traceId
) {
    public static final String READY_FOR_REVIEW = "READY_FOR_REVIEW";
    public static final String REVIEW_REQUIRED = "REVIEW_REQUIRED";
    public static final String BLOCKED = "BLOCKED";

    public AiEvidenceSummary {
        reasonCodes = reasonCodes == null ? List.of() : List.copyOf(reasonCodes);
        gate = gate == null || gate.isBlank() ? REVIEW_REQUIRED : gate;
        evidenceMode = evidenceMode == null || evidenceMode.isBlank() ? "NONE" : evidenceMode;
    }

    public boolean requiresReview() {
        return REVIEW_REQUIRED.equals(gate) || BLOCKED.equals(gate);
    }
}
