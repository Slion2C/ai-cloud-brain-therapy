package com.cloudbrain.ai.llm.service;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.dto.TriageAiRequest;
import com.cloudbrain.ai.llm.dto.TriageAiResult;
import com.cloudbrain.ai.log.service.AiCallLogService;
import org.springframework.stereotype.Service;

@Service
public class TriageAiService {

    private final TriagePromptBuilder promptBuilder;
    private final LlmClientService llmClientService;
    private final TriageAiResponseParser responseParser;
    private final MockTriageAiService mockTriageAiService;
    private final AiCallLogService aiCallLogService;

    public TriageAiService(TriagePromptBuilder promptBuilder,
                           LlmClientService llmClientService,
                           TriageAiResponseParser responseParser,
                           MockTriageAiService mockTriageAiService,
                           AiCallLogService aiCallLogService) {
        this.promptBuilder = promptBuilder;
        this.llmClientService = llmClientService;
        this.responseParser = responseParser;
        this.mockTriageAiService = mockTriageAiService;
        this.aiCallLogService = aiCallLogService;
    }

    public TriageAiResult analyze(TriageAiRequest request) {
        long startedAt = System.currentTimeMillis();
        String prompt = promptBuilder.build(request);
        LlmCallResult callResult = llmClientService.chat(prompt);
        TriageAiResult modelResult = responseParser.parse(callResult);
        if (modelResult.success()) {
            logBusinessResult(startedAt, request, modelResult);
            return modelResult;
        }
        TriageAiResult mockResult = mockTriageAiService.analyze(request, modelResult);
        logBusinessResult(startedAt, request, mockResult);
        return mockResult;
    }

    private void logBusinessResult(long startedAt, TriageAiRequest request, TriageAiResult result) {
        aiCallLogService.log(
                "TRIAGE_ANALYZE",
                result.model(),
                result.modelUsed(),
                !result.modelUsed(),
                request.ragHits() != null && !request.ragHits().isEmpty(),
                "症状：" + value(request.symptomDescription()) + "；持续时间：" + value(request.duration()),
                "推荐科室：" + value(result.departmentName()) + "；风险等级：" + value(result.riskLevel())
                        + "；依据：" + value(result.reason()),
                result.errorMessage(),
                System.currentTimeMillis() - startedAt
        );
    }

    private String value(Object value) {
        return value == null ? "" : value.toString();
    }
}
