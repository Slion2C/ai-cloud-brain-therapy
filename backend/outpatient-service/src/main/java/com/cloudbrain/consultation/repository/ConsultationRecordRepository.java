package com.cloudbrain.consultation.repository;

import com.cloudbrain.consultation.domain.ConsultationRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ConsultationRecordRepository extends JpaRepository<ConsultationRecord, Long> {

    Optional<ConsultationRecord> findByRegistrationId(Long registrationId);
}
