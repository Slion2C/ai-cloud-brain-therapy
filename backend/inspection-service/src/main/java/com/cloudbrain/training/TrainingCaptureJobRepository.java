package com.cloudbrain.training;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.*;
import java.time.LocalDateTime;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
public interface TrainingCaptureJobRepository extends JpaRepository<TrainingCaptureJob,Long> {
    Optional<TrainingCaptureJob> findFirstByRegistrationIdAndDoctorAccountIdAndStatusInOrderByIdDesc(Long registrationId,Long doctorAccountId,Collection<String> statuses);
    Optional<TrainingCaptureJob> findByIdAndDoctorAccountId(Long id,Long doctorAccountId);
    /** Latest task for a visit, including failed tasks, for the owning outpatient doctor. */
    Optional<TrainingCaptureJob> findFirstByRegistrationIdAndDoctorAccountIdOrderByIdDesc(Long registrationId, Long doctorAccountId);
    List<TrainingCaptureJob> findByStatusIn(Collection<String> statuses);
    /** A queued job can be dispatched more than once, but only one worker may
     * collect it. The compare-and-set is also safe across JVMs. */
    @Modifying(clearAutomatically=true, flushAutomatically=true)
    @Query("update TrainingCaptureJob j set j.status='COLLECTING', j.currentStage='读取问诊、分诊、检查和检验', j.progress=15, j.workerToken=:worker, j.leaseExpiresAt=:lease, j.updatedAt=CURRENT_TIMESTAMP where j.id=:id and j.status='QUEUED'")
    int claimQueued(@Param("id") Long id, @Param("worker") String worker, @Param("lease") LocalDateTime lease);
    @Modifying(clearAutomatically=true, flushAutomatically=true)
    @Query("update TrainingCaptureJob j set j.leaseExpiresAt=:lease, j.updatedAt=CURRENT_TIMESTAMP where j.id=:id and j.workerToken=:worker and j.leaseExpiresAt>CURRENT_TIMESTAMP and j.status in ('COLLECTING','REDACTING','AI_PROCESSING')")
    int heartbeat(@Param("id") Long id, @Param("worker") String worker, @Param("lease") LocalDateTime lease);
    /** Atomic expiry check avoids racing an active worker's next heartbeat. */
    @Modifying(clearAutomatically=true, flushAutomatically=true)
    @Query("update TrainingCaptureJob j set j.status='FAILED', j.failureReason='服务重启或执行租约过期，请重试采集任务', j.leaseExpiresAt=null, j.updatedAt=CURRENT_TIMESTAMP where (j.status in ('COLLECTING','REDACTING','AI_PROCESSING') and ((j.leaseExpiresAt is not null and j.leaseExpiresAt<:now) or (j.leaseExpiresAt is null and j.updatedAt<:stale))) or (j.status='QUEUED' and j.updatedAt<:stale)")
    int failExpired(@Param("now") LocalDateTime now, @Param("stale") LocalDateTime stale);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from TrainingCaptureJob j where j.id=:id")
    Optional<TrainingCaptureJob> lock(@Param("id") Long id);
}
