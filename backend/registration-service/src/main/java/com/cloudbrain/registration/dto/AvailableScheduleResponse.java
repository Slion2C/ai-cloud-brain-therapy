package com.cloudbrain.registration.dto;

import com.cloudbrain.registration.domain.DoctorSchedule;
import com.cloudbrain.registration.domain.DoctorScheduleSlot;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record AvailableScheduleResponse(Long scheduleId,
                                        Long doctorId,
                                        String doctorName,
                                        Long departmentId,
                                        String departmentName,
                                        String title,
                                        String specialty,
                                        LocalDate scheduleDate,
                                        String timeSlot,
                                        String shiftType,
                                        LocalTime startTime,
                                        LocalTime endTime,
                                        Integer totalQuota,
                                        Integer leftQuota,
                                        Integer maxVisitCount,
                                        Integer leftVisitCount,
                                        String status,
                                        List<ScheduleSlotResponse> slots) {

    public static AvailableScheduleResponse from(DoctorSchedule schedule, List<DoctorScheduleSlot> slots) {
        var doctor = schedule.getDoctor();
        var department = doctor == null ? null : doctor.getDepartment();
        return new AvailableScheduleResponse(
                schedule.getId(),
                doctor == null ? null : doctor.getId(),
                doctor == null ? null : doctor.getName(),
                department == null ? null : department.getId(),
                department == null ? null : department.getName(),
                doctor == null ? null : doctor.getTitle(),
                doctor == null ? null : doctor.getSpecialty(),
                schedule.getScheduleDate(),
                schedule.getTimeSlot(),
                schedule.getShiftType(),
                schedule.getStartTime(),
                schedule.getEndTime(),
                schedule.getTotalQuota(),
                schedule.getLeftQuota(),
                schedule.getMaxVisitCount(),
                schedule.getLeftVisitCount(),
                schedule.getStatus(),
                slots.stream().map(ScheduleSlotResponse::from).toList()
        );
    }

    public record ScheduleSlotResponse(Long slotId,
                                       String timeSlot,
                                       LocalTime slotStartTime,
                                       LocalTime slotEndTime,
                                       Integer maxVisitCount,
                                       Integer leftVisitCount,
                                       Boolean enabled) {
        static ScheduleSlotResponse from(DoctorScheduleSlot slot) {
            return new ScheduleSlotResponse(
                    slot.getId(),
                    slot.getSlotStartTime() + "-" + slot.getSlotEndTime(),
                    slot.getSlotStartTime(),
                    slot.getSlotEndTime(),
                    slot.getMaxVisitCount(),
                    slot.getLeftVisitCount(),
                    slot.getEnabled()
            );
        }
    }
}
