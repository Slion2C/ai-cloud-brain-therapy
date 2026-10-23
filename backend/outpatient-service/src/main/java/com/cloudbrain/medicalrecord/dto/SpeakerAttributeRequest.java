package com.cloudbrain.medicalrecord.dto;

import java.util.List;

public record SpeakerAttributeRequest(
        List<Segment> segments
) {
    public record Segment(Integer seq, String text) {
    }
}
