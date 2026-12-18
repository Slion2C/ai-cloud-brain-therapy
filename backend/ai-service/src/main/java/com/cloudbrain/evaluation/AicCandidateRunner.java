package com.cloudbrain.evaluation;

import com.cloudbrain.ai.consult.service.*;
import com.cloudbrain.ai.internal.dto.*;
import com.cloudbrain.ai.internal.service.*;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.ai.prompt.service.AiPromptTemplateService;
import com.cloudbrain.ai.rag.dto.*;
import com.cloudbrain.ai.rag.service.*;
import com.cloudbrain.ai.security.EvidenceGateService;
import com.cloudbrain.ai.springai.*;
import com.cloudbrain.clinicalai.service.*;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.config.AiRagProperties;
import com.cloudbrain.rule.service.ClinicalRuleMatchService;
import com.cloudbrain.triage.domain.TriageMessage;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.*;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** File-only process: explicit component imports, clone-only credentials, no server or scheduler. */
public final class AicCandidateRunner {
    private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();
    private static Path telemetry;
    private static final AtomicInteger CALLS = new AtomicInteger();

    public static void main(String[] args) {
        try {
            if (args.length != 3) throw new IllegalArgumentException("ARGUMENTS_REQUIRED");
            JsonNode config = JSON.readTree(Path.of(System.getenv("AIC_RUNNER_CONFIG")).toFile());
            JsonNode request = JSON.readTree(Path.of(args[0]).toFile());
            validate(config, request);
            telemetry = Path.of(args[2]);
            saveTelemetry();
            Map<String, Object> properties = new HashMap<>();
            properties.put("spring.config.location", "optional:classpath:/aic-isolated-empty.properties");
            properties.put("spring.cloud.config.enabled", false);
            properties.put("spring.cloud.config.import-check.enabled", false);
            properties.put("eureka.client.enabled", false);
            properties.put("spring.flyway.enabled", false);
            properties.put("spring.jpa.hibernate.ddl-auto", "none");
            properties.put("spring.sql.init.mode", "never");
            properties.put("spring.main.banner-mode", "off");
            properties.put("logging.level.root", "OFF");
            properties.put("spring.data.redis.repositories.enabled", false);
            properties.put("spring.datasource.url", config.path("jdbcUrl").asText());
            properties.put("spring.datasource.username", config.path("username").asText());
            properties.put("spring.datasource.password", config.path("password").asText());
            properties.put("cloudbrain.llm.base-url", config.path("baseUrl").asText());
            properties.put("cloudbrain.llm.api-key", config.path("apiKey").asText());
            properties.put("cloudbrain.llm.model", config.path("model").asText());
            properties.put("cloudbrain.llm.timeout-seconds", config.path("timeoutSeconds").asInt(120));
            // Command-line properties take precedence over inherited production environment variables.
            String[] startup = properties.entrySet().stream().map(e -> "--" + e.getKey() + "=" + e.getValue()).toArray(String[]::new);
            try (var context = new SpringApplicationBuilder(Isolated.class).web(WebApplicationType.NONE).run(startup)) {
                if (request.path("preflight").asBoolean(false)) {
                    JSON.writeValue(Path.of(args[1]).toFile(), Map.of("status", "COMPONENTS_READY", "modelCalls", 0));
                    return;
                }
                if (request.path("worker").asBoolean(false)) serve(context, config, Path.of(args[0]).getParent());
                else generate(context, request, Path.of(args[1]), Path.of(args[2]));
            }
        } catch (Exception exception) {
            if (args.length == 3) error(Path.of(args[2] + ".error.log"), exception);
            System.err.println("ISOLATED_RUNNER_FAILED");
            System.exit(2);
        }
    }

    private static void error(Path path, Exception exception) {
        try {
            var writer = new java.io.StringWriter();
            exception.printStackTrace(new java.io.PrintWriter(writer));
            java.nio.file.Files.writeString(path, com.cloudbrain.common.security.SensitiveDataRedactor.redact(writer.toString()),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception ignored) { }
    }

    private static void serve(org.springframework.context.ConfigurableApplicationContext context,
                              JsonNode config, Path directory) throws Exception {
        Path privateRoot = Path.of(System.getenv("AIC_PRIVATE_ROOT")).toRealPath();
        long lastJob = System.nanoTime();
        while (!Files.exists(directory.resolve("stop")) && System.nanoTime() - lastJob < Duration.ofMinutes(5).toNanos()) {
            try (var stream = Files.list(directory)) {
                for (Path job : stream.filter(p -> p.getFileName().toString().endsWith(".job.json")).sorted().toList()) {
                    Path done = job.resolveSibling(job.getFileName() + ".done");
                    if (Files.exists(done)) continue;
                    JsonNode paths = JSON.readTree(job.toFile());
                    Path input = privatePath(privateRoot, paths.path("input").asText());
                    Path output = privatePath(privateRoot, paths.path("output").asText());
                    Path transport = privatePath(privateRoot, paths.path("telemetry").asText());
                    try {
                        JsonNode request = JSON.readTree(input.toFile());
                        validate(config, request);
                        generate(context, request, output, transport);
                        JSON.writeValue(done.toFile(), Map.of("status", "COMPLETE"));
                    } catch (Exception exception) {
                        error(Path.of(transport + ".error.log"), exception);
                        JSON.writeValue(done.toFile(), Map.of("status", "FAILED"));
                    }
                    lastJob = System.nanoTime();
                }
            }
            Thread.sleep(200);
        }
    }

    static Path privatePath(Path root, String value) throws java.io.IOException {
        Path supplied = Path.of(value).toAbsolutePath().normalize();
        Path path = supplied.getParent().toRealPath().resolve(supplied.getFileName());
        if (Files.isSymbolicLink(path)) throw new IllegalArgumentException("PRIVATE_PATH_REQUIRED");
        if (!path.startsWith(root) || path.equals(root)) throw new IllegalArgumentException("PRIVATE_PATH_REQUIRED");
        return path;
    }

    private static void generate(org.springframework.context.ConfigurableApplicationContext context,
                                 JsonNode request, Path outputPath, Path transportPath) throws Exception {
                telemetry = transportPath;
                CALLS.set(0);
                saveTelemetry();
                long started = System.nanoTime();
                ObjectNode output = JSON.createObjectNode();
                output.set("binding", request.get("binding"));
                output.put("cacheKey", request.path("cacheKey").asText());
                output.put("schema", "aic-p0-candidate-v1");
                JsonNode input = request.path("input");
                AiEvidenceSummary summary;
                switch (request.path("domain").asText()) {
                    case "prescription" -> {
                        List<InternalAiPrescriptionCheckRequest.Item> items = new ArrayList<>();
                        for (JsonNode m : input.path("medications")) items.add(new InternalAiPrescriptionCheckRequest.Item(
                                m.path("drug").asText(), null, m.path("dose").asText() + m.path("doseUnit").asText(),
                                null, m.path("route").asText(), null, null));
                        var response = context.getBean(InternalPrescriptionReviewService.class).review(
                                new InternalAiPrescriptionCheckRequest(null, null, input.path("allergies").asText(), null, items));
                        output.set("candidate", JSON.valueToTree(response));
                        output.put("modelUsed", response.modelUsed());
                        output.put("fallbackUsed", !response.modelUsed());
                        summary = response.evidenceSummary();
                    }
                    case "lab" -> {
                        String value = input.path("value").asText() + " " + input.path("unit").asText();
                        String ranges = "Reference range: " + input.path("refRangeLower").asText() + " - " + input.path("refRangeUpper").asText();
                        var response = context.getBean(ClinicalResultAiInterpretationService.class).interpret(new ClinicalResultContext(
                                "LAB", null, null, null, null, null, null, input.path("itemName").asText(), null, null, null,
                                value + "; " + ranges, input.path("flag").asText(), null, List.of(), List.of(), null));
                        output.set("candidate", JSON.valueToTree(response));
                        output.put("modelUsed", response.modelUsed());
                        output.put("fallbackUsed", !response.modelUsed());
                        summary = response.evidenceSummary();
                    }
                    case "triage" -> {
                        String complaint = input.path("chiefComplaint").asText();
                        List<RagKnowledgeHit> hits = context.getBean(RagKnowledgeService.class).search(
                                new TriageRagSearchRequest(complaint, null, null, null, null, null, null));
                        var flags = TriageRedFlags.scan(complaint);
                        if (!flags.isEmpty()) {
                            output.set("candidate", JSON.valueToTree(Map.of("redFlags", flags, "advice", TriageRedFlags.advice(flags))));
                            output.put("modelUsed", false);
                            output.put("ruleOnly", true);
                            summary = context.getBean(EvidenceGateService.class).evaluate("RULE", 1, 1, 1, false, List.of());
                        } else {
                            List<String> departments = context.getBean(org.springframework.jdbc.core.JdbcTemplate.class)
                                    .queryForList("SELECT name FROM department WHERE enabled=1 ORDER BY id", String.class);
                            var prompt = context.getBean(ConversationalTriagePromptBuilder.class).build(
                                    List.of(new TriageMessage(null, null, "PATIENT", null, complaint)), hits, departments, 1);
                            var response = context.getBean(ConversationalTriageResponseParser.class).parse(
                                    context.getBean(LlmClientService.class).chat(prompt));
                            output.set("candidate", JSON.valueToTree(response));
                            output.put("modelUsed", response.success() && response.modelUsed());
                            output.put("fallbackUsed", !response.success());
                            summary = TriageEvidencePolicy.conversation(context.getBean(EvidenceGateService.class), hits,
                                    !hits.isEmpty(), response.ready());
                        }
                        output.set("sourceSnapshot", JSON.valueToTree(hits));
                    }
                    default -> throw new IllegalArgumentException("INVALID_DOMAIN");
                }
                output.put("generationMillis", (System.nanoTime() - started) / 1_000_000.0);
                output.set("productionEvidenceSummary", JSON.valueToTree(summary));
                output.set("gates", JSON.valueToTree(EvaluationGateReplay.replay(summary, "CURRENT_PATIENT",
                        "prescription".equals(request.path("domain").asText()) ? "CURRENT_PRESCRIPTION" : "CURRENT_ORDER")));
                output.put("actualModelCalls", CALLS.get());
                output.put("retrievalProfile", "PRODUCTION_KEYWORD_FALLBACK");
                JSON.writerWithDefaultPrettyPrinter().writeValue(outputPath.toFile(), output);
    }

    static void validate(JsonNode config, JsonNode request) {
        if (!config.path("jdbcUrl").asText().matches("jdbc:mysql://[^/]+/aic_eval_[a-zA-Z0-9_]+(\\?.*)?")
                || !request.path("binding").path("versionsSha256").asText().matches("[0-9a-f]{64}")
                || !config.path("username").asText().startsWith("aic_eval_")
                || !config.path("versionsSha256").asText().equals(request.path("binding").path("versionsSha256").asText())
                || !config.path("isolated").asBoolean() || request.path("maxModelCalls").asInt() != 1) {
            throw new IllegalArgumentException("ISOLATION_BINDING_INVALID");
        }
        Set<String> allowed = switch (request.path("domain").asText()) {
            case "triage" -> Set.of("chiefComplaint");
            case "lab" -> Set.of("itemId", "itemName", "value", "unit", "flag", "refRangeLower", "refRangeUpper");
            case "prescription" -> Set.of("medications", "gender", "anchorAge", "allergies");
            default -> throw new IllegalArgumentException("INVALID_DOMAIN");
        };
        request.path("input").fieldNames().forEachRemaining(k -> {
            if (!allowed.contains(k)) throw new IllegalArgumentException("INPUT_REFERENCE_LEAKAGE");
        });
    }

    private static void saveTelemetry() throws java.io.IOException {
        Path tmp = telemetry.resolveSibling(telemetry.getFileName() + ".tmp");
        JSON.writeValue(tmp.toFile(), Map.of("modelCallCount", CALLS.get(), "unit", "HTTP_REQUEST_ATTEMPT"));
        Files.move(tmp, telemetry, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EnableConfigurationProperties(AiRagProperties.class)
    @EntityScan(basePackages = {"com.cloudbrain.ai.rag.domain", "com.cloudbrain.ai.prompt.domain", "com.cloudbrain.ai.log.domain", "com.cloudbrain.rule.domain"})
    @EnableJpaRepositories(basePackages = {"com.cloudbrain.ai.rag.repository", "com.cloudbrain.ai.prompt.repository", "com.cloudbrain.ai.log.repository", "com.cloudbrain.rule.repository"})
    @Import({AiPromptTemplateService.class, AiCallLogService.class, EvidenceGateService.class, com.cloudbrain.ai.security.AiEvidenceTraceService.class,
            LlmClientService.class, OpenAiCompatibleChatModel.class, SpringAiChatClientAdapter.class,
            RagKnowledgeService.class, RagDocumentSearchService.class, SiliconFlowEmbeddingClient.class,
            ChromaClient.class, SymptomNormalizer.class, RagMatchScorer.class,
            InternalPrescriptionReviewService.class, PrescriptionReviewPromptBuilder.class,
            PrescriptionReviewResponseParser.class, DrugKnowledgeRules.class,
            ClinicalResultAiInterpretationService.class, ClinicalResultPromptBuilder.class,
            ClinicalResultAiResponseParser.class, MockClinicalResultInterpretationService.class, ClinicalRuleMatchService.class,
            ConversationalTriagePromptBuilder.class, ConversationalTriageResponseParser.class})
    static class Isolated {
        @Bean ObjectMapper objectMapper() { return JSON; }
        @Bean CloudBrainEmbeddingClient embedding() {
            return new CloudBrainEmbeddingClient() {
                public boolean configured() { return false; }
                public List<Double> embed(String input) { throw new IllegalStateException("VECTOR_WRITES_DISABLED"); }
            };
        }
        @Bean RestClient.Builder restClientBuilder(AiRagProperties props) {
            var factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(Duration.ofSeconds(15));
            factory.setReadTimeout(Duration.ofSeconds(props.getLlm().getTimeoutSeconds()));
            return RestClient.builder().requestFactory(factory).requestInterceptor((request, body, execution) -> {
                if (!request.getURI().getPath().endsWith("/chat/completions")) throw new IllegalStateException("UNAUTHORIZED_EGRESS");
                if (CALLS.incrementAndGet() > 1) throw new IllegalStateException("MODEL_BUDGET_EXHAUSTED");
                saveTelemetry();
                return execution.execute(request, body);
            });
        }
    }
}
