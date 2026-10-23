package com.cloudbrain.ai.internal.dto;

import java.util.List;

public record InternalAiSpeakerAttributeRequest(
        List<Segment> segments
) {
    public record Segment(Integer seq, String text) {
    }
}
