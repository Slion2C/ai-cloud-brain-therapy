package com.cloudbrain.training;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.*;
public interface TrainingCaptureJobRepository extends JpaRepository<TrainingCaptureJob,Long> {
    Optional<TrainingCaptureJob> findFirstByRegistrationIdAndDoctorAccountIdAndStatusInOrderByIdDesc(Long registrationId,Long doctorAccountId,Collection<String> statuses);
    Optional<TrainingCaptureJob> findByIdAndDoctorAccountId(Long id,Long doctorAccountId);
    /** Latest task for a visit, including failed tasks, for the owning outpatient doctor. */
    Optional<TrainingCaptureJob> findFirstByRegistrationIdAndDoctorAccountIdOrderByIdDesc(Long registrationId, Long doctorAccountId);
    List<TrainingCaptureJob> findByStatusIn(Collection<String> statuses);
    /** A queued job can be dispatched more than once, but only one worker may
     * collect it. The compare-and-set is also safe across JVMs. */
    @Modifying(clearAutomatically=true, flushAutomatically=true)
    @Query("update TrainingCaptureJob j set j.status='COLLECTING', j.currentStage='读取问诊、分诊、检查和检验', j.progress=15, j.updatedAt=CURRENT_TIMESTAMP where j.id=:id and j.status='QUEUED'")
    int claimQueued(@Param("id") Long id);
}
