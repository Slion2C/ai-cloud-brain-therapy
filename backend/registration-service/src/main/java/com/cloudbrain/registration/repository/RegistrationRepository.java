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

    /**
     * Completed visits for a doctor's recent medical-history view.  This query
     * deliberately scopes by both doctor and date range so callers cannot use
     * the history endpoint to enumerate another doctor's patients.
     */
    @EntityGraph(attributePaths = {"patient", "department", "doctor", "schedule", "slot"})
    List<Registration> findByDoctorIdAndVisitDateBetweenAndStatusOrderByVisitDateDescQueueNoAsc(
            Long doctorId, LocalDate dateFrom, LocalDate dateTo, String status);

    @EntityGraph(attributePaths = {"patient", "department", "doctor", "schedule", "slot"})
    List<Registration> findByVisitDateBetweenOrderByVisitDateAscQueueNoAsc(LocalDate dateFrom, LocalDate dateTo);
}
