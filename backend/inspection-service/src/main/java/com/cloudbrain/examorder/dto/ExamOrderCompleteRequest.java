package com.cloudbrain.examorder.dto;

public record ExamOrderCompleteRequest(
        Long orderId,
        String summary,
        String abnormalFlags,
        String doctorInterpretation,
        String aiInterpretation,
        String remark,
        Long acceptedDraftId
) {
    public ExamOrderCompleteRequest(Long orderId,String summary,String abnormalFlags,String doctorInterpretation,String aiInterpretation,String remark) {
        this(orderId,summary,abnormalFlags,doctorInterpretation,aiInterpretation,remark,null);
    }
}
