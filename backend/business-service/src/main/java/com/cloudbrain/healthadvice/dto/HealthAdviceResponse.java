package com.cloudbrain.healthadvice.dto;

import java.time.LocalDateTime;
import java.util.List;

public record HealthAdviceResponse(
        List<String> dietAdvice,
        List<String> lifestyleAdvice,
        List<String> exerciseAdvice,
        List<String> medicationNotes,
        String followUpReminder,
        String basisSummary,
        boolean modelUsed,
        boolean mockUsed,
        LocalDateTime generatedAt
) {
}
