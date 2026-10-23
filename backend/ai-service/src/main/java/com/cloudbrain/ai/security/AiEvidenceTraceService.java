package com.cloudbrain.ai.security;

import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.common.ai.AiEvidenceTrace;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;

/** Builds the persistence-safe trace envelope used by AI call auditing. */
@Service
public class AiEvidenceTraceService {
    public AiEvidenceTrace create(AiEvidenceSummary summary, String modelVersion,
                                   Collection<String> ruleHits, long latencyMillis) {
        List<String> safeRules = ruleHits == null ? List.of() : ruleHits.stream()
                .filter(value -> value != null && value.matches("[A-Z0-9_:-]{1,80}"))
                .distinct().toList();
        return new AiEvidenceTrace(summary == null ? null : summary.metadataOnly(), modelVersion, safeRules,
                summary == null ? 0 : summary.validSourceCount(), latencyMillis,
                summary == null ? "PENDING_REVIEW" : summary.gate());
    }
}
