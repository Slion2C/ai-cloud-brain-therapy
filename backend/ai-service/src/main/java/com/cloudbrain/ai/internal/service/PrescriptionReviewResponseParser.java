package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.internal.dto.InternalAiPrescriptionCheckResponse;
import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class PrescriptionReviewResponseParser {

    private final ObjectMapper objectMapper;

    public PrescriptionReviewResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ParseResult parse(LlmCallResult callResult) {
        if (!callResult.success()) {
            return ParseResult.failure(callResult.errorMessage(), callResult.modelUsed(), callResult.model());
        }
        try {
            String json = extractJson(callResult.content());
            Map<String, Object> data = objectMapper.readValue(json, new TypeReference<>() {});
            String riskLevel = normalizeRiskLevel(str(data.get("riskLevel")));
            String reviewResult = str(data.get("reviewResult"));
            String reviewSuggestion = str(data.get("reviewSuggestion"));
            if (riskLevel.isBlank() || reviewResult.isBlank() || reviewSuggestion.isBlank()) {
                return ParseResult.failure("LLM 响应缺少必要字段", callResult.modelUsed(), callResult.model());
            }
            List<InternalAiPrescriptionCheckResponse.Interaction> interactions =
                    parseInteractions(data.get("interactions"));
            List<InternalAiPrescriptionCheckResponse.AllergyRisk> allergyRisks =
                    parseAllergyRisks(data.get("allergyRisks"));
            Boolean allowSubmitRaw = data.get("allowSubmit") instanceof Boolean b ? b : null;
            boolean allowSubmit = allowSubmitRaw != null
                    ? allowSubmitRaw
                    : !"高风险".equals(riskLevel);
            return ParseResult.success(new InternalAiPrescriptionCheckResponse(
                    riskLevel,
                    reviewResult,
                    reviewSuggestion,
                    interactions,
                    allergyRisks,
                    callResult.modelUsed(),
                    false,
                    allowSubmit
            ), callResult.model());
        } catch (Exception ex) {
            return ParseResult.failure("LLM 响应解析失败：" + ex.getMessage(),
                    callResult.modelUsed(), callResult.model());
        }
    }

    private String extractJson(String raw) {
        if (raw == null) return "";
        String text = raw.trim();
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

    private String str(Object v) {
        return v == null ? "" : v.toString().trim();
    }

    private String normalizeRiskLevel(String raw) {
        if (raw == null || raw.isBlank()) return "";
        if (raw.contains("高")) return "高风险";
        if (raw.contains("中")) return "中风险";
        if (raw.contains("低")) return "低风险";
        return raw;
    }

    private List<InternalAiPrescriptionCheckResponse.Interaction> parseInteractions(Object value) {
        List<InternalAiPrescriptionCheckResponse.Interaction> out = new ArrayList<>();
        if (!(value instanceof List<?> list)) return out;
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> map)) continue;
            String severity = normalizeSeverity(str(map.get("severity")));
            String description = str(map.get("description"));
            if (description.isBlank()) continue;
            out.add(new InternalAiPrescriptionCheckResponse.Interaction(severity, description));
        }
        return out;
    }

    private List<InternalAiPrescriptionCheckResponse.AllergyRisk> parseAllergyRisks(Object value) {
        List<InternalAiPrescriptionCheckResponse.AllergyRisk> out = new ArrayList<>();
        if (!(value instanceof List<?> list)) return out;
        for (Object item : list) {
            if (!(item instanceof Map<?, ?> map)) continue;
            String drugName = str(map.get("drugName"));
            String allergen = str(map.get("allergen"));
            String description = str(map.get("description"));
            if (drugName.isBlank() && allergen.isBlank() && description.isBlank()) continue;
            out.add(new InternalAiPrescriptionCheckResponse.AllergyRisk(drugName, allergen, description));
        }
        return out;
    }

    private String normalizeSeverity(String raw) {
        if (raw == null || raw.isBlank()) return "low";
        String s = raw.toLowerCase();
        if (s.contains("high") || s.contains("高")) return "high";
        if (s.contains("mid") || s.contains("中") || s.contains("medium")) return "mid";
        return "low";
    }

    public record ParseResult(boolean success,
                              InternalAiPrescriptionCheckResponse response,
                              String errorMessage,
                              boolean modelUsed,
                              String model) {
        public static ParseResult success(InternalAiPrescriptionCheckResponse response, String model) {
            return new ParseResult(true, response, null, true, model);
        }

        public static ParseResult failure(String errorMessage, boolean modelUsed, String model) {
            return new ParseResult(false, null, errorMessage, modelUsed, model);
        }
    }
}
