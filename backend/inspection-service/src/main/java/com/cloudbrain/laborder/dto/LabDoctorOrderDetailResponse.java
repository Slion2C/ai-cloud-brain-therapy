package com.cloudbrain.laborder.dto;

import com.cloudbrain.laborder.domain.LabOrder;

import java.time.LocalDateTime;

public record LabDoctorOrderDetailResponse(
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
        String sampleType,
        String clinicalDiagnosis,
        String purpose,
        String remark,
        Long applyDoctorId,
        String applyDoctorName,
        String departmentName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime completedAt
) {
    public static LabDoctorOrderDetailResponse of(LabOrder order) {
        var registration = order.getRegistration();
        var department = order.getDepartment();
        return new LabDoctorOrderDetailResponse(
                order.getId(),
                order.getOrderNo(),
                order.getStatus(),
                order.getPatient().getId(),
                order.getPatient().getName(),
                order.getPatient().getAge(),
                order.getPatient().getGender(),
                com.cloudbrain.common.security.SensitiveDataRedactor.maskPhone(order.getPatient().getPhone()),
                registration == null ? null : registration.getId(),
                registration == null ? "" : registration.getRegistrationNo(),
                order.getLabItem().getId(),
                order.getLabItem().getName(),
                order.getLabItem().getCategory(),
                order.getLabItem().getSampleType(),
                order.getClinicalDiagnosis(),
                order.getPurpose(),
                order.getRemark(),
                order.getDoctor() == null ? null : order.getDoctor().getId(),
                order.getDoctor() == null ? "开单医生资料缺失" : order.getDoctor().getName(),
                department == null ? "" : department.getName(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                order.getCompletedAt()
        );
    }
}
