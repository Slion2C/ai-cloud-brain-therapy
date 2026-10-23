package com.cloudbrain.laborder.dto;

import com.cloudbrain.laborder.domain.LabOrder;

import java.time.LocalDateTime;

public record LabOrderResponse(
        Long orderId,
        String orderNo,
        Long registrationId,
        Long patientId,
        String patientName,
        Long itemId,
        String itemName,
        String category,
        String sampleType,
        String clinicalDiagnosis,
        String purpose,
        String remark,
        String status,
        LocalDateTime createdAt
) {
    public static LabOrderResponse of(LabOrder order) {
        return new LabOrderResponse(
                order.getId(),
                order.getOrderNo(),
                order.getRegistration().getId(),
                order.getPatient().getId(),
                order.getPatient().getName(),
                order.getLabItem().getId(),
                order.getLabItem().getName(),
                order.getLabItem().getCategory(),
                order.getLabItem().getSampleType(),
                order.getClinicalDiagnosis(),
                order.getPurpose(),
                order.getRemark(),
                order.getStatus(),
                order.getCreatedAt()
        );
    }
}
