package com.cloudbrain.examorder.dto;

public record ExamOrderCompleteRequest(
        Long orderId,
        String summary,
        String abnormalFlags,
        String doctorInterpretation,
        String aiInterpretation,
        String remark
) {
}
