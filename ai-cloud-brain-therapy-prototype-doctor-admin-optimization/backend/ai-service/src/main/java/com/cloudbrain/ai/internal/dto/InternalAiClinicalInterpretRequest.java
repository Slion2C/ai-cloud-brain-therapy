package com.cloudbrain.ai.internal.dto;

public record InternalAiClinicalInterpretRequest(
        String resultType,
        String patientName,
        Integer age,
        String gender,
        String allergyHistory,
        String pastHistory,
        String currentMedication,
        String itemName,
        String itemCategory,
        String clinicalDiagnosis,
        String purpose,
        String resultSummary,
        String abnormalFlags,
        String doctorInterpretation
) {
}
