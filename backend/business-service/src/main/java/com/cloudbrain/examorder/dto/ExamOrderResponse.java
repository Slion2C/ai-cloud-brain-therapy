package com.cloudbrain.examorder.dto;

import com.cloudbrain.examorder.domain.ExamOrder;

import java.time.LocalDateTime;

public record ExamOrderResponse(
        Long orderId,
        String orderNo,
        Long registrationId,
        Long patientId,
        String patientName,
        Long itemId,
        String itemName,
        String category,
        String clinicalDiagnosis,
        String purpose,
        String remark,
        String status,
        LocalDateTime createdAt
) {
    public static ExamOrderResponse of(ExamOrder order) {
        return new ExamOrderResponse(
                order.getId(),
                order.getOrderNo(),
                order.getRegistration().getId(),
                order.getPatient().getId(),
                order.getPatient().getName(),
                order.getExamItem().getId(),
                order.getExamItem().getName(),
                order.getExamItem().getCategory(),
                order.getClinicalDiagnosis(),
                order.getPurpose(),
                order.getRemark(),
                order.getStatus(),
                order.getCreatedAt()
        );
    }
}
