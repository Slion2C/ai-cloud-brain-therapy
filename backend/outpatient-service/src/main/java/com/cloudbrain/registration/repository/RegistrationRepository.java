package com.cloudbrain.registration.repository;

import com.cloudbrain.registration.domain.Registration;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistrationRepository extends JpaRepository<Registration, Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select r from Registration r where r.id = :id")
    java.util.Optional<Registration> findForBodyMarkerUpdate(Long id);
}
