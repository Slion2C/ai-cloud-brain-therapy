package com.cloudbrain.registration.repository;

import com.cloudbrain.registration.domain.DoctorSchedule;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DoctorScheduleRepository extends JpaRepository<DoctorSchedule, Long> {

    @Override
    @EntityGraph(attributePaths = {"doctor", "doctor.department"})
    Optional<DoctorSchedule> findById(Long id);

    @EntityGraph(attributePaths = {"doctor", "doctor.department"})
    Optional<DoctorSchedule> findByDoctorIdAndScheduleDateAndTimeSlot(Long doctorId, LocalDate scheduleDate,
                                                                      String timeSlot);

    @EntityGraph(attributePaths = {"doctor", "doctor.department"})
    Optional<DoctorSchedule> findByDoctorIdAndScheduleDateAndShiftType(Long doctorId, LocalDate scheduleDate,
                                                                       String shiftType);

    @EntityGraph(attributePaths = {"doctor", "doctor.department"})
    List<DoctorSchedule> findByDoctorIdOrderByScheduleDateAscTimeSlotAsc(Long doctorId);

    @EntityGraph(attributePaths = {"doctor", "doctor.department"})
    List<DoctorSchedule> findByDoctorIdAndScheduleDate(Long doctorId, LocalDate scheduleDate);

    @EntityGraph(attributePaths = {"doctor", "doctor.department"})
    List<DoctorSchedule> findByScheduleDateBetweenOrderByScheduleDateAscTimeSlotAsc(LocalDate startDate,
                                                                                    LocalDate endDate);

    @Override
    @EntityGraph(attributePaths = {"doctor", "doctor.department"})
    List<DoctorSchedule> findAll();

    @Override
    @EntityGraph(attributePaths = {"doctor", "doctor.department"})
    List<DoctorSchedule> findAll(Sort sort);

    /**
     * One query for a department's bookable schedules on a date.
     * Replaces a date-wide load plus an in-memory department filter.
     * Doctor and department are fetched so the response can be built without extra selects.
     */
    @EntityGraph(attributePaths = {"doctor", "doctor.department"})
    @Query("""
            select s from DoctorSchedule s
            where s.scheduleDate = :scheduleDate
              and s.doctor.department.id = :departmentId
              and s.enabled = true
              and s.doctor.enabled = true
              and s.leftVisitCount > 0
            order by s.scheduleDate asc, s.timeSlot asc
            """)
    List<DoctorSchedule> findAvailableByDepartmentAndDate(@Param("departmentId") Long departmentId,
                                                          @Param("scheduleDate") LocalDate scheduleDate);
}
