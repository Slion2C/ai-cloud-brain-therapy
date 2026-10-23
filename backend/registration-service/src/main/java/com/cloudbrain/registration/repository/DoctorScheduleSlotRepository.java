package com.cloudbrain.registration.repository;

import com.cloudbrain.registration.domain.DoctorScheduleSlot;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface DoctorScheduleSlotRepository extends JpaRepository<DoctorScheduleSlot, Long> {

    @Override
    @EntityGraph(attributePaths = {"schedule", "doctor", "doctor.department"})
    Optional<DoctorScheduleSlot> findById(Long id);

    @EntityGraph(attributePaths = {"schedule", "doctor", "doctor.department"})
    List<DoctorScheduleSlot> findByScheduleIdOrderBySlotStartTimeAsc(Long scheduleId);

    @EntityGraph(attributePaths = {"schedule", "doctor", "doctor.department"})
    List<DoctorScheduleSlot> findByDoctorIdAndSchedule_ScheduleDateOrderBySlotStartTimeAsc(Long doctorId,
                                                                                            LocalDate scheduleDate);

    @EntityGraph(attributePaths = {"schedule", "doctor", "doctor.department"})
    Optional<DoctorScheduleSlot> findByScheduleIdAndSlotStartTimeAndSlotEndTime(Long scheduleId,
                                                                                LocalTime slotStartTime,
                                                                                LocalTime slotEndTime);

    void deleteByScheduleId(Long scheduleId);
}
