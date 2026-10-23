package com.cloudbrain.pharmacy.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.pharmacy.dto.PharmacyBatchAdjustRequest;
import com.cloudbrain.pharmacy.dto.PharmacyBatchAdjustResponse;
import com.cloudbrain.pharmacy.dto.PharmacyBatchDispenseResponse;
import com.cloudbrain.pharmacy.dto.PharmacyBatchListResponse;
import com.cloudbrain.pharmacy.dto.PharmacyBatchReturnResponse;
import com.cloudbrain.pharmacy.dto.PharmacyBatchSaveRequest;
import com.cloudbrain.pharmacy.dto.PharmacyBatchStatusRequest;
import com.cloudbrain.pharmacy.dto.PharmacyBatchStatusResponse;
import com.cloudbrain.pharmacy.dto.PharmacyBatchResponse;
import com.cloudbrain.pharmacy.dto.PharmacyConfirmRequest;
import com.cloudbrain.pharmacy.dto.PharmacyInventoryResponse;
import com.cloudbrain.pharmacy.dto.PharmacyInventoryUpdateRequest;
import com.cloudbrain.pharmacy.dto.PharmacyPrescriptionResponse;
import com.cloudbrain.pharmacy.dto.PharmacyReviewResponse;
import com.cloudbrain.pharmacy.dto.PharmacyTransactionResponse;
import com.cloudbrain.pharmacy.service.PharmacyService;
import com.cloudbrain.pharmacy.service.PharmacyReviewService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/pharmacy")
public class PharmacyController {

    private final CurrentDoctorService currentDoctorService;
    private final PharmacyService pharmacyService;
    private final PharmacyReviewService pharmacyReviewService;

    public PharmacyController(CurrentDoctorService currentDoctorService,
                              PharmacyService pharmacyService,
                              PharmacyReviewService pharmacyReviewService) {
        this.currentDoctorService = currentDoctorService;
        this.pharmacyService = pharmacyService;
        this.pharmacyReviewService = pharmacyReviewService;
    }

    @GetMapping("/review/{prescriptionId}")
    public Result<PharmacyReviewResponse> review(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long prescriptionId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyReviewService.getOrCreateReview(account, prescriptionId));
    }

    @GetMapping("/dispense/list")
    public Result<List<PharmacyPrescriptionResponse>> dispenseList(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String keyword) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.dispenseList(account, keyword));
    }

    @PostMapping("/dispense/confirm")
    public Result<PharmacyBatchDispenseResponse> confirmDispense(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody PharmacyConfirmRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.confirmDispense(account, request));
    }

    @GetMapping("/return/list")
    public Result<List<PharmacyPrescriptionResponse>> returnList(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String keyword) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.returnList(account, keyword));
    }

    @PostMapping("/return/confirm")
    public Result<PharmacyBatchReturnResponse> confirmReturn(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody PharmacyConfirmRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.confirmReturn(account, request));
    }

    @GetMapping("/inventory/batches")
    public Result<PharmacyBatchListResponse> inventoryBatches(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long drugId,
            @RequestParam(required = false) String expireStatus,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false, defaultValue = "1") Integer page,
            @RequestParam(required = false, defaultValue = "20") Integer pageSize) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.inventoryBatches(account, keyword, drugId, expireStatus, enabled, page, pageSize));
    }

    @PostMapping("/inventory/batch/save")
    public Result<PharmacyBatchResponse> saveBatch(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody PharmacyBatchSaveRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.saveBatch(account, request));
    }

    @PostMapping("/inventory/batch/status")
    public Result<PharmacyBatchStatusResponse> updateBatchStatus(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody PharmacyBatchStatusRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.updateBatchStatus(account, request));
    }

    @PostMapping("/inventory/batch/adjust")
    public Result<PharmacyBatchAdjustResponse> adjustBatch(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody PharmacyBatchAdjustRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.adjustBatch(account, request));
    }

    @GetMapping("/inventory/list")
    public Result<List<PharmacyInventoryResponse>> inventoryList(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.inventoryList(account));
    }

    @PutMapping("/inventory/update")
    public Result<PharmacyInventoryResponse> updateInventory(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody PharmacyInventoryUpdateRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.updateInventory(account, request));
    }

    @GetMapping("/transaction/list")
    public Result<List<PharmacyTransactionResponse>> transactionList(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String type) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.transactionList(account, type));
    }
}
