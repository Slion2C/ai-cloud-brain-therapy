package com.cloudbrain.ai.llm.service;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.cloudbrain.ai.llm.dto.TriageAiResult;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class TriageAiResponseParser {

    private final ObjectMapper objectMapper;

    public TriageAiResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public TriageAiResult parse(LlmCallResult callResult) {
        if (!callResult.success()) {
            return TriageAiResult.failure(callResult.errorMessage(), callResult.modelUsed(), callResult.model(), callResult.content());
        }
        return parse(callResult.content(), callResult.modelUsed(), callResult.model());
    }

    public TriageAiResult parse(String rawContent, boolean modelUsed, String model) {
        try {
            String json = extractJson(rawContent);
            Map<String, Object> data = objectMapper.readValue(json, new TypeReference<>() {
            });
            String departmentName = stringValue(data.get("departmentName"));
            String riskLevel = stringValue(data.get("riskLevel"));
            String reason = stringValue(data.get("reason"));
            if (departmentName.isBlank() || riskLevel.isBlank() || reason.isBlank()) {
                return TriageAiResult.failure("LLM 响应缺少必要字段", modelUsed, model, rawContent);
            }
            return TriageAiResult.success(
                    departmentName,
                    riskLevel,
                    reason,
                    suggestions(data.get("suggestions")),
                    modelUsed,
                    model,
                    rawContent
            );
        } catch (Exception exception) {
            return TriageAiResult.failure("LLM 响应解析失败：" + exception.getMessage(), modelUsed, model, rawContent);
        }
    }

    private String extractJson(String rawContent) {
        if (rawContent == null) {
            return "";
        }
        String text = rawContent.trim();
        int fenceStart = text.indexOf("```");
        if (fenceStart >= 0) {
            int contentStart = text.indexOf('\n', fenceStart);
            int fenceEnd = text.indexOf("```", contentStart + 1);
            if (contentStart >= 0 && fenceEnd > contentStart) {
                return text.substring(contentStart + 1, fenceEnd).trim();
            }
        }
        int objectStart = text.indexOf('{');
        int objectEnd = text.lastIndexOf('}');
        if (objectStart >= 0 && objectEnd > objectStart) {
            return text.substring(objectStart, objectEnd + 1);
        }
        return text;
    }

    private String stringValue(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    private List<String> suggestions(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            List<String> result = new ArrayList<>();
            for (Object item : list) {
                if (item != null && !item.toString().isBlank()) {
                    result.add(item.toString());
                }
            }
            return result;
        }
        if (value.toString().isBlank()) {
            return List.of();
        }
        return List.of(value.toString());
    }
}
