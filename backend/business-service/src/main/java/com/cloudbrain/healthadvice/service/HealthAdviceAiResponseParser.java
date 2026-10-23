package com.cloudbrain.healthadvice.service;

import com.cloudbrain.healthadvice.dto.HealthAdviceResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Component
public class HealthAdviceAiResponseParser {

    private final ObjectMapper objectMapper;

    public HealthAdviceAiResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public HealthAdviceResponse parse(String rawContent) {
        try {
            Map<String, Object> data = objectMapper.readValue(extractJson(rawContent), new TypeReference<>() {
            });
            List<String> dietAdvice = stringList(data.get("dietAdvice"));
            List<String> lifestyleAdvice = stringList(data.get("lifestyleAdvice"));
            List<String> exerciseAdvice = stringList(data.get("exerciseAdvice"));
            List<String> medicationNotes = stringList(data.get("medicationNotes"));
            String followUpReminder = stringValue(data.get("followUpReminder"));
            String basisSummary = stringValue(data.get("basisSummary"));

            if (dietAdvice.isEmpty()
                    || lifestyleAdvice.isEmpty()
                    || exerciseAdvice.isEmpty()
                    || medicationNotes.isEmpty()
                    || followUpReminder.isBlank()) {
                return null;
            }
            return new HealthAdviceResponse(
                    dietAdvice,
                    lifestyleAdvice,
                    exerciseAdvice,
                    medicationNotes,
                    followUpReminder,
                    basisSummary.isBlank() ? "基于最近病历、处方和检查结果生成。" : basisSummary,
                    true,
                    false,
                    LocalDateTime.now()
            );
        } catch (Exception exception) {
            return null;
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

    private List<String> stringList(Object value) {
        if (!(value instanceof List<?> list)) {
            return List.of();
        }
        return list.stream()
                .filter(item -> item != null && !item.toString().isBlank())
                .map(Object::toString)
                .limit(6)
                .toList();
    }

    private String stringValue(Object value) {
        return value == null ? "" : value.toString();
    }
}
