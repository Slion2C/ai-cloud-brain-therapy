package com.cloudbrain.clinicalai.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class ClinicalResultAiResponseParser {

    private final ObjectMapper objectMapper;

    public ClinicalResultAiResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String parse(String rawContent) {
        try {
            Map<String, Object> data = objectMapper.readValue(extractJson(rawContent), new TypeReference<>() {
            });
            Object interpretation = data.get("aiInterpretation");
            if (interpretation == null || interpretation.toString().isBlank()) {
                return "";
            }
            return interpretation.toString().trim();
        } catch (Exception exception) {
            return "";
        }
    }

    private String extractJson(String rawContent) {
        if (rawContent == null) {
            return "{}";
        }
        String content = rawContent.trim();
        int fencedStart = content.indexOf("```");
        if (fencedStart >= 0) {
            int jsonStart = content.indexOf('{', fencedStart);
            int fencedEnd = content.lastIndexOf("```");
            if (jsonStart >= 0 && fencedEnd > jsonStart) {
                return content.substring(jsonStart, fencedEnd).trim();
            }
        }
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return content.substring(start, end + 1);
        }
        return content;
    }
}
