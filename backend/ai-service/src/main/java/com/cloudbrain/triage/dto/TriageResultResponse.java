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
        Boolean emergency,
        String safetyMessage,
        String evidence,
        Boolean doctorConfirmed,
        LocalDateTime generatedAt,
        AiEvidenceSummary evidenceSummary
) {
    /** 保留旧接口测试和内部调用的构造方式，新安全字段缺省为空。 */
    public TriageResultResponse(Long triageId, String status, String symptomDescription, String duration,
                                Integer age, String gender, Boolean fever, Integer painLevel,
                                RecommendedDepartmentResponse recommendedDepartment,
                                RecommendedDoctorResponse recommendedDoctor, String riskLevel, String reason,
                                List<String> suggestions, Boolean modelUsed, Boolean mockUsed, Boolean ragUsed,
                                LocalDateTime createdAt) {
        this(triageId, status, symptomDescription, duration, age, gender, fever, painLevel,
                recommendedDepartment, recommendedDoctor, riskLevel, reason, suggestions, modelUsed, mockUsed,
                ragUsed, createdAt, false, null, null, false, createdAt);
    }

    /** Backwards-compatible constructor for older callers that do not have evidence metadata yet. */
    public TriageResultResponse(Long triageId, String status, String symptomDescription, String duration,
                                Integer age, String gender, Boolean fever, Integer painLevel,
                                RecommendedDepartmentResponse recommendedDepartment,
                                RecommendedDoctorResponse recommendedDoctor, String riskLevel, String reason,
                                List<String> suggestions, Boolean modelUsed, Boolean mockUsed, Boolean ragUsed,
                                LocalDateTime createdAt, Boolean emergency, String safetyMessage, String evidence,
                                Boolean doctorConfirmed, LocalDateTime generatedAt) {
        this(triageId, status, symptomDescription, duration, age, gender, fever, painLevel,
                recommendedDepartment, recommendedDoctor, riskLevel, reason, suggestions, modelUsed, mockUsed,
                ragUsed, createdAt, emergency, safetyMessage, evidence, doctorConfirmed, generatedAt, null);
    }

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
                emergency(result),
                emergency(result) ? "当前症状可能需要紧急线下评估，请立即拨打 120 或前往最近急诊。" : null,
                result.getReason(),
                true,
                result.getCreatedAt(),
                evidence(result)
        );
    }

    private static AiEvidenceSummary evidence(TriageResult result) {
        // TriageResult predates persisted evidence traces. Keep this identifier stable across GETs
        // and never infer support from the ragUsed boolean alone. The claim scope is deliberately
        // a semantic label: registration/database IDs must not cross the API boundary as evidence
        // metadata. The response already carries the authenticated result separately when needed.
        String traceId = AiEvidenceClaim.opaqueReference("triage", result.getId());
        String claimReference = AiEvidenceClaim.opaqueReference("triage-claim", result.getId());
        String redFlagReference = AiEvidenceClaim.opaqueReference("triage-red-flag", result.getId());
        if (emergency(result)) {
            return new AiEvidenceSummary(AiEvidenceSummary.READY_FOR_REVIEW, "RULE", 1, 1, 1,
                    false, List.of("RED_FLAG_RULE"), traceId,
                    List.of(new AiEvidenceClaim(redFlagReference, "TRIAGE_RED_FLAG",
                            "规则命中分诊红旗", "triage-rules", "triage-rules-v1", "SYSTEM_VALIDATED",
                            "CURRENT_ENCOUNTER", null, result.getCreatedAt() == null ? null : result.getCreatedAt().toString(),
                            null, "RULE_SUPPORTED", "NONE")));
        }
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

    private static boolean emergency(TriageResult result) {
        String value = String.join(" ", String.valueOf(result.getRiskLevel()), String.valueOf(result.getReason()),
                String.valueOf(result.getSymptomDescription()), String.valueOf(result.getSuggestionsJson()));
        return value.contains("高风险") || value.contains("胸痛") || value.contains("呼吸困难")
                || value.contains("意识") || value.contains("偏瘫") || value.contains("出血")
                || value.contains("高热");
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
