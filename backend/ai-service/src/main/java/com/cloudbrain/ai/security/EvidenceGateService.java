package com.cloudbrain.ai.security;

import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.common.ai.AiEvidenceClaim;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

/**
 * Applies one deterministic evidence policy to all AI scenes.
 * The service evaluates provenance and completeness only; it never makes a medical judgement.
 */
@Service
public class EvidenceGateService {

    /**
     * Evaluates the new claim-to-evidence contract. Every claim is checked
     * before the aggregate count based policy is applied, so callers cannot
     * mark a claim supported merely by supplying a positive count.
     */
    public AiEvidenceSummary evaluate(String evidenceMode, Collection<AiEvidenceClaim> claims) {
        return evaluate(evidenceMode, claims, null, null);
    }

    /** Adds non-claim workflow limitations while retaining claim-level validation. */
    public AiEvidenceSummary evaluate(String evidenceMode, Collection<AiEvidenceClaim> claims,
                                      Collection<String> extraReasons) {
        AiEvidenceSummary base = evaluate(evidenceMode, claims, null, null);
        List<String> reasons = new ArrayList<>(base.reasonCodes());
        if (extraReasons != null) extraReasons.stream().filter(java.util.Objects::nonNull)
                .map(String::trim).filter(s -> !s.isBlank()).forEach(reasons::add);
        AiEvidenceSummary gated = evaluate(evidenceMode, base.claimCount(), base.supportedClaimCount(),
                base.validSourceCount(), base.conflict(), reasons);
        // Keep the claim-to-evidence edges when an additional workflow reason
        // (for example an image-quality limitation) changes the aggregate gate.
        // Dropping them here makes the doctor panel lose the exact evidence
        // relationships precisely on the cases that require review.
        return new AiEvidenceSummary(gated.gate(), gated.evidenceMode(), gated.claimCount(),
                gated.supportedClaimCount(), gated.validSourceCount(), gated.conflict(),
                gated.reasonCodes(), gated.traceId(), base.claims());
    }

    /** Same policy with optional expected encounter/order scopes for internal callers. */
    public AiEvidenceSummary evaluate(String evidenceMode, Collection<AiEvidenceClaim> claims,
                                      String expectedPatientScope, String expectedOrderScope) {
        List<AiEvidenceClaim> safeClaims = claims == null ? List.of() : claims.stream()
                .filter(java.util.Objects::nonNull).toList();
        List<String> reasons = new ArrayList<>();
        Set<String> validSources = new HashSet<>();
        Map<String, List<AiEvidenceClaim>> claimsById = new LinkedHashMap<>();
        boolean conflict = false;
        int claimIndex = 0;
        for (AiEvidenceClaim claim : safeClaims) {
            String logicalClaimId = blank(claim.claimId()) ? "__missing_" + claimIndex : claim.claimId();
            claimIndex++;
            claimsById.computeIfAbsent(logicalClaimId, ignored -> new ArrayList<>()).add(claim);
            if (missingClaimIdentity(claim)) reasons.add("CLAIM_INCOMPLETE");
            if (expectedPatientScope != null && !expectedPatientScope.equals(claim.patientScope())) {
                reasons.add("PATIENT_SCOPE_MISMATCH");
                reasons.add("INVALID_SOURCE");
            }
            if (expectedOrderScope != null && !expectedOrderScope.equals(claim.orderScope())) {
                reasons.add("ORDER_SCOPE_MISMATCH");
                reasons.add("INVALID_SOURCE");
            }
            if (claim.conflicted()) {
                conflict = true;
                reasons.add("SOURCE_CONFLICT");
            }
            if (claim.sourceId() == null || claim.sourceId().isBlank()) {
                reasons.add("SOURCE_ID_MISSING");
                reasons.add("INVALID_SOURCE");
            } else if (invalidSourceStatus(claim.reviewStatus())) {
                // A revoked/expired/deleted source is blocked even when an
                // older payload also omitted its version. Check invalidity
                // before completeness so callers cannot downgrade a hard
                // block to a review-only missing-version warning.
                reasons.add("INVALID_SOURCE");
            } else if (claim.sourceVersion() == null || claim.sourceVersion().isBlank()) {
                // A source identifier is not a version. Do not silently turn a
                // document/chunk/attachment ref into a fabricated revision.
                // Missing provenance needs review, but is not the same as a
                // revoked or mismatched source.
                reasons.add("SOURCE_VERSION_MISSING");
            } else if (claim.reviewed()) {
                validSources.add(claim.sourceId() + "@" + claim.sourceVersion());
            } else {
                reasons.add("SOURCE_NOT_MEDICALLY_REVIEWED");
            }
            if (!claim.supported()) reasons.add("UNSUPPORTED_CLAIM");
            validateClaimFields(claim, reasons);
        }
        if (!safeClaims.isEmpty() && validSources.isEmpty()) reasons.add("NO_VERIFIABLE_SOURCE");
        Set<String> supportedClaimIds = new HashSet<>();
        for (Map.Entry<String, List<AiEvidenceClaim>> entry : claimsById.entrySet()) {
            List<AiEvidenceClaim> edges = entry.getValue();
            // A logical claim may have several source edges. It is supported
            // only if every edge is explicit, versioned, reviewed and direct;
            // counting edges here would inflate the claim denominator.
            boolean supported = !edges.isEmpty() && edges.stream().allMatch(c ->
                    c.supported() && c.reviewed() && !c.conflicted()
                            && !blank(c.sourceId()) && !blank(c.sourceVersion()));
            if (supported) supportedClaimIds.add(entry.getKey());
        }
        int supported = supportedClaimIds.size();
        AiEvidenceSummary summary = evaluate(evidenceMode, claimsById.size(), supported, validSources.size(), conflict, reasons);
        return new AiEvidenceSummary(summary.gate(), summary.evidenceMode(), summary.claimCount(),
                summary.supportedClaimCount(), summary.validSourceCount(), summary.conflict(),
                summary.reasonCodes(), summary.traceId(), safeClaims);
    }

    public AiEvidenceSummary evaluate(String evidenceMode,
                                      int claimCount,
                                      Integer supportedClaimCount,
                                      int validSourceCount,
                                      boolean conflict,
                                      Collection<String> reasons) {
        int safeClaims = Math.max(0, claimCount);
        int safeSources = Math.max(0, validSourceCount);
        List<String> codes = new ArrayList<>();
        if (reasons != null) {
            reasons.stream().filter(reason -> reason != null && !reason.isBlank())
                    .map(String::trim).distinct().forEach(codes::add);
        }
        if (conflict && !codes.contains("SOURCE_CONFLICT")) codes.add("SOURCE_CONFLICT");
        if (safeClaims > 0 && safeSources == 0) codes.add("NO_VERIFIABLE_SOURCE");
        if (evidenceMode != null && !isKnownMode(evidenceMode)) codes.add("INVALID_EVIDENCE_MODE");
        Integer safeSupported = supportedClaimCount == null
                ? null
                : Math.max(0, Math.min(safeClaims, supportedClaimCount));
        if (supportedClaimCount != null && !supportedClaimCount.equals(safeSupported)) codes.add("INVALID_CLAIM_COUNT");
        if (safeSupported != null && safeSupported < safeClaims) codes.add("UNSUPPORTED_CLAIM");

        String gate;
        if (codes.contains("BLOCKED") || codes.contains("INVALID_SOURCE")) {
            gate = AiEvidenceSummary.BLOCKED;
        } else if (!codes.isEmpty()) {
            gate = AiEvidenceSummary.REVIEW_REQUIRED;
        } else {
            gate = AiEvidenceSummary.READY_FOR_REVIEW;
        }
        return new AiEvidenceSummary(gate, normalizeMode(evidenceMode), safeClaims, safeSupported,
                safeSources, conflict, List.copyOf(codes), UUID.randomUUID().toString());
    }

    public AiEvidenceSummary noEvidence(String evidenceMode, String... reasons) {
        return evaluate(evidenceMode, 0, null, 0, false, reasons == null ? List.of() : List.of(reasons));
    }

    private String normalizeMode(String evidenceMode) {
        if (evidenceMode == null || evidenceMode.isBlank()) return "NONE";
        String mode = evidenceMode.trim().toUpperCase(java.util.Locale.ROOT);
        return switch (mode) {
            case "RULE", "RAG", "VISION", "MIXED", "NONE" -> mode;
            default -> "NONE";
        };
    }

    private boolean isKnownMode(String evidenceMode) {
        String mode = evidenceMode.trim().toUpperCase(java.util.Locale.ROOT);
        return Set.of("RULE", "RAG", "VISION", "MIXED", "NONE").contains(mode);
    }

    private boolean missingClaimIdentity(AiEvidenceClaim claim) {
        // A scope is optional for knowledge-only claims; patient/order scopes
        // are validated when a caller supplies an expected scope above.
        return blank(claim.claimId()) || blank(claim.claimType()) || blank(claim.claimText())
                || blank(claim.supportStatus());
    }

    private void validateClaimFields(AiEvidenceClaim claim, List<String> reasons) {
        if (blank(claim.patientScope())) reasons.add("PATIENT_SCOPE_MISSING");
        if (needsOrderScope(claim) && blank(claim.orderScope())) reasons.add("ORDER_SCOPE_MISSING");
        if (!blank(claim.observedAt()) && !validObservedAt(claim.observedAt())) {
            reasons.add("OBSERVED_AT_INVALID");
        }
        if (needsUnit(claim) && blank(claim.unit())) reasons.add("UNIT_MISSING");
        if (!Set.of("NONE", "NO_CONFLICT", "CROSS_MODAL_CONFLICT", "TEMPORAL_CONFLICT",
                "UNIT_CONFLICT", "SOURCE_CONFLICT").contains(normalize(claim.conflictType()))) {
            reasons.add("CONFLICT_TYPE_INVALID");
        }
    }

    private boolean needsOrderScope(AiEvidenceClaim claim) {
        String type = normalize(claim.claimType());
        return type.contains("LAB") || type.contains("EXAM") || type.contains("IMAGING")
                || type.contains("PRESCRIPTION") || type.contains("ORDER") || type.contains("MEDICAL_RECORD");
    }

    private boolean needsUnit(AiEvidenceClaim claim) {
        String type = normalize(claim.claimType());
        return type.contains("LAB_RESULT") || type.contains("MEASUREMENT");
    }

    private boolean validObservedAt(String value) {
        String text = value.trim();
        try { Instant.parse(text); return true; } catch (DateTimeParseException ignored) { }
        try { OffsetDateTime.parse(text); return true; } catch (DateTimeParseException ignored) { }
        try { LocalDateTime.parse(text); return true; } catch (DateTimeParseException ignored) { }
        try { LocalDate.parse(text); return true; } catch (DateTimeParseException ignored) { return false; }
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private boolean invalidSourceStatus(String status) {
        if (status == null) return false;
        return Set.of("REVOKED", "EXPIRED", "INVALID", "DELETED", "WITHDRAWN")
                .contains(status.trim().toUpperCase(java.util.Locale.ROOT));
    }
}
