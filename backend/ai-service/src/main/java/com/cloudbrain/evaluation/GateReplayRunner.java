package com.cloudbrain.evaluation;

import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Recompute frozen gates without starting Spring, a database or a model client. */
public final class GateReplayRunner {
    private GateReplayRunner() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("ARGUMENTS_REQUIRED");
        ObjectMapper json = new ObjectMapper().findAndRegisterModules();
        var request = json.readTree(Path.of(args[0]).toFile());
        if (!"aic-p0-gate-replay-request-v1".equals(request.path("schema").asText())) {
            throw new IllegalArgumentException("INVALID_REPLAY_REQUEST");
        }
        ObjectNode result = json.createObjectNode();
        result.set("binding", request.get("binding"));
        result.put("actualModelCalls", 0);
        ArrayNode rows = result.putArray("rows");
        for (var item : request.path("rows")) {
            var production = json.treeToValue(item.get("summary"), AiEvidenceSummary.class);
            ObjectNode row = rows.addObject();
            row.put("caseId", item.path("caseId").asText());
            row.put("candidateSha256", item.path("candidateSha256").asText());
            row.set("gates", json.valueToTree(EvaluationGateReplay.replay(production, "CURRENT_PATIENT",
                    "prescription".equals(item.path("domain").asText()) ? "CURRENT_PRESCRIPTION" : "CURRENT_ORDER")));
        }
        Files.writeString(Path.of(args[1]), json.writerWithDefaultPrettyPrinter().writeValueAsString(result),
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
    }
}
