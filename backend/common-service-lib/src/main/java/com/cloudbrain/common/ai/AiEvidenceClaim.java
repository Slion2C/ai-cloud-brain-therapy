package com.cloudbrain.common.ai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * A claim-to-evidence edge emitted by an AI workflow.
 *
 * <p>The object deliberately uses strings for the wire values. This keeps the
 * contract forward compatible with services that introduce a new claim type
 * without forcing every consumer to upgrade in lockstep. The gate validates
 * the values before they can be treated as supported evidence. Scope values
 * are deliberately semantic or opaque references (for example,
 * {@code CURRENT_ENCOUNTER}); callers must never put patient, registration,
 * order, account, or database IDs in {@code patientScope} or
 * {@code orderScope}.</p>
 */
public record AiEvidenceClaim(
        String claimId,
        String claimType,
        String claimText,
        String sourceId,
        String sourceVersion,
        String reviewStatus,
        String patientScope,
        String orderScope,
        String observedAt,
        String unit,
        String supportStatus,
        String conflictType
) {
    /**
     * Creates a stable, non-semantic reference for an internal identifier.
     * Evidence objects may cross a role/API boundary, so raw database IDs must
     * never be used as claim or trace identifiers.
     */
    public static String opaqueReference(String namespace, Object internalValue) {
        String safeNamespace = namespace == null || namespace.isBlank() ? "ref" : namespace.trim();
        String input = "cloudbrain-aic:" + safeNamespace + ":" + String.valueOf(internalValue);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) hex.append(String.format("%02x", value));
            return safeNamespace + "-" + hex;
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required for evidence references", impossible);
        }
    }

    public AiEvidenceClaim {
        claimId = text(claimId);
        claimType = text(claimType);
        claimText = text(claimText);
        sourceId = text(sourceId);
        sourceVersion = text(sourceVersion);
        reviewStatus = defaultText(reviewStatus, "UNREVIEWED");
        patientScope = text(patientScope);
        orderScope = text(orderScope);
        observedAt = text(observedAt);
        unit = text(unit);
        supportStatus = defaultText(supportStatus, "UNKNOWN");
        conflictType = defaultText(conflictType, "NONE");
    }

    private static String text(String value) {
        return value == null ? null : value.trim();
    }

    private static String defaultText(String value, String fallback) {
        String normalized = text(value);
        return normalized == null || normalized.isBlank() ? fallback : normalized;
    }

    public boolean reviewed() {
        return "REVIEWED".equalsIgnoreCase(reviewStatus)
                || "VALIDATED".equalsIgnoreCase(reviewStatus)
                || "SYSTEM_VALIDATED".equalsIgnoreCase(reviewStatus);
    }

    public boolean supported() {
        // SUPPORTED was used by the first prototype for both RAG citations and
        // facts. Treat it as unknown now: callers must state why a claim is
        // supported so a generated conclusion cannot inherit support merely
        // from having a citation edge.
        return "DIRECTLY_SUPPORTED".equalsIgnoreCase(supportStatus)
                || "DIRECT_FACT".equalsIgnoreCase(supportStatus)
                || "RULE_SUPPORTED".equalsIgnoreCase(supportStatus);
    }

    public boolean conflicted() {
        return conflictType != null && !conflictType.isBlank()
                && !"NONE".equalsIgnoreCase(conflictType)
                && !"NO_CONFLICT".equalsIgnoreCase(conflictType);
    }
}
