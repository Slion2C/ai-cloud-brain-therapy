package com.cloudbrain.registration.dto;

import java.time.LocalDateTime;

public record QueueEstimateResponse(
        Long doctorId,
        String visitDate,
        String timeSlot,
        Integer queueAheadCount,
        Integer averageCallIntervalMinutes,
        Integer estimatedWaitMinutes,
        LocalDateTime estimatedStartTime
) {
}
