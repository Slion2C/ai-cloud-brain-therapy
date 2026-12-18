package com.cloudbrain.registration.repository;

import com.cloudbrain.registration.domain.DoctorScheduleSlot;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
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

    /**
     * Bookable slots for many schedules in one query.
     * {@code schedule} is join-fetched so callers can read {@code schedule.id} without a select per slot.
     */
    @EntityGraph(attributePaths = {"schedule"})
    @Query("""
            select slot from DoctorScheduleSlot slot
            where slot.schedule.id in :scheduleIds
              and slot.enabled = true
              and slot.leftVisitCount > 0
            order by slot.schedule.id asc, slot.slotStartTime asc
            """)
    List<DoctorScheduleSlot> findBookableByScheduleIdIn(@Param("scheduleIds") Collection<Long> scheduleIds);
}
