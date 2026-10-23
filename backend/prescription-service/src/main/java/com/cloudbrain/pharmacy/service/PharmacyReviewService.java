package com.cloudbrain.pharmacy.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.pharmacy.domain.PharmacyInventory;
import com.cloudbrain.pharmacy.domain.PharmacyInventoryBatch;
import com.cloudbrain.pharmacy.dto.PharmacyReviewResponse;
import com.cloudbrain.pharmacy.dto.PharmacyReviewResponse.AllergyRisk;
import com.cloudbrain.pharmacy.dto.PharmacyReviewResponse.Interaction;
import com.cloudbrain.pharmacy.dto.PharmacyReviewResponse.RuleFinding;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryBatchRepository;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryRepository;
import com.cloudbrain.prescription.domain.Prescription;
import com.cloudbrain.prescription.domain.PrescriptionItem;
import com.cloudbrain.prescription.domain.PrescriptionReviewSnapshot;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import com.cloudbrain.prescription.repository.PrescriptionReviewSnapshotRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class PharmacyReviewService {

    public static final String STAGE_PHARMACY = "PHARMACY";
    public static final String STATUS_READY = "READY";
    public static final String STATUS_WARNING = "WARNING";
    public static final String STATUS_BLOCKED = "BLOCKED";

    private static final Pattern LEADING_NUMBER = Pattern.compile("(\\d+)");
    private static final TypeReference<List<Interaction>> INTERACTION_LIST = new TypeReference<>() {};
    private static final TypeReference<List<AllergyRisk>> ALLERGY_LIST = new TypeReference<>() {};
    private static final TypeReference<List<RuleFinding>> FINDING_LIST = new TypeReference<>() {};

    private final PrescriptionRepository prescriptionRepository;
    private final PrescriptionReviewSnapshotRepository snapshotRepository;
    private final PharmacyInventoryRepository inventoryRepository;
    private final PharmacyInventoryBatchRepository batchRepository;
    private final ObjectMapper objectMapper;

    public PharmacyReviewService(PrescriptionRepository prescriptionRepository,
                                 PrescriptionReviewSnapshotRepository snapshotRepository,
                                 PharmacyInventoryRepository inventoryRepository,
                                 PharmacyInventoryBatchRepository batchRepository,
                                 ObjectMapper objectMapper) {
        this.prescriptionRepository = prescriptionRepository;
        this.snapshotRepository = snapshotRepository;
        this.inventoryRepository = inventoryRepository;
        this.batchRepository = batchRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public PharmacyReviewResponse getOrCreateReview(DoctorAccount account, Long prescriptionId) {
        requirePharmacy(account);
        if (prescriptionId == null) {
            throw new BusinessException(400, "处方 ID 不能为空");
        }
        return snapshotRepository.findByPrescriptionIdAndStage(prescriptionId, STAGE_PHARMACY)
                .map(this::toResponse)
                .orElseGet(() -> {
                    Prescription prescription = prescriptionRepository.findWithItemsById(prescriptionId)
                            .orElseThrow(() -> new BusinessException(404, "处方不存在"));
                    if (!"PENDING_DISPENSE".equals(prescription.getStatus())) {
                        throw new BusinessException(400, "仅待发药处方需要药房 AI 复核");
                    }
                    PrescriptionReviewSnapshot saved = snapshotRepository.save(buildSnapshot(prescription));
                    return toResponse(saved);
                });
    }

    @Transactional(readOnly = true)
    public PharmacyReviewResponse previewCurrent(Long prescriptionId) {
        Prescription prescription = prescriptionRepository.findWithItemsById(prescriptionId)
                .orElseThrow(() -> new BusinessException(404, "处方不存在"));
        return toResponse(buildSnapshot(prescription));
    }

    @Transactional
    public PrescriptionReviewSnapshot acknowledgeForDispense(DoctorAccount account,
                                                             Long snapshotId,
                                                             Long prescriptionId,
                                                             Boolean acknowledged,
                                                             String note) {
        requirePharmacy(account);
        PrescriptionReviewSnapshot snapshot = snapshotId == null
                ? getOrCreateSnapshot(prescriptionId)
                : snapshotRepository.findWithPrescriptionById(snapshotId)
                .orElseThrow(() -> new BusinessException(404, "药房复核快照不存在"));
        if (!snapshot.getPrescription().getId().equals(prescriptionId)) {
            throw new BusinessException(400, "复核快照与处方不匹配");
        }

        PharmacyReviewResponse current = previewCurrent(prescriptionId);
        snapshot.updateEvaluation(current.status(), Boolean.TRUE.equals(current.hardBlocked()),
                toJson(current.ruleFindings()), snapshot.getInputSnapshotJson());
        if (Boolean.TRUE.equals(current.hardBlocked())) {
            throw new BusinessException(400, firstBlockedMessage(current.ruleFindings()));
        }
        if (Boolean.TRUE.equals(current.requiresAcknowledgement())) {
            if (!Boolean.TRUE.equals(acknowledged)) {
                throw new BusinessException(400, "请先确认已阅读 AI 复核提示");
            }
            if (note == null || note.isBlank()) {
                throw new BusinessException(400, "请填写药师处理说明");
            }
            snapshot.acknowledge(account.getId(), note);
        }
        return snapshotRepository.save(snapshot);
    }

    private PrescriptionReviewSnapshot getOrCreateSnapshot(Long prescriptionId) {
        return snapshotRepository.findByPrescriptionIdAndStage(prescriptionId, STAGE_PHARMACY)
                .orElseGet(() -> {
                    Prescription prescription = prescriptionRepository.findWithItemsById(prescriptionId)
                            .orElseThrow(() -> new BusinessException(404, "处方不存在"));
                    return snapshotRepository.save(buildSnapshot(prescription));
                });
    }

    private PrescriptionReviewSnapshot buildSnapshot(Prescription prescription) {
        List<RuleFinding> findings = evaluateRules(prescription);
        boolean hardBlocked = findings.stream().anyMatch(finding -> Boolean.TRUE.equals(finding.hardBlocked()));
        boolean warning = !findings.isEmpty() || hasRiskSummary(prescription);
        String status = hardBlocked ? STATUS_BLOCKED : warning ? STATUS_WARNING : STATUS_READY;
        boolean structured = hasStructuredDetails(prescription);
        return new PrescriptionReviewSnapshot(
                prescription,
                STAGE_PHARMACY,
                structured ? "STRUCTURED_OUTPATIENT_REVIEW" : "LEGACY_SUMMARY",
                prescription.getReviewRiskLevel(),
                prescription.getReviewResult(),
                prescription.getReviewSuggestion(),
                prescription.getReviewInteractionsJson(),
                prescription.getReviewAllergyRisksJson(),
                toJson(findings),
                toJson(inputSnapshot(prescription)),
                status,
                hardBlocked
        );
    }

    private List<RuleFinding> evaluateRules(Prescription prescription) {
        List<RuleFinding> findings = new ArrayList<>();
        for (PrescriptionItem item : prescription.getItems()) {
            PharmacyInventory inventory = inventoryRepository
                    .findByDrugNameAndSpecification(item.getDrugName(), item.getSpecification())
                    .orElse(null);
            int need = parseQuantity(item.getQuantity());
            if (inventory == null) {
                findings.add(new RuleFinding("high", "NO_INVENTORY",
                        item.getDrugName() + " " + safe(item.getSpecification()) + " 未配置库存，不能发药", true));
                continue;
            }
            if (!Boolean.TRUE.equals(inventory.getEnabled())) {
                findings.add(new RuleFinding("high", "INVENTORY_DISABLED",
                        item.getDrugName() + " 库存已停用，不能发药", true));
            }
            if (inventory.getStockQuantity() == null || inventory.getStockQuantity() < need) {
                findings.add(new RuleFinding("high", "LOW_STOCK",
                        item.getDrugName() + " 库存不足，需要 " + need + "，当前 " + (inventory.getStockQuantity() == null ? 0 : inventory.getStockQuantity()), true));
            }
            List<PharmacyInventoryBatch> batches = batchRepository.findByInventoryIdOrderByExpireDateAscIdAsc(inventory.getId());
            int available = 0;
            boolean hasExpired = false;
            boolean hasDisabled = false;
            for (PharmacyInventoryBatch batch : batches) {
                boolean expired = "EXPIRED".equals(batch.expireStatus(LocalDate.now()));
                hasExpired = hasExpired || expired;
                hasDisabled = hasDisabled || !Boolean.TRUE.equals(batch.getEnabled());
                if (Boolean.TRUE.equals(batch.getEnabled()) && !expired) {
                    available += batch.availableMinUnitQuantity();
                }
            }
            if (batches.isEmpty()) {
                findings.add(new RuleFinding("high", "NO_BATCH",
                        item.getDrugName() + " 未配置可追溯批次，不能发药", true));
            } else if (available < need) {
                findings.add(new RuleFinding("high", "LOW_BATCH_STOCK",
                        item.getDrugName() + " 可用批次库存不足，需要 " + need + "，当前可用 " + available, true));
            }
            if (hasExpired) {
                findings.add(new RuleFinding("high", "EXPIRED_BATCH",
                        item.getDrugName() + " 存在过期批次，请核对批次后发药", true));
            }
            if (hasDisabled && available < need) {
                findings.add(new RuleFinding("high", "DISABLED_BATCH",
                        item.getDrugName() + " 可用批次不足且存在停用批次，请处理库存后发药", true));
            }
        }
        if (!hasStructuredDetails(prescription)) {
            findings.add(new RuleFinding("mid", "LEGACY_REVIEW_SUMMARY",
                    "该处方仅有历史审核摘要，未保存结构化相互作用或过敏命中明细", false));
        }
        return findings;
    }

    private Map<String, Object> inputSnapshot(Prescription prescription) {
        List<Map<String, Object>> items = prescription.getItems().stream()
                .map(item -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("itemId", item.getId());
                    row.put("drugName", safe(item.getDrugName()));
                    row.put("specification", safe(item.getSpecification()));
                    row.put("quantity", safe(item.getQuantity()));
                    row.put("dosage", safe(item.getDosage()));
                    row.put("frequency", safe(item.getFrequency()));
                    row.put("usageMethod", safe(item.getUsageMethod()));
                    return row;
                })
                .toList();
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("prescriptionId", prescription.getId());
        snapshot.put("prescriptionNo", prescription.getPrescriptionNo());
        snapshot.put("patientId", prescription.getPatient().getId());
        snapshot.put("patientName", prescription.getPatient().getName());
        snapshot.put("diagnosis", safe(prescription.getDiagnosis()));
        snapshot.put("items", items);
        return snapshot;
    }

    public PharmacyReviewResponse toResponse(PrescriptionReviewSnapshot snapshot) {
        List<Interaction> interactions = readList(snapshot.getInteractionsJson(), INTERACTION_LIST);
        List<AllergyRisk> allergyRisks = readList(snapshot.getAllergyRisksJson(), ALLERGY_LIST);
        List<RuleFinding> findings = readList(snapshot.getRuleFindingsJson(), FINDING_LIST);
        boolean structured = "STRUCTURED_OUTPATIENT_REVIEW".equals(snapshot.getSourceType());
        boolean requiresAck = STATUS_WARNING.equals(snapshot.getStatus()) || STATUS_BLOCKED.equals(snapshot.getStatus());
        List<String> labels = new ArrayList<>();
        labels.add(structured ? "门诊结构化审核" : "历史摘要，资料不完整");
        labels.add("药房库存实时校验");
        return new PharmacyReviewResponse(
                snapshot.getId(),
                snapshot.getPrescription().getId(),
                snapshot.getStage(),
                snapshot.getSourceType(),
                structured ? "门诊结构化审核" : "历史摘要，资料不完整",
                snapshot.getRiskLevel(),
                snapshot.getReviewResult(),
                snapshot.getReviewSuggestion(),
                interactions,
                allergyRisks,
                findings,
                snapshot.getStatus(),
                snapshot.getHardBlocked(),
                requiresAck && !Boolean.TRUE.equals(snapshot.getHardBlocked()),
                snapshot.getAcknowledged(),
                snapshot.getReviewNote(),
                structured,
                labels,
                snapshot.getCreatedAt(),
                snapshot.getUpdatedAt()
        );
    }

    private boolean hasRiskSummary(Prescription prescription) {
        String risk = prescription.getReviewRiskLevel();
        return risk != null && !risk.isBlank() && !risk.contains("低");
    }

    private boolean hasStructuredDetails(Prescription prescription) {
        return prescription.getReviewModelUsed() != null
                || prescription.getReviewMockUsed() != null
                || notBlank(prescription.getReviewInteractionsJson())
                || notBlank(prescription.getReviewAllergyRisksJson());
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank() && !"[]".equals(value.trim());
    }

    private int parseQuantity(String quantity) {
        if (quantity == null || quantity.isBlank()) {
            return 1;
        }
        Matcher matcher = LEADING_NUMBER.matcher(quantity);
        return matcher.find() ? Math.max(1, Integer.parseInt(matcher.group(1))) : 1;
    }

    private String firstBlockedMessage(List<RuleFinding> findings) {
        return findings.stream()
                .filter(finding -> Boolean.TRUE.equals(finding.hardBlocked()))
                .map(RuleFinding::message)
                .findFirst()
                .orElse("药房复核存在硬拦截，不能发药");
    }

    private <T> List<T> readList(String json, TypeReference<List<T>> type) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value == null ? List.of() : value);
        } catch (Exception exception) {
            throw new BusinessException(500, "药房复核快照序列化失败");
        }
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private void requirePharmacy(DoctorAccount account) {
        if (account == null || !"pharmacy".equals(account.getRoleId())) {
            throw new BusinessException(403, "仅药房管理员可操作药房模块");
        }
    }
}
