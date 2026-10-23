package com.cloudbrain.ai.consult.dto;

public record CollectedTriageInfo(
        String symptomDescription,
        String duration,
        Integer age,
        String gender,
        String pastHistory,
        String allergyHistory,
        String currentMedication,
        Boolean fever,
        Integer painLevel
) {
}
