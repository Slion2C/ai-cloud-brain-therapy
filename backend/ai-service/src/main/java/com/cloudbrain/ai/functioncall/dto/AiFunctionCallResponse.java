package com.cloudbrain.ai.functioncall.dto;

import java.util.List;

public record AiFunctionCallResponse(
        String content,
        List<AiToolCallResponse> toolCalls,
        boolean modelUsed,
        boolean mockUsed,
        String toolCallingMode,
        boolean toolCallUsed,
        String errorMessage
) {
}
