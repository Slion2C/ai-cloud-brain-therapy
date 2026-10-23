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
        LocalDateTime generatedAt,
        List<com.cloudbrain.ai.rag.dto.KnowledgeRef> references
) {
    public HealthAdviceResponse(List<String> dietAdvice, List<String> lifestyleAdvice, List<String> exerciseAdvice,
                                List<String> medicationNotes, String followUpReminder, String basisSummary,
                                boolean modelUsed, boolean mockUsed, LocalDateTime generatedAt) {
        this(dietAdvice, lifestyleAdvice, exerciseAdvice, medicationNotes, followUpReminder, basisSummary,
                modelUsed, mockUsed, generatedAt, List.of());
    }

    public HealthAdviceResponse withReferences(List<com.cloudbrain.ai.rag.dto.KnowledgeRef> refs) {
        return new HealthAdviceResponse(dietAdvice, lifestyleAdvice, exerciseAdvice, medicationNotes, followUpReminder,
                basisSummary, modelUsed, mockUsed, generatedAt, refs == null ? List.of() : List.copyOf(refs));
    }
}
