package com.cloudbrain.inspection.dto;

import java.util.List;

public record ClinicalResultAiInterpretationRequest(
        Long orderId,
        String summary,
        String resultSummary,
        String abnormalFlags,
        String doctorInterpretation,
        String aiInterpretation,
        String remark,
        List<Long> attachmentIds,
        String examType
) {
    public String normalizedSummary() {
        if (summary != null && !summary.isBlank()) {
            return summary;
        }
        return resultSummary;
    }
}
