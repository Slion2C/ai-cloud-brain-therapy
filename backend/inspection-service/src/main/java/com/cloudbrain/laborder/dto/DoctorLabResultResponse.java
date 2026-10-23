package com.cloudbrain.laborder.dto;

import com.cloudbrain.laborder.domain.LabOrder;
import com.cloudbrain.labresult.domain.LabResult;

import java.time.LocalDateTime;

public record DoctorLabResultResponse(
        Long orderId,
        String orderNo,
        Long registrationId,
        Long patientId,
        String patientName,
        String itemName,
        String category,
        String sampleType,
        String clinicalDiagnosis,
        String purpose,
        String orderStatus,
        LocalDateTime orderedAt,
        Long resultId,
        String resultSummary,
        String abnormalFlags,
        String doctorInterpretation,
        String aiInterpretation,
        LocalDateTime completedAt
) {
    public static DoctorLabResultResponse of(LabOrder order, LabResult result) {
        return new DoctorLabResultResponse(
                order.getId(),
                order.getOrderNo(),
                order.getRegistration().getId(),
                order.getPatient().getId(),
                order.getPatient().getName(),
                order.getLabItem().getName(),
                order.getLabItem().getCategory(),
                order.getLabItem().getSampleType(),
                order.getClinicalDiagnosis(),
                order.getPurpose(),
                order.getStatus(),
                order.getCreatedAt(),
                result == null ? null : result.getId(),
                result == null ? null : result.getResultSummary(),
                result == null ? null : result.getAbnormalFlags(),
                result == null ? null : result.getDoctorInterpretation(),
                result == null ? null : result.getAiInterpretation(),
                result == null ? null : result.getLabTime()
        );
    }
}
