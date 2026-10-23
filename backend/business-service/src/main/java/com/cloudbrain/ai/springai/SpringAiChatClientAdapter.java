package com.cloudbrain.ai.springai;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.config.AiRagProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
public class SpringAiChatClientAdapter implements CloudBrainChatClient {

    private static final String SYSTEM_PROMPT = "你是医疗智能辅助助手，只能提供辅助建议，不能替代医生诊断。";

    private final AiRagProperties properties;
    private final ChatClient chatClient;
    private final AiCallLogService aiCallLogService;

    public SpringAiChatClientAdapter(AiRagProperties properties,
                                     OpenAiCompatibleChatModel chatModel,
                                     AiCallLogService aiCallLogService) {
        this.properties = properties;
        this.chatClient = ChatClient.create(chatModel);
        this.aiCallLogService = aiCallLogService;
    }

    @Override
    public LlmCallResult chat(String prompt) {
        long startedAt = System.currentTimeMillis();
        AiRagProperties.Llm llm = properties.getLlm();
        if (!llm.isEnabled()) {
            return failure(startedAt, llm.getModel(), false, prompt, "LLM 模型调用已禁用");
        }
        if (llm.getApiKey() == null || llm.getApiKey().isBlank()) {
            return failure(startedAt, llm.getModel(), false, prompt, "LLM API Key 未配置");
        }
        try {
            String content = chatClient.prompt()
                    .system(SYSTEM_PROMPT)
                    .user(prompt)
                    .call()
                    .content();
            if (content == null || content.isBlank()) {
                return failure(startedAt, llm.getModel(), true, prompt, "LLM 响应为空");
            }
            log(startedAt, llm.getModel(), true, prompt, content, null);
            return LlmCallResult.success(llm.getModel(), content);
        } catch (Exception exception) {
            return failure(startedAt, llm.getModel(), true, prompt, "Spring AI ChatClient 调用失败：" + exception.getMessage());
        }
    }

    private LlmCallResult failure(long startedAt, String model, boolean modelUsed, String prompt, String errorMessage) {
        log(startedAt, model, modelUsed, prompt, null, errorMessage);
        return LlmCallResult.failure(model, modelUsed, errorMessage);
    }

    private void log(long startedAt,
                     String model,
                     boolean modelUsed,
                     String requestSummary,
                     String responseSummary,
                     String errorMessage) {
        aiCallLogService.log(
                "LLM_CHAT",
                model,
                modelUsed,
                !modelUsed,
                false,
                requestSummary,
                responseSummary,
                errorMessage,
                System.currentTimeMillis() - startedAt
        );
    }
}
