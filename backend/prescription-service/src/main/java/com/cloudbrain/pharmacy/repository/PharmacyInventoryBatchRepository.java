package com.cloudbrain.pharmacy.repository;

import com.cloudbrain.pharmacy.domain.PharmacyInventoryBatch;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PharmacyInventoryBatchRepository extends JpaRepository<PharmacyInventoryBatch, Long> {

    boolean existsByInventoryIdAndBatchNo(Long inventoryId, String batchNo);

    boolean existsByInventoryIdAndBatchNoAndIdNot(Long inventoryId, String batchNo, Long id);

    @EntityGraph(attributePaths = {"inventory"})
    List<PharmacyInventoryBatch> findAllByOrderByUpdatedAtDesc();

    @EntityGraph(attributePaths = {"inventory"})
    List<PharmacyInventoryBatch> findByInventoryIdOrderByExpireDateAscIdAsc(Long inventoryId);

    @EntityGraph(attributePaths = {"inventory"})
    Optional<PharmacyInventoryBatch> findWithInventoryById(Long id);
}
