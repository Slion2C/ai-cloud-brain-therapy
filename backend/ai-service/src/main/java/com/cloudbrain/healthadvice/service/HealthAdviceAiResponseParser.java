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

    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(HealthAdviceAiResponseParser.class);

    private final ObjectMapper objectMapper;

    public HealthAdviceAiResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public HealthAdviceResponse parse(String rawContent) {
        try {
            String json = extractJson(rawContent);
            Map<String, Object> data = objectMapper.readValue(json, new TypeReference<>() {
            });
            List<String> dietAdvice = stringList(data.get("dietAdvice"));
            List<String> lifestyleAdvice = stringList(data.get("lifestyleAdvice"));
            List<String> exerciseAdvice = stringList(data.get("exerciseAdvice"));
            List<String> medicationNotes = stringList(data.get("medicationNotes"));
            String followUpReminder = stringValue(data.get("followUpReminder"));
            String basisSummary = stringValue(data.get("basisSummary"));

            // 允许 medicationNotes 为空（有些患者暂无处方），只要求前三大类和随访提醒存在。
            if (dietAdvice.isEmpty()
                    || lifestyleAdvice.isEmpty()
                    || exerciseAdvice.isEmpty()
                    || followUpReminder.isBlank()) {
                log.warn("[HealthAdvice.parse] JSON 字段缺失: diet={} lifestyle={} exercise={} med={} follow={} raw={}",
                        dietAdvice.size(), lifestyleAdvice.size(), exerciseAdvice.size(),
                        medicationNotes.size(), followUpReminder.isBlank() ? "blank" : "ok",
                        truncate(rawContent, 400));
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
            log.warn("[HealthAdvice.parse] JSON 解析异常: {} raw={}", exception.getMessage(), truncate(rawContent, 400));
            return null;
        }
    }

    private String truncate(String value, int max) {
        if (value == null) return "null";
        return value.length() <= max ? value : value.substring(0, max) + "...";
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
