package com.cloudbrain.pharmacy.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.pharmacy.dto.PharmacyBatchDispenseResponse;
import com.cloudbrain.pharmacy.dto.PharmacyBatchReturnResponse;
import com.cloudbrain.pharmacy.dto.PharmacyConfirmRequest;
import com.cloudbrain.pharmacy.dto.PharmacyPrescriptionResponse;
import com.cloudbrain.pharmacy.service.PharmacyService;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/internal/admin/pharmacy")
public class InternalAdminPharmacyController {
    private final PharmacyService pharmacyService;
    private final AuthInternalClient authInternalClient;

    public InternalAdminPharmacyController(PharmacyService pharmacyService, AuthInternalClient authInternalClient) {
        this.pharmacyService = pharmacyService;
        this.authInternalClient = authInternalClient;
    }

    @PostMapping("/dispense/{prescriptionId}/confirm")
    public Result<PharmacyBatchDispenseResponse> confirmDispense(@PathVariable Long prescriptionId,
                                                                  @RequestBody PharmacyConfirmRequest request) {
        PharmacyConfirmRequest effective = withPrescriptionId(prescriptionId, request);
        return Result.success(pharmacyService.confirmDispense(pharmacyOperator(), effective));
    }

    @PostMapping("/return/{prescriptionId}/confirm")
    public Result<PharmacyBatchReturnResponse> confirmReturn(@PathVariable Long prescriptionId,
                                                             @RequestBody PharmacyConfirmRequest request) {
        PharmacyConfirmRequest effective = withPrescriptionId(prescriptionId, request);
        return Result.success(pharmacyService.confirmReturn(pharmacyOperator(), effective));
    }

    @GetMapping("/dispense")
    public Result<List<PharmacyPrescriptionResponse>> dispense(@RequestParam(required = false) String keyword) {
        return Result.success(pharmacyService.dispenseList(pharmacyOperator(), keyword));
    }

    @GetMapping("/inventory/batches")
    public Result<com.cloudbrain.pharmacy.dto.PharmacyBatchListResponse> inventoryBatches(
            @RequestParam(required = false) String keyword, @RequestParam(required = false) Long drugId,
            @RequestParam(required = false) String expireStatus, @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false, defaultValue = "1") Integer page,
            @RequestParam(required = false, defaultValue = "50") Integer pageSize) {
        return Result.success(pharmacyService.inventoryBatches(pharmacyOperator(), keyword, drugId, expireStatus,
                enabled, page, pageSize));
    }

    @GetMapping("/inventory/list")
    public Result<List<com.cloudbrain.pharmacy.dto.PharmacyInventoryResponse>> inventoryList() {
        return Result.success(pharmacyService.inventoryList(pharmacyOperator()));
    }

    @GetMapping("/transactions")
    public Result<List<com.cloudbrain.pharmacy.dto.PharmacyTransactionResponse>> transactions(
            @RequestParam(required = false) String type) {
        return Result.success(pharmacyService.transactionList(pharmacyOperator(), type));
    }

    @GetMapping("/return")
    public Result<List<com.cloudbrain.pharmacy.dto.PharmacyPrescriptionResponse>> returns(
            @RequestParam(required = false) String keyword) {
        return Result.success(pharmacyService.returnList(pharmacyOperator(), keyword));
    }

    @PostMapping("/inventory/batch/save")
    public Result<com.cloudbrain.pharmacy.dto.PharmacyBatchResponse> saveBatch(
            @RequestBody com.cloudbrain.pharmacy.dto.PharmacyBatchSaveRequest request) {
        return Result.success(pharmacyService.saveBatch(pharmacyOperator(), request));
    }

    @PostMapping("/inventory/batch/status")
    public Result<com.cloudbrain.pharmacy.dto.PharmacyBatchStatusResponse> batchStatus(
            @RequestBody com.cloudbrain.pharmacy.dto.PharmacyBatchStatusRequest request) {
        return Result.success(pharmacyService.updateBatchStatus(pharmacyOperator(), request));
    }

    @PostMapping("/inventory/batch/adjust")
    public Result<com.cloudbrain.pharmacy.dto.PharmacyBatchAdjustResponse> adjustBatch(
            @RequestBody com.cloudbrain.pharmacy.dto.PharmacyBatchAdjustRequest request) {
        return Result.success(pharmacyService.adjustBatch(pharmacyOperator(), request));
    }

    @PostMapping("/inventory/update")
    public Result<com.cloudbrain.pharmacy.dto.PharmacyInventoryResponse> updateInventory(
            @RequestBody com.cloudbrain.pharmacy.dto.PharmacyInventoryUpdateRequest request) {
        return Result.success(pharmacyService.updateInventory(pharmacyOperator(), request));
    }

    private DoctorAccount pharmacyOperator() {
        return authInternalClient.adminDoctorAccounts().stream()
                .filter(item -> Boolean.TRUE.equals(item.enabled()) && "pharmacy".equals(item.roleId()))
                .findFirst()
                .map(item -> DoctorAccount.currentContext(item.doctorAccountId(), item.username(), item.name(),
                        item.roleId(), item.roleName(), item.departmentName(), item.title(), item.linkedDoctorId(), item.enabled()))
                .orElseThrow(() -> new BusinessException(503, "未配置可用的药房操作账号"));
    }

    private PharmacyConfirmRequest withPrescriptionId(Long prescriptionId, PharmacyConfirmRequest request) {
        if (request == null) {
            return new PharmacyConfirmRequest(prescriptionId, null, null, null, null, null, null, null, null);
        }
        return new PharmacyConfirmRequest(prescriptionId, request.reason(), request.allocationMode(), request.items(),
                request.remark(), request.returnMode(), request.reviewSnapshotId(),
                request.reviewAcknowledged(), request.reviewNote());
    }
}
