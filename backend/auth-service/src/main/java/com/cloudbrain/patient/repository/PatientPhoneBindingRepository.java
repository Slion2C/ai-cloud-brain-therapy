package com.cloudbrain.patient.repository;

import com.cloudbrain.patient.domain.PatientPhoneBinding;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface PatientPhoneBindingRepository extends JpaRepository<PatientPhoneBinding, String> {
    Optional<PatientPhoneBinding> findByPatientId(Long patientId);

    @Modifying
    @Query(value = "INSERT IGNORE INTO patient_phone_binding (phone, patient_id) VALUES (:phone, NULL)", nativeQuery = true)
    int reserve(@Param("phone") String phone);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from PatientPhoneBinding b where b.phone = :phone")
    Optional<PatientPhoneBinding> findLockedByPhone(@Param("phone") String phone);

    @Modifying
    @Query("delete from PatientPhoneBinding b where b.patientId = :patientId and b.phone <> :phone")
    int releaseOtherPhones(@Param("patientId") Long patientId, @Param("phone") String phone);
}
