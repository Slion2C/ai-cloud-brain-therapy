package com.cloudbrain.doctor.repository;

import com.cloudbrain.doctor.domain.Doctor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DoctorRepository extends JpaRepository<Doctor, Long> {

    @Override
    @EntityGraph(attributePaths = "department")
    Optional<Doctor> findById(Long id);

    Optional<Doctor> findByNameAndDepartmentName(String name, String departmentName);

    List<Doctor> findByDepartmentIdAndEnabledTrue(Long departmentId);
}