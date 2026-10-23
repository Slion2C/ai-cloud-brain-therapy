package com.cloudbrain.pharmacy.repository;

import com.cloudbrain.pharmacy.domain.PharmacyInventory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PharmacyInventoryRepository extends JpaRepository<PharmacyInventory, Long> {

    boolean existsByDrugNameAndSpecification(String drugName, String specification);

    Optional<PharmacyInventory> findByDrugNameAndSpecification(String drugName, String specification);

    List<PharmacyInventory> findByEnabledTrueOrderByDrugNameAscSpecificationAsc();
}
