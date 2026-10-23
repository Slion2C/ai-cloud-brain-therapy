package com.cloudbrain.pharmacy.domain;

import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.prescription.domain.Prescription;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "pharmacy_transaction")
public class PharmacyTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prescription_id")
    private Prescription prescription;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "patient_id")
    private Patient patient;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "operator_account_id", nullable = false)
    private DoctorAccount operator;

    @Column(nullable = false, length = 32)
    private String transactionType;

    @Column(nullable = false, length = 128)
    private String drugName;

    @Column(nullable = false, length = 128)
    private String specification;

    @Column(nullable = false)
    private Integer quantity;

    @Column(nullable = false)
    private Integer beforeStock;

    @Column(nullable = false)
    private Integer afterStock;

    @Column(length = 500)
    private String remark;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    protected PharmacyTransaction() {
    }

    public PharmacyTransaction(Prescription prescription,
                               Patient patient,
                               DoctorAccount operator,
                               String transactionType,
                               String drugName,
                               String specification,
                               Integer quantity,
                               Integer beforeStock,
                               Integer afterStock,
                               String remark) {
        this.prescription = prescription;
        this.patient = patient;
        this.operator = operator;
        this.transactionType = transactionType;
        this.drugName = drugName;
        this.specification = specification;
        this.quantity = quantity;
        this.beforeStock = beforeStock;
        this.afterStock = afterStock;
        this.remark = remark;
    }

    public Long getId() { return id; }
    public Prescription getPrescription() { return prescription; }
    public Patient getPatient() { return patient; }
    public DoctorAccount getOperator() { return operator; }
    public String getTransactionType() { return transactionType; }
    public String getDrugName() { return drugName; }
    public String getSpecification() { return specification; }
    public Integer getQuantity() { return quantity; }
    public Integer getBeforeStock() { return beforeStock; }
    public Integer getAfterStock() { return afterStock; }
    public String getRemark() { return remark; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
