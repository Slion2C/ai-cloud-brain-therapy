package com.cloudbrain.ai.springai;

import com.cloudbrain.config.AiRagProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.util.StreamUtils;

import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class OpenAiCompatibleChatModel implements ChatModel {

    private final AiRagProperties properties;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public OpenAiCompatibleChatModel(AiRagProperties properties,
                                     RestClient.Builder restClientBuilder,
                                     ObjectMapper objectMapper) {
        this.properties = properties;
        this.restClient = restClientBuilder.build();
        this.objectMapper = objectMapper;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        AiRagProperties.Llm llm = properties.getLlm();
        String rawResponse;
        try {
            rawResponse = restClient.post()
                    .uri(llm.getBaseUrl() + "/chat/completions")
                    .header("Authorization", "Bearer " + llm.getApiKey())
                    .header("Accept", "application/json")
                    .body(Map.of(
                            "model", llm.getModel(),
                            "messages", toMessages(prompt),
                            "temperature", 0.2
                    ))
                    .exchange((request, response) ->
                            readResponse(response, llm.getApiKey()));
        } catch (HttpStatusCodeException exception) {
            throw providerHttpException(exception, llm.getApiKey());
        } catch (ResourceAccessException exception) {
            if (isTimeout(exception)) {
                throw new LlmProviderException(
                        LlmProviderException.Kind.TIMEOUT,
                        "模型服务响应超时（已超过 " + llm.getTimeoutSeconds() + " 秒），请检查网络或调整超时设置",
                        exception
                );
            }
            throw new LlmProviderException(
                    LlmProviderException.Kind.NETWORK,
                    "模型服务网络连接失败，请检查 Base URL 和网络连接",
                    exception
            );
        } catch (RestClientException exception) {
            throw new LlmProviderException(
                    LlmProviderException.Kind.NETWORK,
                    "模型服务调用失败，请检查 Base URL 和网络连接",
                    exception
            );
        }

        return new ChatResponse(List.of(
                new Generation(new AssistantMessage(extractContent(rawResponse, llm.getApiKey())))
        ));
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

    private String extractContent(String rawResponse, String apiKey) {
        if (rawResponse == null || rawResponse.isBlank()) {
            throw new LlmProviderException(
                    LlmProviderException.Kind.EMPTY_RESPONSE,
                    "模型服务返回为空"
            );
        }

        rawResponse = stripBom(rawResponse).trim();
        final JsonNode response;
        try {
            response = objectMapper.readTree(rawResponse);
        } catch (JsonProcessingException exception) {
            String fallback = extractNonJsonContent(rawResponse, apiKey);
            if (fallback != null && !fallback.isBlank()) {
                return fallback;
            }
            JsonNode embedded = embeddedJson(rawResponse);
            if (embedded != null) {
                return extractContentNode(embedded, apiKey);
            }
            throw new LlmProviderException(
                    LlmProviderException.Kind.RESPONSE_FORMAT,
                    looksLikeHtml(rawResponse)
                            ? "模型服务返回了非 JSON 页面，请检查 Base URL、供应商网关或网络代理"
                            : "模型服务返回内容不是有效 JSON（响应形态：" + responseShape(rawResponse, apiKey) + "）",
                    exception
            );
        }

        return extractContentNode(response, apiKey);
    }

    private String extractContentNode(JsonNode response, String apiKey) {
        String providerError = providerError(response, apiKey);
        if (providerError != null) {
            throw new LlmProviderException(
                    LlmProviderException.Kind.HTTP,
                    "模型服务返回错误：" + providerError
            );
        }

        JsonNode choices = response.path("choices");
        if (!choices.isArray() || choices.isEmpty()) {
            throw new LlmProviderException(
                    LlmProviderException.Kind.RESPONSE_FORMAT,
                    "模型服务响应格式错误：缺少 choices"
            );
        }

        JsonNode firstChoice = choices.get(0);
        String content = extractText(firstChoice.path("message").path("content"));
        if (content == null || content.isBlank()) {
            content = extractText(firstChoice.path("text"));
        }
        if (content == null || content.isBlank()) {
            throw new LlmProviderException(
                    LlmProviderException.Kind.EMPTY_RESPONSE,
                    "模型服务未返回解读正文"
            );
        }
        return content;
    }

    private String stripBom(String value) {
        return value != null && !value.isEmpty() && value.charAt(0) == '\uFEFF'
                ? value.substring(1)
                : value;
    }

    private JsonNode embeddedJson(String value) {
        int start = value.indexOf('{');
        int end = value.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return null;
        }
        try {
            return objectMapper.readTree(value.substring(start, end + 1));
        } catch (JsonProcessingException ignored) {
            return null;
        }
    }

    private String extractNonJsonContent(String rawResponse, String apiKey) {
        String trimmed = rawResponse == null ? "" : rawResponse.trim();
        if (trimmed.isBlank() || looksLikeHtml(trimmed)) {
            return null;
        }
        if (trimmed.contains("data:") || trimmed.startsWith("event:")) {
            return extractSseContent(trimmed, apiKey);
        }
        String lineContent = extractJsonLines(trimmed);
        if (lineContent != null && !lineContent.isBlank()) {
            return lineContent;
        }
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return null;
        }
        return sanitize(trimmed, apiKey);
    }

    private String extractSseContent(String rawResponse, String apiKey) {
        StringBuilder content = new StringBuilder();
        for (String line : rawResponse.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.startsWith("data:")) {
                continue;
            }
            String data = trimmed.substring("data:".length()).trim();
            if (data.isBlank() || "[DONE]".equals(data)) {
                continue;
            }
            try {
                JsonNode node = objectMapper.readTree(data);
                String part = extractText(node.path("choices").path(0).path("delta").path("content"));
                if (part == null || part.isBlank()) {
                    part = extractText(node.path("choices").path(0).path("message").path("content"));
                }
                if (part == null || part.isBlank()) {
                    part = extractText(node.path("choices").path(0).path("text"));
                }
                if (part != null && !part.isBlank()) {
                    content.append(part);
                }
            } catch (JsonProcessingException ignored) {
                content.append(data);
            }
        }
        String text = sanitize(content.toString(), apiKey);
        return text.isBlank() ? null : text;
    }

    private String extractJsonLines(String rawResponse) {
        StringBuilder content = new StringBuilder();
        boolean parsed = false;
        for (String line : rawResponse.split("\\R")) {
            String candidate = line.trim();
            if (candidate.isBlank() || candidate.startsWith("event:") || candidate.startsWith("id:")) {
                continue;
            }
            try {
                JsonNode node = objectMapper.readTree(candidate);
                String part = extractText(node.path("choices").path(0).path("message").path("content"));
                if (part == null || part.isBlank()) {
                    part = extractText(node.path("choices").path(0).path("delta").path("content"));
                }
                if (part == null || part.isBlank()) {
                    part = extractText(node.path("choices").path(0).path("text"));
                }
                if (part != null && !part.isBlank()) {
                    content.append(part);
                    parsed = true;
                }
            } catch (JsonProcessingException ignored) {
                // Try the next line; the final error reports only the response shape.
            }
        }
        return parsed ? content.toString() : null;
    }

    private String responseShape(String rawResponse, String apiKey) {
        if (rawResponse == null || rawResponse.isEmpty()) {
            return "空响应";
        }
        char first = rawResponse.charAt(0);
        char last = rawResponse.charAt(rawResponse.length() - 1);
        return "长度=" + rawResponse.length() + "，首字符=" + printable(first) + "，尾字符=" + printable(last);
    }

    private String printable(char value) {
        return switch (value) {
            case '\r' -> "\\r";
            case '\n' -> "\\n";
            case '\t' -> "\\t";
            default -> String.valueOf(value);
        };
    }

    private boolean looksLikeHtml(String value) {
        String trimmed = value == null ? "" : value.stripLeading().toLowerCase(Locale.ROOT);
        return trimmed.startsWith("<!doctype html")
                || trimmed.startsWith("<html")
                || trimmed.startsWith("<head")
                || trimmed.startsWith("<body");
    }

    private String extractText(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        if (node.isTextual() || node.isNumber() || node.isBoolean()) {
            return node.asText();
        }
        if (node.isArray()) {
            StringBuilder text = new StringBuilder();
            for (JsonNode part : node) {
                String value = extractText(part.isObject() ? firstTextNode(part) : part);
                if (value != null && !value.isBlank()) {
                    text.append(value);
                }
            }
            return text.toString();
        }
        return null;
    }

    private JsonNode firstTextNode(JsonNode object) {
        JsonNode text = object.get("text");
        if (text != null) {
            return text;
        }
        JsonNode content = object.get("content");
        return content == null ? object.get("value") : content;
    }

    private String providerError(JsonNode response, String apiKey) {
        JsonNode error = response.path("error");
        String message = null;
        if (error.isTextual()) {
            message = error.asText();
        } else if (error.isObject()) {
            message = firstNonBlank(
                    textValue(error.get("message")),
                    textValue(error.get("detail")),
                    textValue(error.get("code"))
            );
        }
        if (message == null) {
            message = textValue(response.get("message"));
        }
        if (message == null || message.isBlank()) {
            return null;
        }
        return sanitize(message, apiKey);
    }

    private String textValue(JsonNode node) {
        return node == null || node.isNull() || !node.isValueNode() ? null : node.asText();
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private LlmProviderException providerHttpException(HttpStatusCodeException exception, String apiKey) {
        String responseBody = exception.getResponseBodyAsString();
        return providerHttpException(exception.getStatusCode().value(), responseBody, apiKey, exception);
    }

    private LlmProviderException providerHttpException(int status,
                                                       String responseBody,
                                                       String apiKey,
                                                       Throwable cause) {
        String detail = null;
        if (responseBody != null && !responseBody.isBlank()) {
            try {
                detail = providerError(objectMapper.readTree(responseBody), apiKey);
            } catch (JsonProcessingException ignored) {
                // The HTTP status is enough when the provider body is not JSON.
            }
        }

        LlmProviderException.Kind kind = switch (status) {
            case 401, 403 -> LlmProviderException.Kind.AUTHENTICATION;
            case 429 -> LlmProviderException.Kind.RATE_LIMIT;
            default -> LlmProviderException.Kind.HTTP;
        };
        String message = switch (status) {
            case 401, 403 -> "模型服务拒绝访问（HTTP " + status + "）";
            case 404 -> "模型接口或模型不存在（HTTP 404）";
            case 429 -> "模型服务限流或配额不足（HTTP 429）";
            case 400, 413, 422 -> "模型服务未接受请求（HTTP " + status + "）";
            default -> status >= 500
                    ? "模型服务端返回错误（HTTP " + status + "）"
                    : "模型服务请求失败（HTTP " + status + "）";
        };
        if (detail != null && !detail.isBlank()) {
            message += "：" + detail;
        }
        return new LlmProviderException(kind, message, cause);
    }

    private String readResponse(org.springframework.http.client.ClientHttpResponse response,
                                String apiKey) throws IOException {
        String body = StreamUtils.copyToString(response.getBody(), StandardCharsets.UTF_8);
        if (response.getStatusCode().isError()) {
            throw providerHttpException(response.getStatusCode().value(), body, apiKey, null);
        }
        return body;
    }

    private boolean isTimeout(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            String name = current.getClass().getName().toLowerCase(Locale.ROOT);
            if (name.contains("timeout") || name.contains("timedout")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private String sanitize(String value, String apiKey) {
        String sanitized = value == null ? "" : value;
        if (apiKey != null && !apiKey.isBlank()) {
            sanitized = sanitized.replace(apiKey, "[已隐藏]");
        }
        sanitized = sanitized.replaceAll("(?i)bearer\\s+\\S+", "Bearer [已隐藏]");
        sanitized = sanitized.replaceAll("(?i)sk-[A-Za-z0-9_-]{8,}", "sk-[已隐藏]");
        sanitized = sanitized.replaceAll("\\s+", " ").trim();
        return sanitized.length() > 240 ? sanitized.substring(0, 240) + "…" : sanitized;
    }
}
