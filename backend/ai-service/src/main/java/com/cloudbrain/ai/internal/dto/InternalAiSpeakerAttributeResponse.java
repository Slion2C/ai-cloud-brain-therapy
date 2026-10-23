package com.cloudbrain.ai.internal.dto;

import java.util.List;

public record InternalAiSpeakerAttributeResponse(
        List<Attribution> attributions,
        boolean modelUsed,
        boolean mockUsed
) {
    public record Attribution(Integer seq, String speaker, Double confidence) {
    }
}
