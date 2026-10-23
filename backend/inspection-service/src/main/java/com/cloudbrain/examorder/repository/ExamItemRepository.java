package com.cloudbrain.examorder.repository;

import com.cloudbrain.examorder.domain.ExamItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ExamItemRepository extends JpaRepository<ExamItem, Long> {

    Optional<ExamItem> findByName(String name);

    boolean existsByName(String name);

    List<ExamItem> findByEnabledTrueOrderByNameAsc();
}
