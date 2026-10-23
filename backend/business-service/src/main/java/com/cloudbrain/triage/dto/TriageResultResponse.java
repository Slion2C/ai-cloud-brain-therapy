package com.cloudbrain.triage.dto;

import com.cloudbrain.triage.domain.TriageResult;
import com.cloudbrain.common.ai.AiEvidenceSummary;
import com.cloudbrain.common.ai.AiEvidenceClaim;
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
        LocalDateTime createdAt,
        AiEvidenceSummary evidenceSummary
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
                result.getCreatedAt(),
                evidence(result)
        );
    }

    private static AiEvidenceSummary evidence(TriageResult result) {
        // The persisted triage record has no source list yet. Do not turn ragUsed into a fake citation.
        // Keep scope metadata semantic and opaque; registration/database IDs must not be exposed in
        // an evidence claim returned through the API.
        String traceId = AiEvidenceClaim.opaqueReference("triage", result.getId());
        String claimReference = AiEvidenceClaim.opaqueReference("triage-claim", result.getId());
        if (Boolean.TRUE.equals(result.getRagUsed())) {
            return new AiEvidenceSummary(AiEvidenceSummary.REVIEW_REQUIRED,
                    Boolean.TRUE.equals(result.getModelUsed()) ? "MIXED" : "RAG", 1, null, 0,
                    false, List.of("SOURCE_TRACE_UNAVAILABLE"), traceId,
                    List.of(new AiEvidenceClaim(claimReference, "TRIAGE_RECOMMENDATION",
                            result.getReason(), null, null, "UNREVIEWED", "CURRENT_ENCOUNTER", null,
                            result.getCreatedAt() == null ? null : result.getCreatedAt().toString(), null, "UNKNOWN", "NONE")));
        }
        return new AiEvidenceSummary(AiEvidenceSummary.REVIEW_REQUIRED, "NONE", 1, 0, 0,
                false, List.of("NO_VERIFIABLE_SOURCE"), traceId,
                List.of(new AiEvidenceClaim(claimReference, "TRIAGE_RECOMMENDATION",
                        result.getReason(), null, null, "UNREVIEWED", "CURRENT_ENCOUNTER", null,
                        result.getCreatedAt() == null ? null : result.getCreatedAt().toString(), null, "UNKNOWN", "NONE")));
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
