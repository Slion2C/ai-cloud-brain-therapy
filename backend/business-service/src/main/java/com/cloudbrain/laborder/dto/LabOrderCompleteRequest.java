package com.cloudbrain.laborder.dto;

public record LabOrderCompleteRequest(
        Long orderId,
        String resultSummary,
        String abnormalFlags,
        String doctorInterpretation,
        String aiInterpretation,
        String remark,
        Long deviceId
) {
    public LabOrderCompleteRequest(Long orderId, String resultSummary, String abnormalFlags,
                                   String doctorInterpretation, String aiInterpretation, String remark) {
        this(orderId, resultSummary, abnormalFlags, doctorInterpretation, aiInterpretation, remark, null);
    }
}
