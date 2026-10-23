package com.cloudbrain.medicalrecord.dto;

import java.util.List;

public record SpeakerAttributeResponse(
        List<Attribution> attributions,
        boolean modelUsed,
        boolean mockUsed
) {
    public record Attribution(Integer seq, String speaker, Double confidence) {
    }
}
