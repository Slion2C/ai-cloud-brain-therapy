package com.cloudbrain.training;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TrainingCaseConsentRepository extends JpaRepository<TrainingCaseConsentRequest, Long> {
    List<TrainingCaseConsentRequest> findByPatientIdOrderByRequestedAtDesc(Long patientId);

    List<TrainingCaseConsentRequest> findByCaseIdOrderByRequestedAtDesc(Long caseId);

    @Query("select r from TrainingCaseConsentRequest r where r.caseId=:caseId and r.caseRevision=:revision and r.status in :statuses order by r.id desc")
    List<TrainingCaseConsentRequest> findForCaseRevision(@Param("caseId") Long caseId,
                                                         @Param("revision") int revision,
                                                         @Param("statuses") Collection<String> statuses);

    @Query("select r from TrainingCaseConsentRequest r where r.status in ('PENDING','CONSENTED') and r.expiresAt<=:now")
    List<TrainingCaseConsentRequest> findExpired(@Param("now") LocalDateTime now);

    @Query("select r from TrainingCaseConsentRequest r where r.caseId=:caseId and r.caseRevision=:revision and r.patientId=:patientId and r.status in :statuses order by r.id desc")
    List<TrainingCaseConsentRequest> findForPatientCaseRevision(@Param("caseId") Long caseId,
                                                                @Param("revision") int revision,
                                                                @Param("patientId") Long patientId,
                                                                @Param("statuses") Collection<String> statuses);

    Optional<TrainingCaseConsentRequest> findByIdAndPatientId(Long id, Long patientId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from TrainingCaseConsentRequest r where r.id=:id and r.patientId=:patientId")
    Optional<TrainingCaseConsentRequest> lockOwned(@Param("id") Long id, @Param("patientId") Long patientId);
}
