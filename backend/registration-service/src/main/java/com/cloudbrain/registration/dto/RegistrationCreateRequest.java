package com.cloudbrain.registration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RegistrationCreateRequest(
        @NotNull(message = "科室不能为空") Long departmentId,
        @NotNull(message = "医生不能为空") Long doctorId,
        Long scheduleId,
        Long slotId,
        @NotBlank(message = "就诊日期不能为空") String visitDate,
        @NotBlank(message = "就诊时间不能为空") String timeSlot,
        String symptomDescription,
        @NotBlank(message = "支付方式不能为空") String paymentMethod,
        /** Optional confirmed AI triage to hand over to the doctor; checked against the patient before it is kept. */
        Long triageId
) {
    public RegistrationCreateRequest(Long departmentId, Long doctorId, Long scheduleId, Long slotId, String visitDate,
                                     String timeSlot, String symptomDescription, String paymentMethod) {
        this(departmentId, doctorId, scheduleId, slotId, visitDate, timeSlot, symptomDescription, paymentMethod, null);
    }
}
