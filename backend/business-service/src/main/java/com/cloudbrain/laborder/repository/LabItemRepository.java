package com.cloudbrain.laborder.repository;

import com.cloudbrain.laborder.domain.LabItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LabItemRepository extends JpaRepository<LabItem, Long> {

    Optional<LabItem> findByName(String name);

    boolean existsByName(String name);

    List<LabItem> findByEnabledTrueOrderByNameAsc();
}
