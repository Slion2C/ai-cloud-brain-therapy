package com.cloudbrain.registration.repository;

import com.cloudbrain.registration.domain.DoctorSchedule;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
