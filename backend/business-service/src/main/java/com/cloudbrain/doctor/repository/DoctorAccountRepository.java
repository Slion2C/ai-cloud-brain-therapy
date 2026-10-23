package com.cloudbrain.doctor.repository;

import com.cloudbrain.doctor.domain.DoctorAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DoctorAccountRepository extends JpaRepository<DoctorAccount, Long> {

    Optional<DoctorAccount> findByUsername(String username);

    boolean existsByUsername(String username);

    Optional<DoctorAccount> findFirstByLinkedDoctorIdAndRoleId(Long linkedDoctorId, String roleId);
}

