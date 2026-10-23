package com.cloudbrain.healthadvice.service;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.healthadvice.dto.HealthAdviceResponse;
import com.cloudbrain.patient.domain.Patient;
import org.springframework.stereotype.Service;

@Service
public class HealthAdviceService {

    private final HealthAdviceContextService contextService;
    private final MockHealthAdviceService mockHealthAdviceService;
    private final HealthAdvicePromptBuilder promptBuilder;
    private final LlmClientService llmClientService;
    private final HealthAdviceAiResponseParser responseParser;

    public HealthAdviceService(HealthAdviceContextService contextService,
                               MockHealthAdviceService mockHealthAdviceService,
                               HealthAdvicePromptBuilder promptBuilder,
                               LlmClientService llmClientService,
                               HealthAdviceAiResponseParser responseParser) {
        this.contextService = contextService;
        this.mockHealthAdviceService = mockHealthAdviceService;
        this.promptBuilder = promptBuilder;
        this.llmClientService = llmClientService;
        this.responseParser = responseParser;
    }

    public HealthAdviceResponse latest(Patient patient) {
        return mockHealthAdviceService.generate(contextService.load(patient));
    }

    public HealthAdviceResponse generate(Patient patient) {
        HealthAdviceContext context = contextService.load(patient);
        LlmCallResult modelResult = llmClientService.chat(promptBuilder.build(context));
        if (modelResult.success()) {
            HealthAdviceResponse parsed = responseParser.parse(modelResult.content());
            if (parsed != null) {
                return parsed;
            }
        }
        return mockHealthAdviceService.generate(context);
    }
}
