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
        String traceId,
        List<AiEvidenceClaim> claims
) {
    public static final String READY_FOR_REVIEW = "READY_FOR_REVIEW";
    public static final String REVIEW_REQUIRED = "REVIEW_REQUIRED";
    public static final String BLOCKED = "BLOCKED";

    /** Compatibility constructor for services that have not emitted claim edges yet. */
    public AiEvidenceSummary(String gate, String evidenceMode, int claimCount, Integer supportedClaimCount,
                             int validSourceCount, boolean conflict, List<String> reasonCodes, String traceId) {
        this(gate, evidenceMode, claimCount, supportedClaimCount, validSourceCount, conflict, reasonCodes, traceId, List.of());
    }

    public AiEvidenceSummary {
        reasonCodes = reasonCodes == null ? List.of() : reasonCodes.stream()
                .filter(code -> code != null && !code.isBlank())
                .map(String::trim).distinct().toList();
        gate = gate == null || gate.isBlank() ? REVIEW_REQUIRED : gate;
        evidenceMode = evidenceMode == null || evidenceMode.isBlank() ? "NONE" : evidenceMode;
        claims = claims == null ? List.of() : claims.stream().filter(java.util.Objects::nonNull).toList();
    }

    public boolean requiresReview() {
        return REVIEW_REQUIRED.equals(gate) || BLOCKED.equals(gate);
    }

    /**
     * Removes clinical claim text and encounter fields before audit persistence.
     * Doctor-facing responses retain the full claims; only logs/traces use this
     * projection so an AI prompt cannot be reconstructed from the audit row.
     */
    public AiEvidenceSummary metadataOnly() {
        List<AiEvidenceClaim> metadataClaims = claims.stream().map(claim -> new AiEvidenceClaim(
                claim.claimId(), claim.claimType(), null, claim.sourceId(), claim.sourceVersion(),
                claim.reviewStatus(), null, null, null, null, claim.supportStatus(), claim.conflictType()
        )).toList();
        return new AiEvidenceSummary(gate, evidenceMode, claimCount, supportedClaimCount,
                validSourceCount, conflict, reasonCodes, traceId, metadataClaims);
    }
}
