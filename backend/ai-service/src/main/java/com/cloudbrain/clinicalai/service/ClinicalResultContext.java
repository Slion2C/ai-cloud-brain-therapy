package com.cloudbrain.clinicalai.service;

import java.util.List;

public record ClinicalResultContext(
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
        String doctorInterpretation,
        List<String> attachmentUrls,
        List<String> attachmentDescriptions,
        String examType
) {
    public int attachmentCount() {
        return attachmentUrls == null ? 0 : attachmentUrls.size();
    }
}
