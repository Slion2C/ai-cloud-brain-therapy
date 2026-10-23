package com.cloudbrain.examlesion.repository;

import com.cloudbrain.examlesion.domain.ExamLesion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ExamLesionRepository extends JpaRepository<ExamLesion, Long> {
    List<ExamLesion> findByExamResultIdOrderByIdAsc(Long examResultId);
    void deleteByExamResultId(Long examResultId);
}
