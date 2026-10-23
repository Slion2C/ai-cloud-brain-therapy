package com.cloudbrain.registration.dto;

import com.cloudbrain.registration.domain.Registration;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record RegistrationResponse(
        Long registrationId,
        String registrationNo,
        String patientName,
        Long departmentId,
        String departmentName,
        Long doctorId,
        String doctorName,
        String doctorTitle,
        Long scheduleId,
        Long slotId,
        String visitDate,
        String timeSlot,
        String symptomDescription,
        String queueNo,
        Integer queueAheadCount,
        Integer estimatedWaitMinutes,
        LocalDateTime estimatedStartTime,
        String status,
        String statusLabel,
        String paymentMethod,
        String paymentStatus,
        BigDecimal feeAmount,
        String floor,
        String room,
        LocalDateTime createdAt
) {
    public static RegistrationResponse of(Registration registration) {
        return of(registration, registration.getQueueAheadCount(), registration.getEstimatedWaitMinutes(), registration.getEstimatedStartTime());
    }

    public static RegistrationResponse of(Registration registration, Integer queueAheadCount,
                                          Integer estimatedWaitMinutes, LocalDateTime estimatedStartTime) {
        return new RegistrationResponse(
                registration.getId(),
                registration.getRegistrationNo(),
                registration.getPatient().getName(),
                registration.getDepartment().getId(),
                registration.getDepartment().getName(),
                registration.getDoctor().getId(),
                registration.getDoctor().getName(),
                registration.getDoctor().getTitle(),
                registration.getSchedule() == null ? null : registration.getSchedule().getId(),
                registration.getSlot() == null ? null : registration.getSlot().getId(),
                registration.getVisitDate().toString(),
                registration.getTimeSlot(),
                registration.getSymptomDescription(),
                registration.getQueueNo(),
                queueAheadCount,
                estimatedWaitMinutes,
                estimatedStartTime,
                registration.getStatus(),
                statusLabel(registration.getStatus()),
                registration.getPaymentMethod(),
                registration.getPaymentStatus(),
                registration.getFeeAmount(),
                registration.getFloor(),
                registration.getRoom(),
                registration.getCreatedAt()
        );
    }

    private static String statusLabel(String status) {
        return switch (status) {
            case "PENDING" -> "待就诊";
            case "CHECKED_IN" -> "已签到";
            case "IN_PROGRESS" -> "就诊中";
            case "COMPLETED" -> "已完成";
            case "CANCELLED" -> "已取消";
            case "SKIPPED" -> "已跳过";
            case "NO_SHOW" -> "爽约";
            default -> status;
        };
    }
}
