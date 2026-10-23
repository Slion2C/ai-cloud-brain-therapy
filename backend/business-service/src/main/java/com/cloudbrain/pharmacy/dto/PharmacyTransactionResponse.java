package com.cloudbrain.pharmacy.dto;

import com.cloudbrain.pharmacy.domain.PharmacyTransaction;

import java.time.LocalDateTime;

public record PharmacyTransactionResponse(
        Long transactionId,
        Long prescriptionId,
        String prescriptionNo,
        Long patientId,
        String patientName,
        String operatorName,
        String transactionType,
        String drugName,
        String specification,
        Integer quantity,
        Integer beforeStock,
        Integer afterStock,
        String remark,
        LocalDateTime createdAt
) {
    public static PharmacyTransactionResponse of(PharmacyTransaction transaction) {
        return new PharmacyTransactionResponse(
                transaction.getId(),
                transaction.getPrescription() == null ? null : transaction.getPrescription().getId(),
                transaction.getPrescription() == null ? "" : transaction.getPrescription().getPrescriptionNo(),
                transaction.getPatient() == null ? null : transaction.getPatient().getId(),
                transaction.getPatient() == null ? "" : transaction.getPatient().getName(),
                transaction.getOperator().getName(),
                transaction.getTransactionType(),
                transaction.getDrugName(),
                transaction.getSpecification(),
                transaction.getQuantity(),
                transaction.getBeforeStock(),
                transaction.getAfterStock(),
                transaction.getRemark(),
                transaction.getCreatedAt()
        );
    }
}
