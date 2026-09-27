package com.cloudbrain.registration.repository;

import com.cloudbrain.registration.domain.Registration;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface RegistrationRepository extends JpaRepository<Registration, Long> {

    @Override
    @EntityGraph(attributePaths = {"patient", "department", "doctor", "schedule", "slot"})
    java.util.Optional<Registration> findById(Long id);

    long countByDoctorIdAndVisitDateAndTimeSlotAndStatusIn(Long doctorId,
                                                           LocalDate visitDate,
                                                           String timeSlot,
                                                           Collection<String> statuses);

    @EntityGraph(attributePaths = {"patient", "department", "doctor", "schedule", "slot"})
    List<Registration> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    List<Registration> findTop20ByDoctorIdAndCalledAtIsNotNullAndCompletedAtIsNotNullOrderByCompletedAtDesc(Long doctorId);

    long countByDoctorIdAndVisitDateAndTimeSlot(Long doctorId, LocalDate visitDate, String timeSlot);

    long countByPatientIdAndStatusIn(Long patientId, Collection<String> statuses);

    List<Registration> findByDoctorIdAndVisitDateOrderByQueueNoAsc(Long doctorId, LocalDate visitDate);

    @EntityGraph(attributePaths = {"patient", "department", "doctor", "schedule", "slot"})
    List<Registration> findByVisitDateBetweenOrderByVisitDateAscQueueNoAsc(LocalDate dateFrom, LocalDate dateTo);
}
