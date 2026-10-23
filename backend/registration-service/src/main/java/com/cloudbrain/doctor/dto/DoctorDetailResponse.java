package com.cloudbrain.doctor.dto;

import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.registration.domain.DoctorScheduleSlot;

import java.time.LocalTime;
import java.util.List;

public record DoctorDetailResponse(
        Long doctorId,
        String name,
        Long departmentId,
        String departmentName,
        String title,
        String specialty,
        Boolean available,
        long queueCount,
        long estimatedWaitMinutes,
        List<DoctorTimeSlotResponse> timeSlots
) {
    public static DoctorDetailResponse of(Doctor doctor,
                                          long queueCount,
                                          long estimatedWaitMinutes,
                                          List<DoctorScheduleSlot> slots) {
        var department = doctor.getDepartment();
        return new DoctorDetailResponse(
                doctor.getId(),
                doctor.getName(),
                department == null ? null : department.getId(),
                department == null ? null : department.getName(),
                doctor.getTitle(),
                doctor.getSpecialty(),
                Boolean.TRUE.equals(doctor.getEnabled()),
                queueCount,
                estimatedWaitMinutes,
                slots.stream().map(DoctorTimeSlotResponse::of).toList()
        );
    }

    public record DoctorTimeSlotResponse(
            Long scheduleId,
            Long slotId,
            String timeSlot,
            LocalTime slotStartTime,
            LocalTime slotEndTime,
            Integer leftCount,
            String status
    ) {
        static DoctorTimeSlotResponse of(DoctorScheduleSlot slot) {
            boolean open = Boolean.TRUE.equals(slot.getEnabled())
                    && slot.getLeftVisitCount() != null
                    && slot.getLeftVisitCount() > 0
                    && slot.getSchedule() != null
                    && Boolean.TRUE.equals(slot.getSchedule().getEnabled())
                    && !"STOPPED".equals(slot.getSchedule().getStatus())
                    && !"FULL".equals(slot.getSchedule().getStatus());
            return new DoctorTimeSlotResponse(
                    slot.getSchedule() == null ? null : slot.getSchedule().getId(),
                    slot.getId(),
                    slot.getSlotStartTime() + "-" + slot.getSlotEndTime(),
                    slot.getSlotStartTime(),
                    slot.getSlotEndTime(),
                    slot.getLeftVisitCount(),
                    open ? "OPEN" : "CLOSED"
            );
        }
    }
}
