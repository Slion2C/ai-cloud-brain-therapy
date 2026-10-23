package com.cloudbrain.examorder.repository;

import com.cloudbrain.examorder.domain.ExamDeviceRequirement;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExamDeviceRequirementRepository extends JpaRepository<ExamDeviceRequirement, Long> {
    @org.springframework.data.jpa.repository.Query("select r from ExamDeviceRequirement r where r.examItemId in (select i.id from ExamItem i where i.name = :name)")
    java.util.Optional<ExamDeviceRequirement> findByExamItemName(@org.springframework.data.repository.query.Param("name") String name);
}
