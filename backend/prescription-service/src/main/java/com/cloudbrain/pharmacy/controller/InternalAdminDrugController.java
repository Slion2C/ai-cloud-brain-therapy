package com.cloudbrain.pharmacy.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient.DrugSaveRequest;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient.DrugStatusRequest;
import com.cloudbrain.pharmacy.domain.PharmacyInventory;
import com.cloudbrain.pharmacy.repository.PharmacyInventoryRepository;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/internal/admin/drugs")
public class InternalAdminDrugController {

    private final PharmacyInventoryRepository pharmacyInventoryRepository;

    public InternalAdminDrugController(PharmacyInventoryRepository pharmacyInventoryRepository) {
        this.pharmacyInventoryRepository = pharmacyInventoryRepository;
    }

    @GetMapping
    public Result<List<DrugSummaryResponse>> drugs() {
        return Result.success(pharmacyInventoryRepository.findAll(
                        Sort.by(Sort.Direction.ASC, "drugName", "specification")).stream()
                .map(DrugSummaryResponse::from)
                .toList());
    }

    @PostMapping("/save")
    public Result<DrugSummaryResponse> saveDrug(@RequestBody DrugSaveRequest request) {
        String drugName = normalizeRequired(request.drugName(), "药品名称不能为空");
        String specification = normalizeRequired(request.specification(), "药品规格不能为空");
        int stockQuantity = nonNegative(request.stockQuantity(), "库存数量不能小于 0");
        int warningThreshold = nonNegative(request.warningThreshold(), "预警阈值不能小于 0");

        PharmacyInventory inventory;
        if (request.drugId() == null) {
            if (pharmacyInventoryRepository.existsByDrugNameAndSpecification(drugName, specification)) {
                throw new BusinessException(400, "药品名称和规格已存在");
            }
            inventory = new PharmacyInventory(drugName, specification, stockQuantity, warningThreshold);
        } else {
            inventory = pharmacyInventoryRepository.findById(request.drugId())
                    .orElseThrow(() -> new BusinessException(404, "药品不存在"));
            pharmacyInventoryRepository.findByDrugNameAndSpecification(drugName, specification)
                    .filter(existing -> !existing.getId().equals(request.drugId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "药品名称和规格已存在");
                    });
            inventory.updateBasicInfo(drugName, specification, stockQuantity, warningThreshold);
        }
        return Result.success(DrugSummaryResponse.from(pharmacyInventoryRepository.save(inventory)));
    }

    @PostMapping("/status")
    public Result<DrugSummaryResponse> updateDrugStatus(@RequestBody DrugStatusRequest request) {
        if (request.drugId() == null) {
            throw new BusinessException(400, "药品 ID 不能为空");
        }
        if (request.enabled() == null) {
            throw new BusinessException(400, "启用状态不能为空");
        }
        PharmacyInventory inventory = pharmacyInventoryRepository.findById(request.drugId())
                .orElseThrow(() -> new BusinessException(404, "药品不存在"));
        inventory.setEnabled(request.enabled());
        return Result.success(DrugSummaryResponse.from(pharmacyInventoryRepository.save(inventory)));
    }

    public record DrugSummaryResponse(Long drugId, String drugName, String specification, Integer stockQuantity,
                                      Integer warningThreshold, Boolean enabled) {
        static DrugSummaryResponse from(PharmacyInventory inventory) {
            return new DrugSummaryResponse(
                    inventory.getId(),
                    inventory.getDrugName(),
                    inventory.getSpecification(),
                    inventory.getStockQuantity(),
                    inventory.getWarningThreshold(),
                    inventory.getEnabled()
            );
        }
    }

    private static String normalizeRequired(String value, String message) {
        String normalized = value == null ? null : value.trim();
        if (normalized == null || normalized.isBlank()) {
            throw new BusinessException(400, message);
        }
        return normalized;
    }

    private static int nonNegative(Integer value, String message) {
        int normalized = value == null ? 0 : value;
        if (normalized < 0) {
            throw new BusinessException(400, message);
        }
        return normalized;
    }
}
