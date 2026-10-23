package com.cloudbrain.labworkflow;
import com.cloudbrain.patient.domain.Patient;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.*;
public interface LabPatientRepository extends JpaRepository<Patient,Long> {
    @Query("select p from Patient p where (lower(p.name) like lower(concat('%',:q,'%')) or p.phone like concat('%',:q,'%') or p.id=:id) and exists (select r.id from LabResult r where r.patient.id=p.id) order by p.id desc")
    Page<Patient> search(@Param("q") String q,@Param("id") Long id,Pageable pageable);
}
