package com.cloudbrain.ai.consult.service;

import com.cloudbrain.ai.rag.dto.RagKnowledgeHit;
import com.cloudbrain.ai.security.EvidenceGateService;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import java.util.List;

/** Shared aggregate policy; retrieval does not create claim-to-excerpt entailment. */
public final class TriageEvidencePolicy {
    private TriageEvidencePolicy() {}

    public static AiEvidenceSummary conversation(EvidenceGateService gate, List<RagKnowledgeHit> hits,
                                                  boolean ragHit, boolean ready) {
        int valid = (int) hits.stream().filter(h -> h.source() != null && !h.source().isBlank()
                && h.version() != null && !h.version().isBlank() && "REVIEWED".equalsIgnoreCase(h.reviewStatus())).count();
        boolean versioned = hits.stream().anyMatch(h -> h.source() != null && !h.source().isBlank()
                && h.version() != null && !h.version().isBlank());
        List<String> reasons = !ragHit ? List.of("NO_RAG_SOURCE")
                : versioned && valid < hits.size() ? List.of("SOURCE_NOT_MEDICALLY_REVIEWED")
                : valid > 0 ? List.of() : List.of("NO_VERIFIABLE_SOURCE");
        return gate.evaluate(ragHit ? "MIXED" : "NONE", ready ? 1 : 0,
                ready ? (ragHit ? 1 : 0) : null, valid, false, reasons);
    }
}
