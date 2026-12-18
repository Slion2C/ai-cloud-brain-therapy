package com.cloudbrain.ai.internal.service;

import com.cloudbrain.ai.llm.dto.LlmCallResult;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class MedicalRecordResponseParser {

    private final ObjectMapper objectMapper;

    public MedicalRecordResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ParseResult parse(LlmCallResult callResult) {
        if (!callResult.success()) {
            return ParseResult.failure(callResult.errorMessage(), callResult.model());
        }
        try {
            String json = extractJson(callResult.content());
            Map<String, Object> data = objectMapper.readValue(json, new TypeReference<>() {});
            Draft draft = new Draft(
                    str(data.get("chiefComplaint")),
                    str(data.get("presentIllness")),
                    str(data.get("pastHistory")),
                    str(data.get("physicalExam")),
                    str(data.get("diagnosis")),
                    str(data.get("treatmentAdvice"))
            );
            if (draft.diagnosis().isBlank() && draft.chiefComplaint().isBlank() && draft.treatmentAdvice().isBlank()) {
                return ParseResult.failure("LLM 响应缺少必要字段", callResult.model());
            }
            return ParseResult.success(draft, callResult.model());
        } catch (Exception ex) {
            return ParseResult.failure(
                    "LLM 响应解析失败：" + com.cloudbrain.common.security.SensitiveDataRedactor.redact(ex.getMessage()),
                    callResult.model());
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

    public record Draft(String chiefComplaint,
                        String presentIllness,
                        String pastHistory,
                        String physicalExam,
                        String diagnosis,
                        String treatmentAdvice) {
    }

    public record ParseResult(boolean success, Draft draft, String errorMessage, String model) {
        public static ParseResult success(Draft draft, String model) {
            return new ParseResult(true, draft, null, model);
        }

        public static ParseResult failure(String errorMessage, String model) {
            return new ParseResult(false, null, errorMessage, model);
        }
    }
}
