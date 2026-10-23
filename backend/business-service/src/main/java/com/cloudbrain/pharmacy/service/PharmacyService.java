package com.cloudbrain.pharmacy.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.notification.service.NotificationService;
import com.cloudbrain.pharmacy.domain.PharmacyInventory;
import com.cloudbrain.pharmacy.domain.PharmacyTransaction;
import com.cloudbrain.pharmacy.dto.PharmacyConfirmRequest;
import com.cloudbrain.pharmacy.dto.PharmacyInventoryResponse;
import com.cloudbrain.pharmacy.dto.PharmacyInventoryUpdateRequest;
import com.cloudbrain.pharmacy.dto.PharmacyPrescriptionItemResponse;
import com.cloudbrain.pharmacy.dto.PharmacyPrescriptionResponse;
import com.cloudbrain.pharmacy.dto.PharmacyTransactionResponse;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryRepository;
import com.cloudbrain.pharmacy.repository.PharmacyTransactionRepository;
import com.cloudbrain.prescription.domain.Prescription;
import com.cloudbrain.prescription.domain.PrescriptionItem;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class PharmacyService {

    private static final Pattern LEADING_NUMBER = Pattern.compile("(\\d+)");

    private final PrescriptionRepository prescriptionRepository;
    private final PharmacyInventoryRepository inventoryRepository;
    private final PharmacyTransactionRepository transactionRepository;
    private final NotificationService notificationService;

    public PharmacyService(PrescriptionRepository prescriptionRepository,
                           PharmacyInventoryRepository inventoryRepository,
                           PharmacyTransactionRepository transactionRepository,
                           NotificationService notificationService) {
        this.prescriptionRepository = prescriptionRepository;
        this.inventoryRepository = inventoryRepository;
        this.transactionRepository = transactionRepository;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public List<PharmacyPrescriptionResponse> dispenseList(DoctorAccount account, String keyword) {
        requirePharmacy(account);
        return searchByStatus("PENDING_DISPENSE", keyword).stream()
                .map(this::withStock)
                .toList();
    }

    @Transactional
    public PharmacyPrescriptionResponse confirmDispense(DoctorAccount account, PharmacyConfirmRequest request) {
        requirePharmacy(account);
        Prescription prescription = requirePrescription(request == null ? null : request.prescriptionId());
        if (!"PENDING_DISPENSE".equals(prescription.getStatus())) {
            throw new BusinessException(400, "只有待发药处方可以确认发药");
        }
        for (PrescriptionItem item : prescription.getItems()) {
            PharmacyInventory inventory = requireInventory(item);
            int quantity = parseQuantity(item.getQuantity());
            if (inventory.getStockQuantity() < quantity) {
                throw new BusinessException(400, item.getDrugName() + "库存不足，无法发药");
            }
        }
        for (PrescriptionItem item : prescription.getItems()) {
            PharmacyInventory inventory = requireInventory(item);
            int quantity = parseQuantity(item.getQuantity());
            int before = inventory.getStockQuantity();
            inventory.decrease(quantity);
            inventoryRepository.save(inventory);
            saveTransaction(prescription, account, "DISPENSE", item, quantity, before, inventory.getStockQuantity(), "纭鍙戣嵂");
        }
        prescription.markDispensed();
        prescriptionRepository.save(prescription);
        notificationService.create(
                "PATIENT",
                prescription.getPatient().getId(),
                "PHARMACY_DISPENSED",
                "处方已发药",
                "处方 " + prescription.getPrescriptionNo() + " 已完成发药。"
        );
        return withStock(prescription);
    }

    @Transactional(readOnly = true)
    public List<PharmacyPrescriptionResponse> returnList(DoctorAccount account, String keyword) {
        requirePharmacy(account);
        return searchByStatus("DISPENSED", keyword).stream()
                .map(this::withStock)
                .toList();
    }

    @Transactional
    public PharmacyPrescriptionResponse confirmReturn(DoctorAccount account, PharmacyConfirmRequest request) {
        requirePharmacy(account);
        Prescription prescription = requirePrescription(request == null ? null : request.prescriptionId());
        if (!"DISPENSED".equals(prescription.getStatus())) {
            throw new BusinessException(400, "只有已发药处方可以退药");
        }
        String reason = request.reason() == null || request.reason().isBlank() ? "药房确认退药" : request.reason().trim();
        for (PrescriptionItem item : prescription.getItems()) {
            PharmacyInventory inventory = requireInventory(item);
            int quantity = parseQuantity(item.getQuantity());
            int before = inventory.getStockQuantity();
            inventory.increase(quantity);
            inventoryRepository.save(inventory);
            saveTransaction(prescription, account, "RETURN", item, quantity, before, inventory.getStockQuantity(), reason);
        }
        prescription.markReturned();
        prescriptionRepository.save(prescription);
        return withStock(prescription);
    }

    @Transactional(readOnly = true)
    public List<PharmacyInventoryResponse> inventoryList(DoctorAccount account) {
        requirePharmacy(account);
        return inventoryRepository.findByEnabledTrueOrderByDrugNameAscSpecificationAsc().stream()
                .map(PharmacyInventoryResponse::of)
                .toList();
    }

    @Transactional
    public PharmacyInventoryResponse updateInventory(DoctorAccount account, PharmacyInventoryUpdateRequest request) {
        requirePharmacy(account);
        if (request == null || request.inventoryId() == null) {
            throw new BusinessException(400, "搴撳瓨 ID 涓嶈兘涓虹┖");
        }
        if (request.stockQuantity() == null || request.stockQuantity() < 0) {
            throw new BusinessException(400, "搴撳瓨鏁伴噺涓嶈兘灏忎簬 0");
        }
        PharmacyInventory inventory = inventoryRepository.findById(request.inventoryId())
                .orElseThrow(() -> new BusinessException(404, "库存记录不存在"));
        int before = inventory.getStockQuantity();
        inventory.setStockQuantity(request.stockQuantity());
        inventory.setWarningThreshold(request.warningThreshold());
        PharmacyInventory saved = inventoryRepository.save(inventory);
        transactionRepository.save(new PharmacyTransaction(
                null,
                null,
                account,
                "ADJUST",
                inventory.getDrugName(),
                inventory.getSpecification(),
                Math.abs(saved.getStockQuantity() - before),
                before,
                saved.getStockQuantity(),
                request.remark() == null ? "库存手工调整" : request.remark().trim()
        ));
        return PharmacyInventoryResponse.of(saved);
    }

    @Transactional(readOnly = true)
    public List<PharmacyTransactionResponse> transactionList(DoctorAccount account, String type) {
        requirePharmacy(account);
        String normalized = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
        if (normalized.isBlank() || "ALL".equals(normalized)) {
            return transactionRepository.findTop100ByOrderByCreatedAtDesc().stream()
                    .map(PharmacyTransactionResponse::of)
                    .toList();
        }
        return transactionRepository.findTop100ByTransactionTypeOrderByCreatedAtDesc(normalized).stream()
                .map(PharmacyTransactionResponse::of)
                .toList();
    }

    private List<Prescription> searchByStatus(String status, String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return prescriptionRepository.findByStatusOrderByCreatedAtDesc(status);
        }
        String value = keyword.trim();
        List<Prescription> result = new ArrayList<>();
        result.addAll(prescriptionRepository.findByStatusAndPrescriptionNoContainingIgnoreCaseOrderByCreatedAtDesc(status, value));
        result.addAll(prescriptionRepository.findByStatusAndPatientNameContainingIgnoreCaseOrderByCreatedAtDesc(status, value));
        result.addAll(prescriptionRepository.findByStatusAndRegistrationRegistrationNoContainingIgnoreCaseOrderByCreatedAtDesc(status, value));
        return result.stream().distinct().toList();
    }

    private PharmacyPrescriptionResponse withStock(Prescription prescription) {
        PharmacyPrescriptionResponse base = PharmacyPrescriptionResponse.of(prescription);
        List<PharmacyPrescriptionItemResponse> items = prescription.getItems().stream()
                .map(item -> {
                    PharmacyInventory inventory = inventoryRepository
                            .findByDrugNameAndSpecification(item.getDrugName(), item.getSpecification())
                            .orElse(null);
                    Integer stock = inventory == null ? 0 : inventory.getStockQuantity();
                    boolean enough = stock >= parseQuantity(item.getQuantity());
                    return PharmacyPrescriptionItemResponse.of(item).withStock(stock, enough);
                })
                .toList();
        return new PharmacyPrescriptionResponse(
                base.prescriptionId(),
                base.prescriptionNo(),
                base.outpatientNo(),
                base.patientId(),
                base.patientName(),
                base.diagnosis(),
                base.doctorName(),
                base.departmentName(),
                base.status(),
                base.statusLabel(),
                base.createdAt(),
                items
        );
    }

    private Prescription requirePrescription(Long prescriptionId) {
        if (prescriptionId == null) {
            throw new BusinessException(400, "澶勬柟 ID 涓嶈兘涓虹┖");
        }
        return prescriptionRepository.findWithItemsById(prescriptionId)
                .orElseThrow(() -> new BusinessException(404, "处方不存在"));
    }

    private PharmacyInventory requireInventory(PrescriptionItem item) {
        return inventoryRepository.findByDrugNameAndSpecification(item.getDrugName(), item.getSpecification())
                .orElseThrow(() -> new BusinessException(400, item.getDrugName() + "未配置库存"));
    }

    private void saveTransaction(Prescription prescription,
                                 DoctorAccount account,
                                 String type,
                                 PrescriptionItem item,
                                 int quantity,
                                 int before,
                                 int after,
                                 String remark) {
        transactionRepository.save(new PharmacyTransaction(
                prescription,
                prescription.getPatient(),
                account,
                type,
                item.getDrugName(),
                item.getSpecification(),
                quantity,
                before,
                after,
                remark
        ));
    }

    private int parseQuantity(String quantity) {
        if (quantity == null || quantity.isBlank()) {
            return 1;
        }
        Matcher matcher = LEADING_NUMBER.matcher(quantity);
        if (matcher.find()) {
            return Math.max(1, Integer.parseInt(matcher.group(1)));
        }
        return 1;
    }

    private void requirePharmacy(DoctorAccount account) {
        if (!"pharmacy".equals(account.getRoleId())) {
            throw new BusinessException(403, "仅药房管理员可操作药房模块");
        }
    }
}



