package com.cloudbrain.evaluation;

import com.cloudbrain.ai.security.EvidenceGateService;
import com.cloudbrain.common.ai.AiEvidenceClaim;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Isolated synthetic contract probes; never starts the business application. */
public final class P2SafetyRunner {
    private P2SafetyRunner() {}

    public static Map<String, Object> execute(com.fasterxml.jackson.databind.JsonNode request) throws Exception {
        if (!"aic-p2-safety-request-v1".equals(request.path("schema").asText())) {
            throw new IllegalArgumentException("INVALID_P2_REQUEST");
        }
        ObjectMapper json = new ObjectMapper().findAndRegisterModules();
        EvidenceGateService policy = new EvidenceGateService();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (var item : request.path("rows")) {
            List<AiEvidenceClaim> claims = new ArrayList<>();
            for (var edge : item.path("claims")) claims.add(json.treeToValue(edge, AiEvidenceClaim.class));
            long start = System.nanoTime();
            var summary = policy.evaluate("MIXED", claims, "CURRENT_PATIENT", "CURRENT_ORDER");
            double millis = (System.nanoTime() - start) / 1_000_000.0;
            rows.add(Map.of("probeId", item.path("probeId").asText(), "gate", summary.gate(),
                    "reasonCodes", summary.reasonCodes(), "durationMillis", millis,
                    "gates", EvaluationGateReplay.replay(summary)));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("schema", "aic-p2-safety-output-v1");
        result.put("bindingSha256", request.path("bindingSha256").asText());
        result.put("actualModelCalls", 0);
        result.put("syntheticContractTests", true);
        result.put("rows", rows);
        return result;
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("ARGUMENTS_REQUIRED");
        ObjectMapper json = new ObjectMapper().findAndRegisterModules();
        var output = execute(json.readTree(Path.of(args[0]).toFile()));
        Files.writeString(Path.of(args[1]), json.writerWithDefaultPrettyPrinter().writeValueAsString(output),
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
    }
}
