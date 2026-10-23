package com.cloudbrain.ai.springai;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.log.service.AiCallLogService;
import com.cloudbrain.config.AiRagProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;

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
        String apiKey = llm.getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            return failure(startedAt, llm.getModel(), false, prompt,
                    "LLM API Key 未配置：当前为空，请在 AI 管理中心填写真实密钥");
        }
        if (isPlaceholder(apiKey)) {
            return failure(startedAt, llm.getModel(), false, prompt,
                    "LLM API Key 未配置：当前仍是示例占位值，请替换为真实密钥");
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
        } catch (LlmProviderException exception) {
            return failure(startedAt, llm.getModel(), true, prompt, exception.getMessage());
        } catch (ResourceAccessException exception) {
            return failure(startedAt, llm.getModel(), true, prompt,
                    "模型服务网络连接失败，请检查 Base URL 和网络连接");
        } catch (RestClientException exception) {
            return failure(startedAt, llm.getModel(), true, prompt,
                    "模型服务调用失败，请检查 Base URL 和网络连接");
        } catch (Exception exception) {
            return failure(startedAt, llm.getModel(), true, prompt,
                    "模型调用异常，请查看 AI 运行监控");
        }
    }

    private boolean isPlaceholder(String apiKey) {
        String normalized = apiKey.trim().toLowerCase();
        return normalized.equals("your_siliconflow_api_key")
                || normalized.equals("your-siliconflow-api-key")
                || normalized.equals("your_api_key")
                || normalized.equals("your-api-key")
                || normalized.contains("placeholder")
                || normalized.contains("change-me")
                || normalized.contains("changeme")
                || normalized.contains("replace-me")
                || normalized.contains("api_key_here")
                || normalized.contains("api-key-here");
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
