package com.cloudbrain.bodymarker.repository;
import com.cloudbrain.bodymarker.domain.BodyMarker;
import org.springframework.data.jpa.repository.*;
import jakarta.persistence.LockModeType;
import java.util.*;
public interface BodyMarkerRepository extends JpaRepository<BodyMarker,Long> {
    List<BodyMarker> findByRegistrationIdOrderByCreatedAtAsc(Long registrationId);
    long countByRegistrationId(Long registrationId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from BodyMarker m where m.id = :id")
    Optional<BodyMarker> findForUpdate(Long id);
}
