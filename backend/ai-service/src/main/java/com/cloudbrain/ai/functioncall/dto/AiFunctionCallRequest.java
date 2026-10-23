package com.cloudbrain.ai.functioncall.dto;

import java.util.Map;

public record AiFunctionCallRequest(
        String scene,
        String prompt,
        Map<String, Long> contextIds
) {
}
