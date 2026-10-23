package com.cloudbrain.prescription.dto;

public record AllergyRiskResponse(
        String drugName,
        String allergen,
        String description
) {
}
