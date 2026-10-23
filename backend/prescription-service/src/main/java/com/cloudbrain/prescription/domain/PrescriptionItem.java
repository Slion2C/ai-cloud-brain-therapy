package com.cloudbrain.prescription.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "prescription_item")
public class PrescriptionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prescription_id", nullable = false)
    private Prescription prescription;

    private String drugName;
    private String specification;
    private String dosage;
    private String frequency;
    private String usageMethod;
    private String quantity;
    private String notes;

    protected PrescriptionItem() {
    }

    public PrescriptionItem(String drugName,
                            String specification,
                            String dosage,
                            String frequency,
                            String usageMethod,
                            String quantity,
                            String notes) {
        this.drugName = drugName;
        this.specification = specification;
        this.dosage = dosage;
        this.frequency = frequency;
        this.usageMethod = usageMethod;
        this.quantity = quantity;
        this.notes = notes;
    }

    void attachTo(Prescription prescription) {
        this.prescription = prescription;
    }

    public Long getId() { return id; }
    public Prescription getPrescription() { return prescription; }
    public String getDrugName() { return drugName; }
    public String getSpecification() { return specification; }
    public String getDosage() { return dosage; }
    public String getFrequency() { return frequency; }
    public String getUsageMethod() { return usageMethod; }
    public String getQuantity() { return quantity; }
    public String getNotes() { return notes; }
}
