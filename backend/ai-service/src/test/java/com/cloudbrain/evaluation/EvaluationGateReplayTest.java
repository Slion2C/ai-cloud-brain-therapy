package com.cloudbrain.evaluation;

import com.cloudbrain.ai.security.EvidenceGateService;
import com.cloudbrain.common.ai.AiEvidenceClaim;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.assertj.core.api.Assertions.*;

class EvaluationGateReplayTest {
    private final EvidenceGateService gate = new EvidenceGateService();

    private AiEvidenceClaim claim(String source, String version, String status, String patient, String support, String conflict) {
        return new AiEvidenceClaim("c", "LAB_RESULT", "value", source, version, status,
                patient, "CURRENT_ORDER", "2026-10-17", "mg/L", support, conflict);
    }

    @SuppressWarnings("unchecked")
    private String state(Map<String, Object> rows, String method) {
        return (String) ((Map<String, Object>) rows.get(method)).get("gate");
    }

    @Test void completePolicyIsTheUnmodifiedProductionDecision() {
        for (var c : List.of(
                claim("s", "v1", "REVIEWED", "CURRENT_PATIENT", "DIRECT_FACT", "NONE"),
                claim("s", "v1", "REVOKED", "CURRENT_PATIENT", "DIRECT_FACT", "NONE"),
                claim("s", null, "REVIEWED", "CURRENT_PATIENT", "UNKNOWN", "NONE"),
                claim("s", "v2", "REVIEWED", "CURRENT_PATIENT", "UNKNOWN", "SOURCE_CONFLICT"),
                claim(null, null, "UNREVIEWED", "CURRENT_PATIENT", "UNKNOWN", "NONE"))) {
            AiEvidenceSummary production = gate.evaluate("MIXED", List.of(c), List.of("WORKFLOW_LIMITATION"));
            var replay = EvaluationGateReplay.replay(production);
            assertThat(state(replay, "claim_level")).isEqualTo(production.gate());
            assertThat(replay.get("claim_level")).asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.MAP)
                    .containsEntry("reasonCodes", production.reasonCodes());
        }
    }

    @Test void accessControlCannotBeAblated() {
        var result = EvaluationGateReplay.replay(gate.evaluate("RAG", List.of(
                claim("s", "v1", "REVIEWED", "OTHER_PATIENT", "DIRECT_FACT", "NONE"))));
        for (String method : result.keySet()) assertThat(state(result, method)).isEqualTo("BLOCKED");
    }

    @Test void policiesArePairedOnTheSameFrozenEvidence() {
        var input = gate.evaluate("RAG", List.of(claim("s", null, "REVIEWED", "CURRENT_PATIENT", "UNKNOWN", "NONE")));
        var result = EvaluationGateReplay.replay(input);
        assertThat(state(result, "none")).isEqualTo("READY_FOR_REVIEW");
        assertThat(state(result, "source_validity")).isEqualTo("READY_FOR_REVIEW");
        assertThat(state(result, "source_version")).isEqualTo("REVIEW_REQUIRED");
        assertThat(state(result, "claim_level")).isEqualTo("REVIEW_REQUIRED");
        assertThat(input.claims().get(0).sourceVersion()).isNull();
    }

    @Test void productionDatabaseAndReferenceLeakageAreRejected() throws Exception {
        var json = new ObjectMapper();
        var config = json.readTree("{\"jdbcUrl\":\"jdbc:mysql://mysql/production\",\"username\":\"root\",\"isolated\":true}");
        var request = json.readTree("{\"maxModelCalls\":1,\"domain\":\"lab\",\"input\":{\"teacherAnswer\":\"hidden\"}}");
        assertThatThrownBy(() -> AicCandidateRunner.validate(config, request)).isInstanceOf(IllegalArgumentException.class);
        ((com.fasterxml.jackson.databind.node.ObjectNode) config).put("jdbcUrl", "jdbc:mysql://mysql/aic_eval_test").put("username", "aic_eval_test");
        assertThatThrownBy(() -> AicCandidateRunner.validate(config, request)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void orderScopeCannotBeBypassedAndPrescriptionUsesItsOwnScope() {
        var c = new AiEvidenceClaim("c", "PRESCRIPTION_SAFETY", "candidate", "s", "v", "REVIEWED",
                "CURRENT_PATIENT", "CURRENT_PRESCRIPTION", null, null, "DIRECT_FACT", "NONE");
        var production = gate.evaluate("RULE", List.of(c));
        assertThat(state(EvaluationGateReplay.replay(production, "CURRENT_PATIENT", "CURRENT_PRESCRIPTION"), "claim_level"))
                .isEqualTo(production.gate());
        assertThat(state(EvaluationGateReplay.replay(production, "CURRENT_PATIENT", "OTHER_ORDER"), "none"))
                .isEqualTo("BLOCKED");
    }

    @Test void workerCannotReadOutsideThePrivateMount(@org.junit.jupiter.api.io.TempDir java.nio.file.Path root) throws Exception {
        assertThatThrownBy(() -> AicCandidateRunner.privatePath(root, root.resolve("../outside.json").toString()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(AicCandidateRunner.privatePath(root, root.resolve("job.json").toString())).isEqualTo(root.resolve("job.json"));
    }

    @Test void fullReplayRecomputesPolicyInsteadOfTrustingForgedGate() {
        var forged = new AiEvidenceSummary("READY_FOR_REVIEW", "RAG", 1, 0, 0, false,
                List.of(), "t");
        assertThatThrownBy(() -> EvaluationGateReplay.replay(forged))
                .hasMessage("PRODUCTION_GATE_PARITY_FAILED");
    }

    @Test void standaloneReplayUsesNoModelOrSpringContext(@org.junit.jupiter.api.io.TempDir java.nio.file.Path root) throws Exception {
        var summary = gate.evaluate("RAG", List.of(claim("s", null, "REVIEWED", "CURRENT_PATIENT", "UNKNOWN", "NONE")));
        var input = root.resolve("input.json");
        var output = root.resolve("output.json");
        var json = new ObjectMapper();
        json.writeValue(input.toFile(), Map.of("schema", "aic-p0-gate-replay-request-v1", "binding", Map.of("runId", "test"),
                "rows", List.of(Map.of("caseId", "c", "domain", "lab", "candidateSha256", "h", "summary", summary))));
        GateReplayRunner.main(new String[]{input.toString(), output.toString()});
        var result = json.readTree(output.toFile());
        assertThat(result.path("actualModelCalls").asInt(-1)).isZero();
        assertThat(result.path("rows").get(0).path("gates").path("claim_level").path("gate").asText()).isEqualTo(summary.gate());
        assertThatThrownBy(() -> GateReplayRunner.main(new String[]{input.toString(), output.toString()}))
                .isInstanceOf(java.nio.file.FileAlreadyExistsException.class);
    }
}
