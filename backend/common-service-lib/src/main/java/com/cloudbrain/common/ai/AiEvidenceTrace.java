package com.cloudbrain.common.ai;

import java.util.List;

/**
 * Non clinical audit metadata for one AI operation. It is safe to persist because it
 * contains identifiers and counts only, never prompts, patient text or image bytes.
 */
public record AiEvidenceTrace(
        AiEvidenceSummary summary,
        String modelVersion,
        List<String> ruleHits,
        int sourceCount,
        long latencyMillis,
        String reviewStatus
) {
    public AiEvidenceTrace {
        ruleHits = ruleHits == null ? List.of() : List.copyOf(ruleHits);
        sourceCount = Math.max(0, sourceCount);
        latencyMillis = Math.max(0, latencyMillis);
        reviewStatus = reviewStatus == null || reviewStatus.isBlank() ? "PENDING_REVIEW" : reviewStatus;
    }
}
