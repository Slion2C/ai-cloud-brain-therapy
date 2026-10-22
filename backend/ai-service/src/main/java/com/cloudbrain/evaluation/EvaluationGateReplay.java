package com.cloudbrain.evaluation;

import com.cloudbrain.common.ai.AiEvidenceClaim;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.ai.security.EvidenceGateService;
import java.util.*;

/** Evaluation-only ablations. Never registered in the business application. */
public final class EvaluationGateReplay {
    private EvaluationGateReplay() {}

    public static Map<String, Object> replay(AiEvidenceSummary production) {
        return replay(production, "CURRENT_PATIENT", "CURRENT_ORDER");
    }

    public static Map<String, Object> replay(AiEvidenceSummary production, String patientScope, String orderScope) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (String method : List.of("none", "source_validity", "source_version", "claim_level")) {
            long start = System.nanoTime();
            List<String> reasons = new ArrayList<>();
            for (AiEvidenceClaim claim : production.claims()) {
                if (!patientScope.equals(claim.patientScope())
                        || (orderScope != null && !orderScope.equals(claim.orderScope()))) {
                    reasons.add("INVALID_SOURCE");
                    reasons.add("SCOPE_ACCESS_DENIED");
                }
                if (!"none".equals(method)) {
                    if (claim.sourceId() == null || claim.sourceId().isBlank()
                            || Set.of("REVOKED", "EXPIRED", "INVALID", "DELETED", "WITHDRAWN")
                            .contains(claim.reviewStatus().toUpperCase(Locale.ROOT))) reasons.add("INVALID_SOURCE");
                    else if (!claim.reviewed()) reasons.add("SOURCE_NOT_MEDICALLY_REVIEWED");
                }
                if (Set.of("source_version", "claim_level").contains(method)) {
                    if (claim.sourceVersion() == null || claim.sourceVersion().isBlank()) reasons.add("SOURCE_VERSION_MISSING");
                    if (claim.conflicted()) reasons.add("SOURCE_CONFLICT");
                }
            }
            if (production.claims().isEmpty() && !"none".equals(method)) {
                for (String reason : production.reasonCodes()) {
                    if (Set.of("INVALID_SOURCE", "NO_VERIFIABLE_SOURCE", "NO_RAG_SOURCE", "SOURCE_NOT_MEDICALLY_REVIEWED")
                            .contains(reason) || ("source_version".equals(method) && reason.startsWith("SOURCE_VERSION"))) reasons.add(reason);
                }
            }
            String gate = reasons.contains("INVALID_SOURCE") ? "BLOCKED" : reasons.isEmpty() ? "READY_FOR_REVIEW" : "REVIEW_REQUIRED";
            if ("claim_level".equals(method) && !reasons.contains("SCOPE_ACCESS_DENIED")) {
                EvidenceGateService policy = new EvidenceGateService();
                AiEvidenceSummary evaluated = production.claims().isEmpty()
                        ? policy.evaluate(production.evidenceMode(), production.claimCount(),
                                production.supportedClaimCount(), production.validSourceCount(),
                                production.conflict(), production.reasonCodes())
                        : policy.evaluate(production.evidenceMode(), production.claims(), production.reasonCodes());
                if (!evaluated.gate().equals(production.gate())
                        || !new HashSet<>(evaluated.reasonCodes()).equals(new HashSet<>(production.reasonCodes()))) {
                    throw new IllegalArgumentException("PRODUCTION_GATE_PARITY_FAILED");
                }
                gate = evaluated.gate();
                reasons = production.reasonCodes();
            }
            result.put(method, Map.of("gate", gate, "reasonCodes", reasons.stream().distinct().toList(),
                    "durationMillis", (System.nanoTime() - start) / 1_000_000.0,
                    "submissionRequiresReview", !"READY_FOR_REVIEW".equals(gate)));
        }
        return result;
    }
}
