package com.cloudbrain.labworkflow;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface LabAttachmentRepository extends JpaRepository<LabAttachment,Long> {
    List<LabAttachment> findByOrderIdAndStatusOrderByIdAsc(Long id,String status);
}
