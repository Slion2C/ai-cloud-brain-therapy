package com.cloudbrain.training;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface TrainingCaptureEventRepository extends JpaRepository<TrainingCaptureEvent,Long> {
    List<TrainingCaptureEvent> findByJobIdOrderByIdAsc(Long jobId);
    void deleteByJobId(Long jobId);
}
