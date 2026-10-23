package com.cloudbrain.pharmacy.repository;

import com.cloudbrain.pharmacy.domain.PharmacyTransaction;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PharmacyTransactionRepository extends JpaRepository<PharmacyTransaction, Long> {

    @EntityGraph(attributePaths = {"prescription", "patient", "operator"})
    List<PharmacyTransaction> findTop100ByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"prescription", "patient", "operator"})
    List<PharmacyTransaction> findTop100ByTransactionTypeOrderByCreatedAtDesc(String transactionType);

    @EntityGraph(attributePaths = {"prescription", "patient", "operator", "batch"})
    List<PharmacyTransaction> findByPrescriptionIdAndTransactionTypeOrderByCreatedAtAsc(Long prescriptionId, String transactionType);
}
