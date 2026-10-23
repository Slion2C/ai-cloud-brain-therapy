package com.cloudbrain.triage.dto;

import jakarta.validation.constraints.NotNull;

public record TriageConsultRequest(
        @NotNull(message = "草稿分诊ID不能为空")
        Long draftTriageId
) {
}
