package com.cloudbrain.clinicalai.service;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.ai.security.EvidenceGateService;
import com.cloudbrain.ai.rag.dto.RagDocumentHit;
import com.cloudbrain.ai.rag.service.RagDocumentSearchService;
import com.cloudbrain.clinicalai.dto.ClinicalResultAiInterpretationResponse;
import com.cloudbrain.common.ai.AiEvidenceClaim;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class ClinicalResultAiInterpretationService {

    public static final String PLACEHOLDER = "暂未接入 AI 解读，后续 4.5.5 补充。";

    private final ClinicalResultPromptBuilder promptBuilder;
    private final LlmClientService llmClientService;
    private final ClinicalResultAiResponseParser responseParser;
    private final MockClinicalResultInterpretationService mockService;
    private final AiCallLogService aiCallLogService;
    private final RagDocumentSearchService ragDocumentSearchService;
    private final EvidenceGateService evidenceGateService;

    public ClinicalResultAiInterpretationService(ClinicalResultPromptBuilder promptBuilder,
                                                 LlmClientService llmClientService,
                                                 ClinicalResultAiResponseParser responseParser,
                                                 MockClinicalResultInterpretationService mockService,
                                                 AiCallLogService aiCallLogService,
                                                 RagDocumentSearchService ragDocumentSearchService,
                                                 EvidenceGateService evidenceGateService) {
        this.promptBuilder = promptBuilder;
        this.llmClientService = llmClientService;
        this.responseParser = responseParser;
        this.mockService = mockService;
        this.aiCallLogService = aiCallLogService;
        this.ragDocumentSearchService = ragDocumentSearchService;
        this.evidenceGateService = evidenceGateService;
    }

    public ClinicalResultAiInterpretationResponse interpret(ClinicalResultContext context) {
        long startedAt = System.currentTimeMillis();
        List<RagDocumentHit> knowledge = retrieveKnowledge(context);
        LlmCallResult modelResult = llmClientService.chat(promptBuilder.build(context, knowledge));
        if (modelResult.success()) {
            String parsed = responseParser.parse(modelResult.content());
            if (!parsed.isBlank()) {
                ClinicalResultAiInterpretationResponse response =
                        new ClinicalResultAiInterpretationResponse(parsed, true, false, sources(knowledge),
                                evidenceGateService.evaluate(knowledge.isEmpty() ? "NONE" : "MIXED",
                                        modelClaims(parsed, knowledge), sourceReasons(knowledge)));
                logBusinessResult(startedAt, context, response, modelResult.model(), null, !knowledge.isEmpty());
                return response;
            }
        }
        MockClinicalResultInterpretationService.Interpretation fallback = mockService.interpret(context);
        // The rule fallback cites the indicator rule it used, next to any retrieved documents.
        List<Map<String, String>> fallbackSources = new java.util.ArrayList<>(sources(knowledge));
        fallback.rules().forEach(rule -> fallbackSources.add(ClinicalResultAiInterpretationResponse.source(
                rule.getItemName() + " · " + rule.getIndicatorName() + " 解读规则", rule.getSource(), rule.getVersion(), "RULE", rule.getReviewStatus())));
        List<AiEvidenceClaim> ruleClaims = fallback.rules().stream().map(rule -> new AiEvidenceClaim(
                "clinical-result-rule", "CLINICAL_RESULT_INTERPRETATION", rule.getExplanation(),
                rule.getId() == null ? rule.getSource() : AiEvidenceClaim.opaqueReference("indicator-rule", rule.getId()),
                rule.getVersion(), rule.getReviewStatus(), "CURRENT_PATIENT", "CURRENT_ORDER",
                null, null, "RULE_SUPPORTED", "NONE")).toList();
        ClinicalResultAiInterpretationResponse response =
                new ClinicalResultAiInterpretationResponse(fallback.text(), false, true, List.copyOf(fallbackSources),
                        evidenceGateService.evaluate(fallback.rules().isEmpty() ? "NONE" : "RULE",
                                ruleClaims.isEmpty() ? modelClaims(fallback.text(), List.of()) : ruleClaims,
                                fallback.rules().isEmpty() ? List.of("NO_VERIFIABLE_SOURCE") : List.of()));
        String error = modelResult.success() ? "模型返回内容解析失败，已使用规则解读" : modelResult.errorMessage();
        logBusinessResult(startedAt, context, response, modelResult.model(), error, !knowledge.isEmpty());
        return response;
    }

    public String ensureInterpretation(String currentValue, ClinicalResultContext context) {
        if (hasUsefulInterpretation(currentValue)) {
            return currentValue.trim();
        }
        return interpret(context).aiInterpretation();
    }

    private boolean hasUsefulInterpretation(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String trimmed = value.trim();
        return !PLACEHOLDER.equals(trimmed)
                && !trimmed.contains("暂未接入 AI 解读")
                && !trimmed.contains("4.5.5 补充");
    }

    private void logBusinessResult(long startedAt,
                                   ClinicalResultContext context,
                                   ClinicalResultAiInterpretationResponse response,
                                   String model,
                                   String errorMessage,
                                   boolean ragUsed) {
        aiCallLogService.log(
                "CLINICAL_RESULT_INTERPRET",
                model,
                response.modelUsed(),
                response.mockUsed(),
                ragUsed,
                "类型：" + value(context.resultType()) + "；项目：" + value(context.itemName())
                        + "；结果摘要：" + value(context.resultSummary()),
                response.aiInterpretation(),
                errorMessage,
                System.currentTimeMillis() - startedAt,
                response.evidenceSummary()
        );
    }

    private List<RagDocumentHit> retrieveKnowledge(ClinicalResultContext context) {
        String scene = context.resultType() == null ? "GENERAL" : switch (context.resultType().toUpperCase(java.util.Locale.ROOT)) {
            case "EXAM", "CT", "MRI", "XRAY", "ECG", "US", "ULTRASOUND" -> "EXAM";
            case "LAB", "LABORATORY", "检验" -> "LAB";
            default -> "GENERAL";
        };
        String query = String.join(" ", value(context.itemName()), value(context.resultSummary()), value(context.abnormalFlags()));
        try {
            return ragDocumentSearchService.search(scene, query, 5);
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private List<Map<String, String>> sources(List<RagDocumentHit> knowledge) {
        return knowledge.stream().map(hit -> ClinicalResultAiInterpretationResponse.source(
                hit.title(), hit.source(), hit.version(), hit.scene(), hit.reviewStatus())).toList();
    }

    private List<AiEvidenceClaim> modelClaims(String interpretation, List<RagDocumentHit> knowledge) {
        if (knowledge.isEmpty()) {
            return List.of(new AiEvidenceClaim("clinical-result-interpretation", "CLINICAL_RESULT_INTERPRETATION",
                    interpretation, "clinical-context", null, "UNREVIEWED", "CURRENT_PATIENT", "CURRENT_ORDER",
                    null, null, "UNKNOWN", "NONE"));
        }
        // Retrieval proves only that the reference was available. The parser
        // has no claim-to-excerpt entailment contract, so support stays unknown.
        return knowledge.stream().map(hit -> new AiEvidenceClaim("clinical-result-interpretation",
                "CLINICAL_RESULT_INTERPRETATION", interpretation,
                hit.chunkId() == null ? hit.source() : "chunk:" + hit.chunkId(),
                hit.version(), hit.reviewStatus(), "CURRENT_PATIENT", "CURRENT_ORDER",
                null, null, "UNKNOWN", "NONE")).toList();
    }

    private int validSourceCount(List<RagDocumentHit> knowledge) {
        return (int) knowledge.stream().filter(hit -> hit != null
                && hit.source() != null && !hit.source().isBlank()
                && hit.version() != null && !hit.version().isBlank()
                && "REVIEWED".equalsIgnoreCase(hit.reviewStatus()))
                .count();
    }

    private List<String> sourceReasons(List<RagDocumentHit> knowledge) {
        if (knowledge == null || knowledge.isEmpty()) return List.of("NO_VERIFIABLE_SOURCE");
        return validSourceCount(knowledge) < knowledge.size()
                ? List.of("SOURCE_NOT_MEDICALLY_REVIEWED") : List.of();
    }

    private String value(String value) {
        return value == null ? "" : value;
    }
}
