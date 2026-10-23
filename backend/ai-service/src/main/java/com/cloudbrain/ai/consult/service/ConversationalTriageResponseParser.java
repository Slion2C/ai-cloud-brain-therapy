package com.cloudbrain.ai.consult.service;

import com.cloudbrain.ai.consult.dto.ConversationalTriageResult;
import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ConversationalTriageResponseParser {

    private final ObjectMapper objectMapper;

    public ConversationalTriageResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ConversationalTriageResult parse(LlmCallResult callResult) {
        if (!callResult.success()) {
            return ConversationalTriageResult.failure(
                    callResult.errorMessage(), callResult.modelUsed(), callResult.model(), callResult.content());
        }
        return parse(callResult.content(), callResult.modelUsed(), callResult.model());
    }

    public ConversationalTriageResult parse(String rawContent, boolean modelUsed, String model) {
        try {
            String json = extractJson(rawContent);
            Map<String, Object> data = objectMapper.readValue(json, new TypeReference<>() {});
            String reply = stringValue(data.get("reply"));
            boolean ready = parseBoolean(data.get("ready"));

            if (!ready) {
                if (reply.isBlank()) {
                    return ConversationalTriageResult.failure(
                            "LLM 响应缺少 reply 字段", modelUsed, model, rawContent);
                }
                return ConversationalTriageResult.continueChat(reply, modelUsed, model, rawContent);
            }

            String departmentName = stringValue(data.get("departmentName"));
            String riskLevel = normalizeRiskLevel(stringValue(data.get("riskLevel")));
            String reason = stringValue(data.get("reason"));
            if (departmentName.isBlank() || riskLevel.isBlank() || reason.isBlank()) {
                return ConversationalTriageResult.failure(
                        "LLM 收尾响应缺少必要字段（departmentName/riskLevel/reason）",
                        modelUsed, model, rawContent);
            }
            return ConversationalTriageResult.finalResult(
                    reply.isBlank() ? "已为您完成初步分诊，请查看推荐结果。" : reply,
                    departmentName,
                    riskLevel,
                    reason,
                    suggestions(data.get("suggestions")),
                    modelUsed,
                    model,
                    rawContent
            );
        } catch (Exception exception) {
            return ConversationalTriageResult.failure(
                    "LLM 响应解析失败：" + exception.getMessage(), modelUsed, model, rawContent);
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

    private boolean parseBoolean(Object value) {
        if (value instanceof Boolean b) {
            return b;
        }
        return value != null && Boolean.parseBoolean(value.toString().trim());
    }

    private String normalizeRiskLevel(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        if (raw.contains("高")) return "高风险";
        if (raw.contains("中")) return "中风险";
        if (raw.contains("低")) return "低风险";
        return raw;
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
        return value.toString().isBlank() ? List.of() : List.of(value.toString());
    }
}
