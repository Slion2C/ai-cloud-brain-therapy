package com.cloudbrain.triage.dto;

import com.cloudbrain.triage.domain.TriageResult;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;

public record TriageResultResponse(
        Long triageId,
        String status,
        String symptomDescription,
        String duration,
        Integer age,
        String gender,
        Boolean fever,
        Integer painLevel,
        RecommendedDepartmentResponse recommendedDepartment,
        RecommendedDoctorResponse recommendedDoctor,
        String riskLevel,
        String reason,
        List<String> suggestions,
        Boolean modelUsed,
        Boolean mockUsed,
        Boolean ragUsed,
        LocalDateTime createdAt
) {
    public static TriageResultResponse of(TriageResult result, ObjectMapper objectMapper) {
        return new TriageResultResponse(
                result.getId(),
                result.getStatus(),
                result.getSymptomDescription(),
                result.getDuration(),
                result.getAge(),
                result.getGender(),
                result.getFever(),
                result.getPainLevel(),
                RecommendedDepartmentResponse.of(result.getRecommendedDepartment()),
                RecommendedDoctorResponse.of(result.getRecommendedDoctor()),
                result.getRiskLevel(),
                result.getReason(),
                suggestions(result.getSuggestionsJson(), objectMapper),
                result.getModelUsed(),
                result.getMockUsed(),
                result.getRagUsed(),
                result.getCreatedAt()
        );
    }

    private static List<String> suggestions(String suggestionsJson, ObjectMapper objectMapper) {
        if (suggestionsJson == null || suggestionsJson.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(suggestionsJson, new TypeReference<>() {
            });
        } catch (Exception exception) {
            return List.of();
        }
    }
}
