package com.cloudbrain.registration.dto;

import jakarta.validation.constraints.NotBlank;

public record RegistrationRescheduleRequest(
        Long scheduleId,
        Long slotId,
        @NotBlank(message = "就诊日期不能为空") String visitDate,
        @NotBlank(message = "就诊时间不能为空") String timeSlot
) {}
