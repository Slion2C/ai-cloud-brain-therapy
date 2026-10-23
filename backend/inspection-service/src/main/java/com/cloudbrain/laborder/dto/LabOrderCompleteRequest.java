package com.cloudbrain.laborder.dto;

public record LabOrderCompleteRequest(
        Long orderId,
        String resultSummary,
        String abnormalFlags,
        String doctorInterpretation,
        String aiInterpretation,
        String remark,
        Integer dataVersion,
        Long acceptedDraftId,
        Integer draftVersion,
        Long acceptedComparisonId,
        Integer comparisonVersion
) {
    public LabOrderCompleteRequest(Long orderId,String resultSummary,String abnormalFlags,String doctorInterpretation,String aiInterpretation,String remark) {
        this(orderId,resultSummary,abnormalFlags,doctorInterpretation,aiInterpretation,remark,null,null,null,null,null);
    }
}
