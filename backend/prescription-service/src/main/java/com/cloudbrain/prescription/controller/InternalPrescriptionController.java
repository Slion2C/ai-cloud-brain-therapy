package com.cloudbrain.prescription.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.prescription.dto.InternalPrescriptionSummary;
import com.cloudbrain.prescription.dto.PrescriptionResponse;
import com.cloudbrain.prescription.domain.Prescription;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/internal/prescriptions")
public class InternalPrescriptionController {

    private final PrescriptionRepository prescriptionRepository;
    private final PharmacyInventoryRepository pharmacyInventoryRepository;

    public InternalPrescriptionController(PrescriptionRepository prescriptionRepository,
                                          PharmacyInventoryRepository pharmacyInventoryRepository) {
        this.prescriptionRepository = prescriptionRepository;
        this.pharmacyInventoryRepository = pharmacyInventoryRepository;
    }

    @GetMapping("/patients/{patientId}/recent")
    public Result<List<InternalPrescriptionSummary>> recentByPatient(@PathVariable Long patientId,
                                                                     @RequestParam(defaultValue = "2") int limit) {
        return Result.success(prescriptionRepository.findByPatientIdOrderByCreatedAtDesc(patientId).stream()
                .limit(Math.max(1, limit))
                .map(InternalPrescriptionSummary::from)
                .toList());
    }

    @GetMapping("/registrations/{registrationId}/status")
    public Result<PrescriptionStatusResponse> byRegistration(@PathVariable Long registrationId) {
        return Result.success(prescriptionRepository.findTopByRegistrationIdOrderByCreatedAtDesc(registrationId)
                .map(prescription -> new PrescriptionStatusResponse(
                        registrationId,
                        true,
                        prescription.getId(),
                        prescription.getStatus()
                ))
                .orElseGet(() -> new PrescriptionStatusResponse(registrationId, false, null, null)));
    }

    @GetMapping("/{prescriptionId}/detail")
    public Result<PrescriptionResponse> detail(@PathVariable Long prescriptionId) {
        return prescriptionRepository.findWithItemsById(prescriptionId)
                .map(prescription -> Result.success(PrescriptionResponse.of(prescription)))
                .orElseGet(() -> Result.fail(404, "处方不存在"));
    }

    @GetMapping("/pending-dispense")
    public Result<List<PrescriptionTaskSummaryResponse>> pendingDispense(@RequestParam(defaultValue = "5") int limit) {
        return Result.success(prescriptionRepository.findByStatusOrderByCreatedAtDesc("PENDING_DISPENSE").stream()
                .limit(Math.max(1, limit))
                .map(this::toTaskSummary)
                .toList());
    }

    @GetMapping("/pharmacy/inventory-stats")
    public Result<PharmacyInventoryStatsResponse> pharmacyInventoryStats() {
        long lowStockCount = pharmacyInventoryRepository.findByEnabledTrueOrderByDrugNameAscSpecificationAsc().stream()
                .filter(inventory -> inventory.getStockQuantity() <= inventory.getWarningThreshold())
                .count();
        return Result.success(new PharmacyInventoryStatsResponse(lowStockCount));
    }

    private PrescriptionTaskSummaryResponse toTaskSummary(Prescription prescription) {
        var firstItem = prescription.getItems().stream().findFirst().orElse(null);
        return new PrescriptionTaskSummaryResponse(
                prescription.getId(),
                prescription.getPatient().getId(),
                prescription.getPatient().getName(),
                prescription.getPrescriptionNo(),
                prescription.getDiagnosis(),
                prescription.getStatus(),
                firstItem == null ? null : firstItem.getDrugName(),
                firstItem == null ? null : firstItem.getSpecification(),
                prescription.getCreatedAt()
        );
    }

    public record PrescriptionStatusResponse(Long registrationId, boolean hasPrescription,
                                             Long currentPrescriptionId, String status) {
    }

    public record PrescriptionTaskSummaryResponse(Long prescriptionId, Long patientId, String patientName,
                                                  String prescriptionNo, String diagnosis, String status,
                                                  String firstDrugName, String firstDrugSpecification,
                                                  java.time.LocalDateTime createdAt) {
    }

    public record PharmacyInventoryStatsResponse(long lowStockCount) {
    }
}
