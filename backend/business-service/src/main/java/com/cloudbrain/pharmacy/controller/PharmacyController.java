package com.cloudbrain.pharmacy.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.pharmacy.dto.PharmacyConfirmRequest;
import com.cloudbrain.pharmacy.dto.PharmacyInventoryResponse;
import com.cloudbrain.pharmacy.dto.PharmacyInventoryUpdateRequest;
import com.cloudbrain.pharmacy.dto.PharmacyPrescriptionResponse;
import com.cloudbrain.pharmacy.dto.PharmacyTransactionResponse;
import com.cloudbrain.pharmacy.service.PharmacyService;
import org.springframework.web.bind.annotation.GetMapping;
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

    public PharmacyController(CurrentDoctorService currentDoctorService,
                              PharmacyService pharmacyService) {
        this.currentDoctorService = currentDoctorService;
        this.pharmacyService = pharmacyService;
    }

    @GetMapping("/dispense/list")
    public Result<List<PharmacyPrescriptionResponse>> dispenseList(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String keyword) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.dispenseList(account, keyword));
    }

    @PostMapping("/dispense/confirm")
    public Result<PharmacyPrescriptionResponse> confirmDispense(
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
    public Result<PharmacyPrescriptionResponse> confirmReturn(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody PharmacyConfirmRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(pharmacyService.confirmReturn(account, request));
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
