package com.cloudbrain.healthadvice.service;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.service.LlmClientService;
import com.cloudbrain.ai.llm.service.PromptRedactor;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.healthadvice.dto.HealthAdviceResponse;
import com.cloudbrain.patient.domain.Patient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Arrays;

@Service
public class HealthAdviceService {

    private static final Logger log = LoggerFactory.getLogger(HealthAdviceService.class);

    private final HealthAdviceContextService contextService;
    private final MockHealthAdviceService mockHealthAdviceService;
    private final HealthAdvicePromptBuilder promptBuilder;
    private final LlmClientService llmClientService;
    private final HealthAdviceAiResponseParser responseParser;
    private final AiCallLogService aiCallLogService;

    public HealthAdviceService(HealthAdviceContextService contextService,
                               MockHealthAdviceService mockHealthAdviceService,
                               HealthAdvicePromptBuilder promptBuilder,
                               LlmClientService llmClientService,
                               HealthAdviceAiResponseParser responseParser,
                               AiCallLogService aiCallLogService) {
        this.contextService = contextService;
        this.mockHealthAdviceService = mockHealthAdviceService;
        this.promptBuilder = promptBuilder;
        this.llmClientService = llmClientService;
        this.responseParser = responseParser;
        this.aiCallLogService = aiCallLogService;
    }

    public HealthAdviceResponse latest(Patient patient) {
        // 患者端"最新健康建议"读取入口，与 generate 共用同一条 LLM 真调路径，
        // 模型不可用时统一降级到 mock，避免出现 latest=mock、generate=真调的双路径。
        return generate(patient);
    }

    public HealthAdviceResponse generate(Patient patient) {
        long startedAt = System.currentTimeMillis();
        HealthAdviceContext context = contextService.load(patient);
        String prompt = PromptRedactor.redact(
                promptBuilder.build(context, mockHealthAdviceService.ruleText(context)),
                Arrays.asList(patient.getName(), patient.getPhone(), patient.getUsername())
        );
        LlmCallResult modelResult = llmClientService.chat(prompt);
        if (modelResult.success()) {
            HealthAdviceResponse parsed = responseParser.parse(modelResult.content());
            if (parsed != null) {
                aiCallLogService.log(
                        "HEALTH_ADVICE",
                        modelResult.model(),
                        true,
                        false,
                        false,
                        "patientId=" + patient.getId(),
                        "LLM 建议 · 饮食 " + parsed.dietAdvice().size()
                                + " · 生活 " + parsed.lifestyleAdvice().size()
                                + " · 运动 " + parsed.exerciseAdvice().size(),
                        null,
                        System.currentTimeMillis() - startedAt
                );
                // The model wrote the text; the rules that match the same records are shown as the reference basis.
                return parsed.withReferences(mockHealthAdviceService.references(context));
            }
            log.warn("[HealthAdvice] LLM 返回但解析失败，rawLength={}",
                    modelResult.content() == null ? 0 : modelResult.content().length());
        } else {
            log.warn("[HealthAdvice] LLM 调用失败：{}", modelResult.errorMessage());
        }
        HealthAdviceResponse fallback = mockHealthAdviceService.generate(context);
        aiCallLogService.log(
                "HEALTH_ADVICE",
                modelResult.model(),
                false,
                true,
                false,
                "patientId=" + patient.getId(),
                "降级到本地规则",
                modelResult.success() ? "LLM 响应解析失败" : modelResult.errorMessage(),
                System.currentTimeMillis() - startedAt
        );
        return fallback;
    }
}
