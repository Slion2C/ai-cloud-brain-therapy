package com.cloudbrain.ai.functioncall.dto;

import java.util.Map;

public record FunctionToolDefinition(
        String name,
        String description,
        Map<String, Object> parameters
) {
}
