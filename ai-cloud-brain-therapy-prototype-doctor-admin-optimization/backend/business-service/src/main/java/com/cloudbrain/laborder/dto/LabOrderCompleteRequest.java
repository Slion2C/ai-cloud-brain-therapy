package com.cloudbrain.laborder.dto;

public record LabOrderCompleteRequest(
        Long orderId,
        String resultSummary,
        String abnormalFlags,
        String doctorInterpretation,
        String aiInterpretation,
        String remark
) {
}
