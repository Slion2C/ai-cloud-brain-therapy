package com.cloudbrain.examorder.dto;

import com.cloudbrain.examorder.domain.ExamOrder;

import java.time.LocalDateTime;

public record ExamDoctorOrderDetailResponse(
        Long orderId,
        String orderNo,
        String status,
        Long patientId,
        String patientName,
        Integer age,
        String gender,
        String phone,
        Long registrationId,
        String registrationNo,
        Long itemId,
        String itemName,
        String category,
        String bodyPart,
        String clinicalDiagnosis,
        String purpose,
        String remark,
        Long applyDoctorId,
        String applyDoctorName,
        String departmentName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime completedAt,
        String examProfileCode
) {
    public static ExamDoctorOrderDetailResponse of(ExamOrder order) {
        return new ExamDoctorOrderDetailResponse(
                order.getId(),
                order.getOrderNo(),
                order.getStatus(),
                order.getPatient().getId(),
                order.getPatient().getName(),
                order.getPatient().getAge(),
                order.getPatient().getGender(),
                com.cloudbrain.common.security.SensitiveDataRedactor.maskPhone(order.getPatient().getPhone()),
                order.getRegistration().getId(),
                order.getRegistration().getRegistrationNo(),
                order.getExamItem().getId(),
                order.getExamItem().getName(),
                order.getExamItem().getCategory(),
                order.getExamItem().getBodyPart(),
                order.getClinicalDiagnosis(),
                order.getPurpose(),
                order.getRemark(),
                order.getDoctor().getId(),
                order.getDoctor().getName(),
                order.getDepartment().getName(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getCompletedAt(),
                order.getExamItem().getExamProfileCode()
        );
    }
}
