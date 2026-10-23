package com.cloudbrain.medicalrecord.service;

import com.cloudbrain.medicalrecord.dto.MedicalRecordDraftResponse;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;

@Component
public class MedicalRecordAiResponseParser {

    private final ObjectMapper objectMapper;

    public MedicalRecordAiResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Optional<MedicalRecordDraftResponse> parse(String content,
                                                      Long consultationId,
                                                      Long registrationId,
                                                      Long patientId,
                                                      String patientName,
                                                      Integer age,
                                                      String gender) {
        if (content == null || content.isBlank()) {
            return Optional.empty();
        }
        try {
            String json = extractJson(content);
            Map<String, Object> map = objectMapper.readValue(json, new TypeReference<>() {
            });
            String chiefComplaint = get(map, "chiefComplaint");
            String presentIllness = get(map, "presentIllness");
            String pastHistory = get(map, "pastHistory");
            String physicalExam = get(map, "physicalExam");
            String diagnosis = get(map, "diagnosis");
            String treatmentAdvice = get(map, "treatmentAdvice");
            if (isBlank(chiefComplaint) || isBlank(diagnosis)) {
                return Optional.empty();
            }
            return Optional.of(new MedicalRecordDraftResponse(
                    consultationId,
                    registrationId,
                    patientId,
                    patientName,
                    age,
                    gender,
                    chiefComplaint,
                    presentIllness,
                    pastHistory,
                    physicalExam,
                    diagnosis,
                    treatmentAdvice,
                    true,
                    false
            ));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    private String extractJson(String content) {
        String trimmed = content.trim();
        int fenceStart = trimmed.indexOf("```");
        if (fenceStart >= 0) {
            int jsonStart = trimmed.indexOf('{', fenceStart);
            int fenceEnd = trimmed.indexOf("```", fenceStart + 3);
            if (jsonStart >= 0 && fenceEnd > jsonStart) {
                return trimmed.substring(jsonStart, fenceEnd).trim();
            }
        }
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1);
        }
        return trimmed;
    }

    private String get(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value == null ? "" : value.toString();
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
