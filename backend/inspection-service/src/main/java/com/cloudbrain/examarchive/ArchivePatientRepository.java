package com.cloudbrain.examarchive;

import com.cloudbrain.patient.domain.Patient;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ArchivePatientRepository extends JpaRepository<Patient,Long> {
    @Query("select p from Patient p where exists (select o.id from ExamOrder o where o.patient.id=p.id and o.status='COMPLETED') "
            +"and (:keyword='' or lower(p.name) like lower(concat('%',:keyword,'%')) or p.phone like concat('%',:keyword,'%') or p.id=:patientId)")
    Page<Patient> search(@Param("keyword") String keyword,@Param("patientId") Long patientId,Pageable pageable);
}
