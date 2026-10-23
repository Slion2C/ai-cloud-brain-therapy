package com.cloudbrain.labworkflow;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface LabImportRepository extends JpaRepository<LabImportBatch,Long> {
    Optional<LabImportBatch> findByAcceptedKey(String key);
    Optional<LabImportBatch> findFirstBySourceKeyAndStatusOrderBySourceVersionDesc(String key,String status);
    List<LabImportBatch> findTop30ByOrderIdOrderByIdDesc(Long id);
}
