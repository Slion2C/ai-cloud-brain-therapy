package com.cloudbrain.clinicalai.service;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.clinicalai.dto.ClinicalResultAiInterpretationResponse;
import org.springframework.stereotype.Service;

@Service
public class ClinicalResultAiInterpretationService {

    public static final String PLACEHOLDER = "暂未接入 AI 解读，后续 4.5.5 补充。";

    private final ClinicalResultPromptBuilder promptBuilder;
    private final LlmClientService llmClientService;
    private final ClinicalResultAiResponseParser responseParser;
    private final MockClinicalResultInterpretationService mockService;
    private final AiCallLogService aiCallLogService;

    public ClinicalResultAiInterpretationService(ClinicalResultPromptBuilder promptBuilder,
                                                 LlmClientService llmClientService,
                                                 ClinicalResultAiResponseParser responseParser,
                                                 MockClinicalResultInterpretationService mockService,
                                                 AiCallLogService aiCallLogService) {
        this.promptBuilder = promptBuilder;
        this.llmClientService = llmClientService;
        this.responseParser = responseParser;
        this.mockService = mockService;
        this.aiCallLogService = aiCallLogService;
    }

    public ClinicalResultAiInterpretationResponse interpret(ClinicalResultContext context) {
        long startedAt = System.currentTimeMillis();
        LlmCallResult modelResult = llmClientService.chat(promptBuilder.build(context));
        if (modelResult.success()) {
            String parsed = responseParser.parse(modelResult.content());
            if (!parsed.isBlank()) {
                ClinicalResultAiInterpretationResponse response =
                        new ClinicalResultAiInterpretationResponse(parsed, true, false);
                logBusinessResult(startedAt, context, response, modelResult.model(), null);
                return response;
            }
        }
        ClinicalResultAiInterpretationResponse response =
                new ClinicalResultAiInterpretationResponse(mockService.generate(context), false, true);
        String error = modelResult.success() ? "模型返回内容解析失败，已使用规则解读" : modelResult.errorMessage();
        logBusinessResult(startedAt, context, response, modelResult.model(), error);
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
                                   String errorMessage) {
        aiCallLogService.log(
                "CLINICAL_RESULT_INTERPRET",
                model,
                response.modelUsed(),
                response.mockUsed(),
                false,
                "类型：" + value(context.resultType()) + "；项目：" + value(context.itemName())
                        + "；结果摘要：" + value(context.resultSummary()),
                response.aiInterpretation(),
                errorMessage,
                System.currentTimeMillis() - startedAt
        );
    }

    private String value(String value) {
        return value == null ? "" : value;
    }
}
