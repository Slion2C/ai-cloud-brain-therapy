package com.cloudbrain.bodymarker.repository;
import com.cloudbrain.bodymarker.domain.BodyMarkerAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface BodyMarkerAuditRepository extends JpaRepository<BodyMarkerAudit,Long> {
    List<BodyMarkerAudit> findByMarkerIdOrderByIdAsc(Long markerId);
}
