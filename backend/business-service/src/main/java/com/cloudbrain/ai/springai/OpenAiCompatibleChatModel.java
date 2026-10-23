package com.cloudbrain.ai.springai;

import com.cloudbrain.config.AiRagProperties;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class OpenAiCompatibleChatModel implements ChatModel {

    private final AiRagProperties properties;
    private final RestClient restClient;

    public OpenAiCompatibleChatModel(AiRagProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder.build();
    }

    @Override
    @SuppressWarnings("unchecked")
    public ChatResponse call(Prompt prompt) {
        AiRagProperties.Llm llm = properties.getLlm();
        Map<String, Object> response = restClient.post()
                .uri(llm.getBaseUrl() + "/chat/completions")
                .header("Authorization", "Bearer " + llm.getApiKey())
                .body(Map.of(
                        "model", llm.getModel(),
                        "messages", toMessages(prompt),
                        "temperature", 0.2
                ))
                .retrieve()
                .body(Map.class);
        String content = extractContent(response);
        return new ChatResponse(List.of(new Generation(new AssistantMessage(content == null ? "" : content))));
    }

    @Override
    public ChatOptions getDefaultOptions() {
        return ChatOptions.builder().model(properties.getLlm().getModel()).temperature(0.2).build();
    }

    private List<Map<String, String>> toMessages(Prompt prompt) {
        return prompt.getInstructions().stream()
                .map(message -> Map.of(
                        "role", toOpenAiRole(message),
                        "content", message.getText() == null ? "" : message.getText()
                ))
                .toList();
    }

    private String toOpenAiRole(Message message) {
        String type = message.getMessageType().getValue().toLowerCase(Locale.ROOT);
        if ("assistant".equals(type) || "system".equals(type) || "user".equals(type)) {
            return type;
        }
        return "user";
    }

    private String extractContent(Map<String, Object> response) {
        if (response == null || !(response.get("choices") instanceof List<?> choices) || choices.isEmpty()) {
            return null;
        }
        Object firstChoice = choices.get(0);
        if (!(firstChoice instanceof Map<?, ?> choice)) {
            return null;
        }
        Object messageObject = choice.get("message");
        if (messageObject instanceof Map<?, ?> message && message.get("content") != null) {
            return message.get("content").toString();
        }
        Object textObject = choice.get("text");
        return textObject == null ? null : textObject.toString();
    }
}
