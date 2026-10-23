package com.cloudbrain.examresult.repository;

import com.cloudbrain.examresult.domain.ExamResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ExamResultRepository extends JpaRepository<ExamResult, Long> {

    boolean existsByPatientId(Long patientId);

    List<ExamResult> findByPatientIdOrderByExamTimeDesc(Long patientId);

    List<ExamResult> findTop2ByPatientIdOrderByExamTimeDesc(Long patientId);

    Optional<ExamResult> findByExamNo(String examNo);
}
