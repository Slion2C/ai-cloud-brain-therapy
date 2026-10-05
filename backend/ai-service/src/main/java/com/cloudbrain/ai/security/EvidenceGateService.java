package com.cloudbrain.ai.security;

import com.cloudbrain.common.ai.AiEvidenceSummary;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Applies one deterministic evidence policy to all AI scenes.
 * The service evaluates provenance and completeness only; it never makes a medical judgement.
 */
@Service
public class EvidenceGateService {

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
}
