package com.cloudbrain.doctor.dto;

import com.cloudbrain.registration.domain.DoctorSchedule;

import java.time.LocalDate;
import java.time.LocalTime;

public record DoctorScheduleResponse(
        Long scheduleId,
        LocalDate scheduleDate,
        String timeSlot,
        String shiftType,
        LocalTime startTime,
        LocalTime endTime,
        Integer totalQuota,
        Integer leftQuota,
        String status
) {
    public static DoctorScheduleResponse from(DoctorSchedule schedule) {
        return new DoctorScheduleResponse(
                schedule.getId(),
                schedule.getScheduleDate(),
                schedule.getTimeSlot(),
                schedule.getShiftType(),
                schedule.getStartTime(),
                schedule.getEndTime(),
                schedule.getTotalQuota(),
                schedule.getLeftQuota(),
                schedule.getStatus()
        );
    }
}
