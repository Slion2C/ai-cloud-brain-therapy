package com.cloudbrain.registration.dto;

import com.cloudbrain.registration.domain.Registration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record InternalRegistrationSummary(
        Long registrationId,
        String registrationNo,
        Long patientId,
        String patientName,
        Long doctorId,
        String doctorName,
        Long departmentId,
        String departmentName,
        LocalDate visitDate,
        String timeSlot,
        String status,
        String symptomDescription,
        String queueNo,
        BigDecimal feeAmount,
        String paymentMethod,
        LocalDateTime createdAt,
        LocalDateTime calledAt,
        LocalDateTime completedAt
) {
    public static InternalRegistrationSummary from(Registration registration) {
        return new InternalRegistrationSummary(
                registration.getId(),
                registration.getRegistrationNo(),
                registration.getPatient().getId(),
                registration.getPatient().getName(),
                registration.getDoctor().getId(),
                registration.getDoctor().getName(),
                registration.getDepartment().getId(),
                registration.getDepartment().getName(),
                registration.getVisitDate(),
                registration.getTimeSlot(),
                registration.getStatus(),
                registration.getSymptomDescription(),
                registration.getQueueNo(),
                registration.getFeeAmount(),
                registration.getPaymentMethod(),
                registration.getCreatedAt(),
                registration.getCalledAt(),
                registration.getCompletedAt()
        );
    }
}
