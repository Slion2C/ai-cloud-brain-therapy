package com.cloudbrain.pharmacy.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.pharmacy.domain.PharmacyInventory;
import com.cloudbrain.pharmacy.domain.PharmacyInventoryBatch;
import com.cloudbrain.pharmacy.domain.PharmacyTransaction;
import com.cloudbrain.pharmacy.dto.PharmacyBatchAdjustRequest;
import com.cloudbrain.pharmacy.dto.PharmacyBatchAdjustResponse;
import com.cloudbrain.pharmacy.dto.PharmacyBatchDispenseResponse;
import com.cloudbrain.pharmacy.dto.PharmacyBatchListResponse;
import com.cloudbrain.pharmacy.dto.PharmacyBatchResponse;
import com.cloudbrain.pharmacy.dto.PharmacyBatchReturnResponse;
import com.cloudbrain.pharmacy.dto.PharmacyBatchSaveRequest;
import com.cloudbrain.pharmacy.dto.PharmacyBatchStatusRequest;
import com.cloudbrain.pharmacy.dto.PharmacyBatchStatusResponse;
import com.cloudbrain.pharmacy.dto.PharmacyConfirmRequest;
import com.cloudbrain.pharmacy.dto.PharmacyInventoryResponse;
import com.cloudbrain.pharmacy.dto.PharmacyInventoryUpdateRequest;
import com.cloudbrain.pharmacy.dto.PharmacyPrescriptionItemResponse;
import com.cloudbrain.pharmacy.dto.PharmacyPrescriptionResponse;
import com.cloudbrain.pharmacy.dto.PharmacyTransactionResponse;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryBatchRepository;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryRepository;
import com.cloudbrain.pharmacy.repository.PharmacyTransactionRepository;
import com.cloudbrain.prescription.domain.Prescription;
import com.cloudbrain.prescription.domain.PrescriptionItem;
import com.cloudbrain.prescription.domain.PrescriptionReviewSnapshot;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class PharmacyService {

    private static final Pattern LEADING_NUMBER = Pattern.compile("(\\d+)");
    private static final String TRANSACTION_ADJUST = "INVENTORY_ADJUST";

    private final PrescriptionRepository prescriptionRepository;
    private final PharmacyInventoryRepository inventoryRepository;
    private final PharmacyInventoryBatchRepository batchRepository;
    private final PharmacyTransactionRepository transactionRepository;
    private final NotificationInternalClient notificationInternalClient;
    private final PharmacyReviewService pharmacyReviewService;

    public PharmacyService(PrescriptionRepository prescriptionRepository,
                           PharmacyInventoryRepository inventoryRepository,
                           PharmacyInventoryBatchRepository batchRepository,
                           PharmacyTransactionRepository transactionRepository,
                           NotificationInternalClient notificationInternalClient,
                           PharmacyReviewService pharmacyReviewService) {
        this.prescriptionRepository = prescriptionRepository;
        this.inventoryRepository = inventoryRepository;
        this.batchRepository = batchRepository;
        this.transactionRepository = transactionRepository;
        this.notificationInternalClient = notificationInternalClient;
        this.pharmacyReviewService = pharmacyReviewService;
    }

    @Transactional(readOnly = true)
    public List<PharmacyPrescriptionResponse> dispenseList(DoctorAccount account, String keyword) {
        requirePharmacy(account);
        return searchByStatus("PENDING_DISPENSE", keyword).stream()
                .map(this::withStock)
                .toList();
    }

    @Transactional
    public PharmacyBatchDispenseResponse confirmDispense(DoctorAccount account, PharmacyConfirmRequest request) {
        requirePharmacy(account);
        Prescription prescription = requirePrescription(request == null ? null : request.prescriptionId());
        if (!"PENDING_DISPENSE".equals(prescription.getStatus())) {
            throw new BusinessException(400, "只有待发药处方可以确认发药");
        }
        PrescriptionReviewSnapshot reviewSnapshot = pharmacyReviewService.acknowledgeForDispense(
                account,
                request == null ? null : request.reviewSnapshotId(),
                prescription.getId(),
                request == null ? null : request.reviewAcknowledged(),
                request == null ? null : request.reviewNote()
        );

        List<DispensePlan> plans = buildDispensePlans(prescription, request);
        if (plans.isEmpty()) {
            throw new BusinessException(400, "发药明细不能为空");
        }

        List<Long> transactionIds = new ArrayList<>();
        List<PharmacyBatchDispenseResponse.Item> responseItems = new ArrayList<>();
        Map<Long, PharmacyInventory> touchedInventories = new HashMap<>();
        String remark = request == null || isBlank(request.remark()) ? "窗口发药" : request.remark().trim();

        for (DispensePlan plan : plans) {
            PharmacyInventoryBatch batch = plan.batch();
            int before = batch.getMinUnitQuantity();
            batch.decrease(plan.minUnitQuantity());
            batchRepository.save(batch);
            syncInventoryStock(batch.getInventory());
            touchedInventories.put(batch.getInventory().getId(), batch.getInventory());
            PharmacyTransaction transaction = transactionRepository.save(new PharmacyTransaction(
                    prescription,
                    prescription.getPatient(),
                    account,
                    "DISPENSE",
                    batch.getInventory().getDrugName(),
                    batch.getInventory().getSpecification(),
                    plan.minUnitQuantity(),
                    before,
                    batch.getMinUnitQuantity(),
                    remark,
                    batch,
                    plan.minUnitQuantity(),
                    reviewSnapshot.getId()
            ));
            transactionIds.add(transaction.getId());
            responseItems.add(new PharmacyBatchDispenseResponse.Item(
                    batch.getInventory().getId(),
                    batch.getInventory().getDrugName(),
                    batch.getId(),
                    batch.getBatchNo(),
                    plan.minUnitQuantity(),
                    batch.getMinUnitQuantity()
            ));
        }
        touchedInventories.values().forEach(inventoryRepository::save);
        prescription.markDispensed();
        prescriptionRepository.save(prescription);
        createPatientNotification(
                prescription.getPatient().getId(),
                "PHARMACY_DISPENSED",
                "处方已发药",
                "处方 " + prescription.getPrescriptionNo() + " 已完成发药。"
        );
        return new PharmacyBatchDispenseResponse(prescription.getId(), prescription.getStatus(), transactionIds, responseItems, LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public List<PharmacyPrescriptionResponse> returnList(DoctorAccount account, String keyword) {
        requirePharmacy(account);
        List<Prescription> result = new ArrayList<>();
        result.addAll(searchByStatus("DISPENSED", keyword));
        result.addAll(searchByStatus("RETURNED_PARTIAL", keyword));
        return result.stream().distinct().map(this::withStock).toList();
    }

    @Transactional
    public PharmacyBatchReturnResponse confirmReturn(DoctorAccount account, PharmacyConfirmRequest request) {
        requirePharmacy(account);
        Prescription prescription = requirePrescription(request == null ? null : request.prescriptionId());
        if (!"DISPENSED".equals(prescription.getStatus()) && !"RETURNED_PARTIAL".equals(prescription.getStatus())) {
            throw new BusinessException(400, "只有已发药处方可以退药");
        }

        List<ReturnPlan> plans = buildReturnPlans(prescription, request);
        if (plans.isEmpty()) {
            throw new BusinessException(400, "退药明细不能为空");
        }

        List<Long> transactionIds = new ArrayList<>();
        List<PharmacyBatchReturnResponse.Item> responseItems = new ArrayList<>();
        Map<Long, PharmacyInventory> touchedInventories = new HashMap<>();
        String reason = request == null || isBlank(request.reason()) ? "药房确认退药" : request.reason().trim();

        for (ReturnPlan plan : plans) {
            PharmacyInventoryBatch batch = plan.batch();
            int before = batch.getMinUnitQuantity();
            batch.increase(plan.minUnitQuantity());
            batchRepository.save(batch);
            syncInventoryStock(batch.getInventory());
            touchedInventories.put(batch.getInventory().getId(), batch.getInventory());
            PharmacyTransaction transaction = transactionRepository.save(new PharmacyTransaction(
                    prescription,
                    prescription.getPatient(),
                    account,
                    "RETURN",
                    batch.getInventory().getDrugName(),
                    batch.getInventory().getSpecification(),
                    plan.minUnitQuantity(),
                    before,
                    batch.getMinUnitQuantity(),
                    reason,
                    batch,
                    plan.minUnitQuantity()
            ));
            transactionIds.add(transaction.getId());
            responseItems.add(new PharmacyBatchReturnResponse.Item(
                    batch.getInventory().getId(),
                    batch.getInventory().getDrugName(),
                    batch.getId(),
                    batch.getBatchNo(),
                    plan.minUnitQuantity(),
                    batch.getMinUnitQuantity()
            ));
        }
        touchedInventories.values().forEach(inventoryRepository::save);

        int dispensed = totalTransactionQuantity(prescription.getId(), "DISPENSE");
        int returned = totalTransactionQuantity(prescription.getId(), "RETURN");
        if (returned >= dispensed) {
            prescription.markReturned();
        } else {
            prescription.markReturnedPartial();
        }
        prescriptionRepository.save(prescription);
        return new PharmacyBatchReturnResponse(prescription.getId(), prescription.getStatus(), transactionIds, responseItems, LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public PharmacyBatchListResponse inventoryBatches(DoctorAccount account,
                                                      String keyword,
                                                      Long drugId,
                                                      String expireStatus,
                                                      Boolean enabled,
                                                      Integer page,
                                                      Integer pageSize) {
        requirePharmacy(account);
        String normalizedKeyword = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        String normalizedExpireStatus = expireStatus == null ? "" : expireStatus.trim().toUpperCase(Locale.ROOT);
        List<PharmacyBatchResponse> matched = batchRepository.findAllByOrderByUpdatedAtDesc().stream()
                .filter(batch -> drugId == null || Objects.equals(batch.getInventory().getId(), drugId))
                .filter(batch -> enabled == null || Objects.equals(batch.getEnabled(), enabled))
                .filter(batch -> normalizedExpireStatus.isBlank() || normalizedExpireStatus.equals(batch.expireStatus(LocalDate.now())))
                .filter(batch -> normalizedKeyword.isBlank()
                        || contains(batch.getInventory().getDrugName(), normalizedKeyword)
                        || contains(batch.getInventory().getSpecification(), normalizedKeyword)
                        || contains(batch.getBatchNo(), normalizedKeyword)
                        || contains(batch.getManufacturer(), normalizedKeyword))
                .map(PharmacyBatchResponse::of)
                .toList();
        int safePage = Math.max(1, page == null ? 1 : page);
        int safePageSize = Math.max(1, pageSize == null ? 20 : pageSize);
        int from = Math.min((safePage - 1) * safePageSize, matched.size());
        int to = Math.min(from + safePageSize, matched.size());
        return new PharmacyBatchListResponse((long) matched.size(), matched.subList(from, to));
    }

    @Transactional
    public PharmacyBatchResponse saveBatch(DoctorAccount account, PharmacyBatchSaveRequest request) {
        requirePharmacy(account);
        validateBatchSaveRequest(request);
        PharmacyInventory inventory = inventoryRepository.findById(request.drugId())
                .orElseThrow(() -> new BusinessException(404, "药品库存不存在"));
        Long batchId = request.batchId();
        boolean duplicated = batchId == null
                ? batchRepository.existsByInventoryIdAndBatchNo(inventory.getId(), request.batchNo().trim())
                : batchRepository.existsByInventoryIdAndBatchNoAndIdNot(inventory.getId(), request.batchNo().trim(), batchId);
        if (duplicated) {
            throw new BusinessException(400, "同一药品下批号已存在，请勿重复新增");
        }
        PharmacyInventoryBatch batch = batchId == null
                ? new PharmacyInventoryBatch(inventory, request.batchNo(), request.manufacturer(), request.productionDate(),
                request.expireDate(), request.packageUnit(), request.minUnit(), request.conversionRate(),
                request.packageQuantity(), request.location(), request.enabled())
                : batchRepository.findWithInventoryById(batchId)
                .orElseThrow(() -> new BusinessException(404, "批次不存在"));
        if (batchId != null) {
            if (!Objects.equals(batch.getInventory().getId(), inventory.getId())) {
                throw new BusinessException(400, "不能修改批次所属药品");
            }
            batch.updateBasicInfo(request.batchNo(), request.manufacturer(), request.productionDate(), request.expireDate(),
                    request.packageUnit(), request.minUnit(), request.conversionRate(), request.packageQuantity(),
                    request.location(), request.enabled());
        }
        PharmacyInventoryBatch saved = batchRepository.save(batch);
        syncInventoryStock(inventory);
        inventoryRepository.save(inventory);
        return PharmacyBatchResponse.of(saved);
    }

    @Transactional
    public PharmacyBatchStatusResponse updateBatchStatus(DoctorAccount account, PharmacyBatchStatusRequest request) {
        requirePharmacy(account);
        if (request == null || request.batchId() == null) {
            throw new BusinessException(400, "批次 ID 不能为空");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "启停状态不能为空");
        }
        PharmacyInventoryBatch batch = requireBatch(request.batchId());
        batch.setEnabled(request.enabled());
        PharmacyInventoryBatch saved = batchRepository.save(batch);
        syncInventoryStock(saved.getInventory());
        inventoryRepository.save(saved.getInventory());
        return new PharmacyBatchStatusResponse(saved.getId(), saved.getEnabled(), saved.getUpdatedAt());
    }

    @Transactional
    public PharmacyBatchAdjustResponse adjustBatch(DoctorAccount account, PharmacyBatchAdjustRequest request) {
        requirePharmacy(account);
        if (request == null || request.batchId() == null) {
            throw new BusinessException(400, "批次 ID 不能为空");
        }
        PharmacyInventoryBatch batch = requireBatch(request.batchId());
        String adjustType = normalize(request.adjustType());
        int quantity = convertToMinUnit(batch, request.quantity(), request.unit());
        int before = batch.getMinUnitQuantity();
        if ("INCREASE".equals(adjustType)) {
            batch.increase(quantity);
        } else if ("DECREASE".equals(adjustType)) {
            if (before - quantity < 0) {
                throw new BusinessException(400, "批次库存不能扣减为负数");
            }
            batch.decrease(quantity);
        } else if ("SET".equals(adjustType)) {
            batch.setMinUnitQuantity(quantity);
        } else {
            throw new BusinessException(400, "adjustType 仅支持 INCREASE / DECREASE / SET");
        }
        PharmacyInventoryBatch saved = batchRepository.save(batch);
        syncInventoryStock(saved.getInventory());
        inventoryRepository.save(saved.getInventory());
        int changed = Math.abs(saved.getMinUnitQuantity() - before);
        PharmacyTransaction transaction = transactionRepository.save(new PharmacyTransaction(
                null,
                null,
                account,
                TRANSACTION_ADJUST,
                saved.getInventory().getDrugName(),
                saved.getInventory().getSpecification(),
                changed,
                before,
                saved.getMinUnitQuantity(),
                isBlank(request.reason()) ? "批次库存调整" : request.reason().trim(),
                saved,
                changed
        ));
        return new PharmacyBatchAdjustResponse(saved.getId(), before, saved.getMinUnitQuantity(), transaction.getId(), TRANSACTION_ADJUST, saved.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public List<PharmacyInventoryResponse> inventoryList(DoctorAccount account) {
        requirePharmacyOrOutpatientDoctor(account);
        return inventoryRepository.findByEnabledTrueOrderByDrugNameAscSpecificationAsc().stream()
                .map(PharmacyInventoryResponse::of)
                .toList();
    }

    @Transactional
    public PharmacyInventoryResponse updateInventory(DoctorAccount account, PharmacyInventoryUpdateRequest request) {
        requirePharmacy(account);
        if (request == null || request.inventoryId() == null) {
            throw new BusinessException(400, "库存 ID 不能为空");
        }
        if (request.stockQuantity() == null || request.stockQuantity() < 0) {
            throw new BusinessException(400, "库存数量不能小于 0");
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
                TRANSACTION_ADJUST,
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

    private List<DispensePlan> buildDispensePlans(Prescription prescription, PharmacyConfirmRequest request) {
        List<PharmacyConfirmRequest.ItemRequest> items = request == null || request.items() == null || request.items().isEmpty()
                ? prescription.getItems().stream().map(item -> new PharmacyConfirmRequest.ItemRequest(item.getId(), null, parseQuantity(item.getQuantity()), null, null, null)).toList()
                : request.items();
        List<DispensePlan> plans = new ArrayList<>();
        Map<Long, Integer> plannedByBatch = new HashMap<>();
        for (PharmacyConfirmRequest.ItemRequest itemRequest : items) {
            PrescriptionItem item = requirePrescriptionItem(prescription, itemRequest.prescriptionItemId(), itemRequest.drugId());
            PharmacyInventory inventory = requireInventory(item);
            int need = itemRequest.quantity() == null ? parseQuantity(item.getQuantity()) : convertToMinUnit(inventory, itemRequest.quantity(), itemRequest.unit());
            if (itemRequest.batchAllocations() != null && !itemRequest.batchAllocations().isEmpty()) {
                int allocated = 0;
                for (PharmacyConfirmRequest.BatchAllocation allocation : itemRequest.batchAllocations()) {
                    PharmacyInventoryBatch batch = requireBatch(allocation.batchId());
                    ensureBatchBelongsToInventory(batch, inventory);
                    ensureBatchCanDispense(batch);
                    int minQty = convertToMinUnit(batch, allocation.quantity(), allocation.unit());
                    int alreadyPlanned = plannedByBatch.getOrDefault(batch.getId(), 0);
                    if (batch.availableMinUnitQuantity() - alreadyPlanned < minQty) {
                        throw new BusinessException(400, batch.getBatchNo() + " 批次库存不足");
                    }
                    plannedByBatch.merge(batch.getId(), minQty, Integer::sum);
                    allocated += minQty;
                    plans.add(new DispensePlan(batch, minQty));
                }
                if (allocated != need) {
                    throw new BusinessException(400, item.getDrugName() + " 批次分配数量必须等于发药数量");
                }
            } else {
                plans.addAll(autoAllocate(inventory, need, plannedByBatch));
            }
        }
        return plans;
    }

    private List<DispensePlan> autoAllocate(PharmacyInventory inventory, int need, Map<Long, Integer> plannedByBatch) {
        int remaining = need;
        List<DispensePlan> plans = new ArrayList<>();
        List<PharmacyInventoryBatch> batches = batchRepository.findByInventoryIdOrderByExpireDateAscIdAsc(inventory.getId()).stream()
                .filter(this::isDispensableBatch)
                .sorted(Comparator.comparing(PharmacyInventoryBatch::getExpireDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(PharmacyInventoryBatch::getId))
                .toList();
        for (PharmacyInventoryBatch batch : batches) {
            int available = batch.availableMinUnitQuantity() - plannedByBatch.getOrDefault(batch.getId(), 0);
            if (available <= 0) {
                continue;
            }
            int used = Math.min(remaining, available);
            plannedByBatch.merge(batch.getId(), used, Integer::sum);
            plans.add(new DispensePlan(batch, used));
            remaining -= used;
            if (remaining == 0) {
                break;
            }
        }
        if (remaining > 0) {
            throw new BusinessException(400, inventory.getDrugName() + " 批次库存不足，无法发药");
        }
        return plans;
    }

    private List<ReturnPlan> buildReturnPlans(Prescription prescription, PharmacyConfirmRequest request) {
        List<ReturnPlan> plans = new ArrayList<>();
        Map<Long, Integer> returnableByBatch = buildReturnableByBatch(prescription.getId());
        Map<Long, Integer> plannedReturn = new HashMap<>();
        if (request != null && request.items() != null && !request.items().isEmpty()) {
            for (PharmacyConfirmRequest.ItemRequest itemRequest : request.items()) {
                PrescriptionItem item = requirePrescriptionItem(prescription, itemRequest.prescriptionItemId(), itemRequest.drugId());
                PharmacyInventory inventory = requireInventory(item);
                int need = itemRequest.quantity() == null ? parseQuantity(item.getQuantity()) : convertToMinUnit(inventory, itemRequest.quantity(), itemRequest.unit());
                if (itemRequest.batchReturns() != null && !itemRequest.batchReturns().isEmpty()) {
                    int returned = 0;
                    for (PharmacyConfirmRequest.BatchReturn batchReturn : itemRequest.batchReturns()) {
                        PharmacyInventoryBatch batch = requireBatch(batchReturn.batchId());
                        ensureBatchBelongsToInventory(batch, inventory);
                        int minQty = convertToMinUnit(batch, batchReturn.quantity(), batchReturn.unit());
                        validateReturnable(returnableByBatch, plannedReturn, batch.getId(), minQty);
                        plannedReturn.merge(batch.getId(), minQty, Integer::sum);
                        returned += minQty;
                        plans.add(new ReturnPlan(batch, minQty));
                    }
                    if (returned != need) {
                        throw new BusinessException(400, item.getDrugName() + " 批次退回数量必须等于退药数量");
                    }
                } else {
                    plans.addAll(autoReturnByOriginalBatch(inventory, need, returnableByBatch, plannedReturn));
                }
            }
        } else {
            for (Map.Entry<Long, Integer> entry : returnableByBatch.entrySet()) {
                if (entry.getValue() <= 0) {
                    continue;
                }
                plans.add(new ReturnPlan(requireBatch(entry.getKey()), entry.getValue()));
                plannedReturn.put(entry.getKey(), entry.getValue());
            }
        }
        return plans;
    }

    private List<ReturnPlan> autoReturnByOriginalBatch(PharmacyInventory inventory,
                                                       int need,
                                                       Map<Long, Integer> returnableByBatch,
                                                       Map<Long, Integer> plannedReturn) {
        int remaining = need;
        List<ReturnPlan> plans = new ArrayList<>();
        for (PharmacyInventoryBatch batch : batchRepository.findByInventoryIdOrderByExpireDateAscIdAsc(inventory.getId())) {
            int returnable = returnableByBatch.getOrDefault(batch.getId(), 0) - plannedReturn.getOrDefault(batch.getId(), 0);
            if (returnable <= 0) {
                continue;
            }
            int used = Math.min(remaining, returnable);
            plannedReturn.merge(batch.getId(), used, Integer::sum);
            plans.add(new ReturnPlan(batch, used));
            remaining -= used;
            if (remaining == 0) {
                break;
            }
        }
        if (remaining > 0) {
            throw new BusinessException(400, inventory.getDrugName() + " 退药数量超过已发数量");
        }
        return plans;
    }

    private Map<Long, Integer> buildReturnableByBatch(Long prescriptionId) {
        Map<Long, Integer> result = new LinkedHashMap<>();
        for (PharmacyTransaction tx : transactionRepository.findByPrescriptionIdAndTransactionTypeOrderByCreatedAtAsc(prescriptionId, "DISPENSE")) {
            if (tx.getBatch() != null) {
                result.merge(tx.getBatch().getId(), tx.getMinUnitQuantity() == null ? tx.getQuantity() : tx.getMinUnitQuantity(), Integer::sum);
            }
        }
        for (PharmacyTransaction tx : transactionRepository.findByPrescriptionIdAndTransactionTypeOrderByCreatedAtAsc(prescriptionId, "RETURN")) {
            if (tx.getBatch() != null) {
                result.merge(tx.getBatch().getId(), -(tx.getMinUnitQuantity() == null ? tx.getQuantity() : tx.getMinUnitQuantity()), Integer::sum);
            }
        }
        return result;
    }

    private void validateReturnable(Map<Long, Integer> returnableByBatch, Map<Long, Integer> plannedReturn, Long batchId, int quantity) {
        int left = returnableByBatch.getOrDefault(batchId, 0) - plannedReturn.getOrDefault(batchId, 0);
        if (left < quantity) {
            throw new BusinessException(400, "退药数量超过已发数量");
        }
    }

    private Prescription requirePrescription(Long prescriptionId) {
        if (prescriptionId == null) {
            throw new BusinessException(400, "处方 ID 不能为空");
        }
        return prescriptionRepository.findWithItemsById(prescriptionId)
                .orElseThrow(() -> new BusinessException(404, "处方不存在"));
    }

    private PrescriptionItem requirePrescriptionItem(Prescription prescription, Long itemId, Long drugId) {
        if (itemId != null) {
            return prescription.getItems().stream()
                    .filter(item -> Objects.equals(item.getId(), itemId))
                    .findFirst()
                    .orElseThrow(() -> new BusinessException(404, "处方明细不存在"));
        }
        if (drugId != null) {
            return prescription.getItems().stream()
                    .filter(item -> inventoryRepository.findByDrugNameAndSpecification(item.getDrugName(), item.getSpecification())
                            .map(inventory -> Objects.equals(inventory.getId(), drugId))
                            .orElse(false))
                    .findFirst()
                    .orElseThrow(() -> new BusinessException(404, "处方明细不存在"));
        }
        if (prescription.getItems().size() == 1) {
            return prescription.getItems().get(0);
        }
        throw new BusinessException(400, "多药品处方必须传 prescriptionItemId 或 drugId");
    }

    private PharmacyInventory requireInventory(PrescriptionItem item) {
        return inventoryRepository.findByDrugNameAndSpecification(item.getDrugName(), item.getSpecification())
                .orElseThrow(() -> new BusinessException(400, item.getDrugName() + " 未配置库存"));
    }

    private PharmacyInventoryBatch requireBatch(Long batchId) {
        if (batchId == null) {
            throw new BusinessException(400, "批次 ID 不能为空");
        }
        return batchRepository.findWithInventoryById(batchId)
                .orElseThrow(() -> new BusinessException(404, "批次不存在"));
    }

    private void validateBatchSaveRequest(PharmacyBatchSaveRequest request) {
        if (request == null) {
            throw new BusinessException(400, "请求不能为空");
        }
        if (request.drugId() == null) {
            throw new BusinessException(400, "drugId 不能为空");
        }
        if (isBlank(request.batchNo())) {
            throw new BusinessException(400, "批号不能为空");
        }
        if (request.conversionRate() == null || request.conversionRate() <= 0) {
            throw new BusinessException(400, "换算比例必须大于 0");
        }
        if (request.packageQuantity() == null || request.packageQuantity() < 0) {
            throw new BusinessException(400, "包装库存数量不能小于 0");
        }
    }

    private void ensureBatchBelongsToInventory(PharmacyInventoryBatch batch, PharmacyInventory inventory) {
        if (!Objects.equals(batch.getInventory().getId(), inventory.getId())) {
            throw new BusinessException(400, "批次与药品不匹配");
        }
    }

    private void ensureBatchCanDispense(PharmacyInventoryBatch batch) {
        if (!isDispensableBatch(batch)) {
            throw new BusinessException(400, batch.getBatchNo() + " 批次已停用或已过期，不能发药");
        }
    }

    private boolean isDispensableBatch(PharmacyInventoryBatch batch) {
        return Boolean.TRUE.equals(batch.getEnabled()) && !"EXPIRED".equals(batch.expireStatus(LocalDate.now()));
    }

    private int convertToMinUnit(PharmacyInventory inventory, Integer quantity, String unit) {
        PharmacyInventoryBatch firstBatch = batchRepository.findByInventoryIdOrderByExpireDateAscIdAsc(inventory.getId()).stream()
                .findFirst()
                .orElse(null);
        if (firstBatch == null) {
            return Math.max(1, quantity == null ? 1 : quantity);
        }
        return convertToMinUnit(firstBatch, quantity, unit);
    }

    private int convertToMinUnit(PharmacyInventoryBatch batch, Integer quantity, String unit) {
        if (quantity == null || quantity <= 0) {
            throw new BusinessException(400, "数量必须大于 0");
        }
        if (isBlank(unit) || unit.trim().equals(batch.getMinUnit())) {
            return quantity;
        }
        if (unit.trim().equals(batch.getPackageUnit())) {
            return quantity * batch.getConversionRate();
        }
        throw new BusinessException(400, "单位不匹配");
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

    private int totalTransactionQuantity(Long prescriptionId, String type) {
        return transactionRepository.findByPrescriptionIdAndTransactionTypeOrderByCreatedAtAsc(prescriptionId, type)
                .stream()
                .mapToInt(tx -> tx.getMinUnitQuantity() == null ? tx.getQuantity() : tx.getMinUnitQuantity())
                .sum();
    }

    private void syncInventoryStock(PharmacyInventory inventory) {
        int total = batchRepository.findByInventoryIdOrderByExpireDateAscIdAsc(inventory.getId()).stream()
                .mapToInt(PharmacyInventoryBatch::getMinUnitQuantity)
                .sum();
        inventory.setStockQuantity(total);
    }

    private boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(keyword);
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private void requirePharmacy(DoctorAccount account) {
        if (!"pharmacy".equals(account.getRoleId())) {
            throw new BusinessException(403, "仅药房管理员可操作药房模块");
        }
    }

    private void requirePharmacyOrOutpatientDoctor(DoctorAccount account) {
        if (!"pharmacy".equals(account.getRoleId()) && !"doctor".equals(account.getRoleId())) {
            throw new BusinessException(403, "仅门诊医生或药房管理员可查询药品库存");
        }
    }

    private void createPatientNotification(Long patientId, String messageType, String title, String content) {
        try {
            notificationInternalClient.create(new NotificationInternalClient.CreateNotificationRequest(
                    "PATIENT",
                    patientId,
                    messageType,
                    title,
                    content
            ));
        } catch (RuntimeException ignored) {
            // Notification delivery is best-effort and must not block pharmacy dispensing.
        }
    }

    private record DispensePlan(PharmacyInventoryBatch batch, int minUnitQuantity) {
    }

    private record ReturnPlan(PharmacyInventoryBatch batch, int minUnitQuantity) {
    }
}
