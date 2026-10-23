package com.cloudbrain.examorder.dto;

import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examresult.domain.ExamResult;

import java.time.LocalDateTime;

public record DoctorExamResultResponse(
        Long orderId,
        String orderNo,
        Long registrationId,
        Long patientId,
        String patientName,
        String itemName,
        String category,
        String clinicalDiagnosis,
        String purpose,
        String orderStatus,
        LocalDateTime orderedAt,
        Long resultId,
        String summary,
        String abnormalFlags,
        String doctorInterpretation,
        String aiInterpretation,
        LocalDateTime completedAt
) {
    public static DoctorExamResultResponse of(ExamOrder order, ExamResult result) {
        return new DoctorExamResultResponse(
                order.getId(),
                order.getOrderNo(),
                order.getRegistration().getId(),
                order.getPatient().getId(),
                order.getPatient().getName(),
                order.getExamItem().getName(),
                order.getExamItem().getCategory(),
                order.getClinicalDiagnosis(),
                order.getPurpose(),
                order.getStatus(),
                order.getCreatedAt(),
                result == null ? null : result.getId(),
                result == null ? null : result.getSummary(),
                result == null ? null : result.getAbnormalFlags(),
                result == null ? null : result.getDoctorInterpretation(),
                result == null ? null : result.getAiInterpretation(),
                result == null ? null : result.getExamTime()
        );
    }
}
