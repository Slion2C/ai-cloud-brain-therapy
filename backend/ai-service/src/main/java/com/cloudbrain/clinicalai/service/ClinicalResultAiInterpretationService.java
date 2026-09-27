package com.cloudbrain.clinicalai.service;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.ai.rag.dto.RagDocumentHit;
import com.cloudbrain.ai.rag.service.RagDocumentSearchService;
import com.cloudbrain.clinicalai.dto.ClinicalResultAiInterpretationResponse;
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

    public ClinicalResultAiInterpretationService(ClinicalResultPromptBuilder promptBuilder,
                                                 LlmClientService llmClientService,
                                                 ClinicalResultAiResponseParser responseParser,
                                                 MockClinicalResultInterpretationService mockService,
                                                 AiCallLogService aiCallLogService,
                                                 RagDocumentSearchService ragDocumentSearchService) {
        this.promptBuilder = promptBuilder;
        this.llmClientService = llmClientService;
        this.responseParser = responseParser;
        this.mockService = mockService;
        this.aiCallLogService = aiCallLogService;
        this.ragDocumentSearchService = ragDocumentSearchService;
    }

    public ClinicalResultAiInterpretationResponse interpret(ClinicalResultContext context) {
        long startedAt = System.currentTimeMillis();
        List<RagDocumentHit> knowledge = retrieveKnowledge(context);
        LlmCallResult modelResult = llmClientService.chat(promptBuilder.build(context, knowledge));
        if (modelResult.success()) {
            String parsed = responseParser.parse(modelResult.content());
            if (!parsed.isBlank()) {
                ClinicalResultAiInterpretationResponse response =
                        new ClinicalResultAiInterpretationResponse(parsed, true, false, sources(knowledge));
                logBusinessResult(startedAt, context, response, modelResult.model(), null, !knowledge.isEmpty());
                return response;
            }
        }
        ClinicalResultAiInterpretationResponse response =
                new ClinicalResultAiInterpretationResponse(mockService.generate(context), false, true, sources(knowledge));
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
                System.currentTimeMillis() - startedAt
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
        return knowledge.stream().map(hit -> Map.of(
                "title", value(hit.title()),
                "source", value(hit.source()),
                "version", value(hit.version()),
                "scene", value(hit.scene())
        )).toList();
    }

    private String value(String value) {
        return value == null ? "" : value;
    }
}
