package com.cloudbrain.ai.functioncall.service;

import com.cloudbrain.ai.functioncall.dto.FunctionToolDefinition;
import com.cloudbrain.ai.functioncall.dto.RealToolCallResult;
import com.cloudbrain.ai.llm.service.PromptRedactor;
import com.cloudbrain.config.AiRagProperties;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OpenAiCompatibleToolCallingClient {

    private static final String SYSTEM_PROMPT = """
            你是医疗智能辅助工具调用助手，只能提供辅助建议，不能替代医生诊断。
            当用户问题需要业务数据时，必须优先调用提供的查询工具。
            工具只允许查询科室、医生、排队、药品风险和患者诊疗上下文，不能执行写操作。
            最终回答必须说明使用了哪些工具依据，并提醒关键诊疗结论需医生确认。
            """;

    private final AiRagProperties properties;
    private final RestClient restClient;

    public OpenAiCompatibleToolCallingClient(AiRagProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder.build();
    }

    @SuppressWarnings("unchecked")
    public RealToolCallResult callWithTools(String userPrompt,
                                            List<FunctionToolDefinition> toolDefinitions,
                                            ToolExecutor toolExecutor) {
        AiRagProperties.Llm llm = properties.getLlm();
        if (!llm.isEnabled()) {
            return RealToolCallResult.failure(llm.getModel(), "LLM 模型调用已禁用");
        }
        if (llm.getApiKey() == null || llm.getApiKey().isBlank()) {
            return RealToolCallResult.failure(llm.getModel(), "LLM API Key 未配置");
        }
        try {
            List<Map<String, Object>> messages = new ArrayList<>();
            messages.add(Map.of("role", "system", "content", SYSTEM_PROMPT));
            messages.add(Map.of("role", "user", "content", PromptRedactor.redact(userPrompt == null ? "" : userPrompt)));

            Map<String, Object> firstResponse = postChatCompletion(llm, messages, toolDefinitions);
            Map<String, Object> assistantMessage = extractAssistantMessage(firstResponse);
            List<RealToolCallResult.ModelToolCall> modelToolCalls = extractToolCalls(assistantMessage);
            if (modelToolCalls.isEmpty()) {
                String content = stringValue(assistantMessage.get("content"));
                return RealToolCallResult.success(llm.getModel(), false, content, List.of());
            }

            messages.add(assistantMessage);
            for (RealToolCallResult.ModelToolCall toolCall : modelToolCalls) {
                String result = toolExecutor.execute(toolCall.name(), toolCall.argumentsJson());
                messages.add(Map.of(
                        "role", "tool",
                        "tool_call_id", toolCall.id(),
                        "content", PromptRedactor.redact(result == null ? "" : result)
                ));
            }

            Map<String, Object> finalResponse = postChatCompletion(llm, messages, toolDefinitions);
            Map<String, Object> finalMessage = extractAssistantMessage(finalResponse);
            String content = stringValue(finalMessage.get("content"));
            return RealToolCallResult.success(llm.getModel(), true, content, modelToolCalls);
        } catch (Exception exception) {
            return RealToolCallResult.failure(llm.getModel(), "真实模型 Function Calling 调用失败：" + exception.getMessage());
        }
    }

    private Map<String, Object> postChatCompletion(AiRagProperties.Llm llm,
                                                   List<Map<String, Object>> messages,
                                                   List<FunctionToolDefinition> toolDefinitions) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", llm.getModel());
        body.put("messages", messages);
        body.put("temperature", 0.2);
        if (toolDefinitions != null && !toolDefinitions.isEmpty()) {
            body.put("tools", toolDefinitions.stream().map(this::toOpenAiTool).toList());
            body.put("tool_choice", "auto");
        }
        return restClient.post()
                .uri(llm.getBaseUrl() + "/chat/completions")
                .header("Authorization", "Bearer " + llm.getApiKey())
                .body(body)
                .retrieve()
                .body(Map.class);
    }

    private Map<String, Object> toOpenAiTool(FunctionToolDefinition definition) {
        Map<String, Object> function = new LinkedHashMap<>();
        function.put("name", definition.name());
        function.put("description", definition.description());
        function.put("parameters", definition.parameters());
        return Map.of("type", "function", "function", function);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractAssistantMessage(Map<String, Object> response) {
        if (response == null || !(response.get("choices") instanceof List<?> choices) || choices.isEmpty()) {
            return new HashMap<>();
        }
        Object firstChoice = choices.get(0);
        if (!(firstChoice instanceof Map<?, ?> choice)) {
            return new HashMap<>();
        }
        Object message = choice.get("message");
        if (message instanceof Map<?, ?> messageMap) {
            return new LinkedHashMap<>((Map<String, Object>) messageMap);
        }
        return new HashMap<>();
    }

    @SuppressWarnings("unchecked")
    private List<RealToolCallResult.ModelToolCall> extractToolCalls(Map<String, Object> assistantMessage) {
        Object toolCallsObject = assistantMessage.get("tool_calls");
        if (!(toolCallsObject instanceof List<?> rawToolCalls)) {
            return List.of();
        }
        List<RealToolCallResult.ModelToolCall> toolCalls = new ArrayList<>();
        for (Object rawToolCall : rawToolCalls) {
            if (!(rawToolCall instanceof Map<?, ?> toolCallMap)) {
                continue;
            }
            Object functionObject = toolCallMap.get("function");
            if (!(functionObject instanceof Map<?, ?> functionMap)) {
                continue;
            }
            toolCalls.add(new RealToolCallResult.ModelToolCall(
                    stringValue(toolCallMap.get("id")),
                    stringValue(functionMap.get("name")),
                    stringValue(functionMap.get("arguments"))
            ));
        }
        return toolCalls;
    }

    private String stringValue(Object value) {
        return value == null ? "" : value.toString();
    }

    @FunctionalInterface
    public interface ToolExecutor {
        String execute(String toolName, String argumentsJson);
    }
}
