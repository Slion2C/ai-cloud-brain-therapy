package com.cloudbrain.ai.rag.dto;

public record TriageRagSearchRequest(
        String symptomDescription,
        String duration,
        Boolean fever,
        Integer painLevel,
        String pastHistory,
        String allergyHistory,
        String currentMedication
) {
    public String toSearchText() {
        return String.join(" ",
                value(symptomDescription),
                value(duration),
                Boolean.TRUE.equals(fever) ? "发热" : "",
                painLevel == null ? "" : "疼痛" + painLevel + "分",
                value(pastHistory),
                value(allergyHistory),
                value(currentMedication)
        ).trim();
    }

    private String value(String text) {
        return text == null ? "" : text;
    }
}
