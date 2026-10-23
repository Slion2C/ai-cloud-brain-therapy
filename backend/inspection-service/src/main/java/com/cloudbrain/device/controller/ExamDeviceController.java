package com.cloudbrain.device.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.device.service.ExamDeviceUsageService;
import com.cloudbrain.device.service.MedicalDeviceManagementService;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/exam-order/exam-doctor/devices")
public class ExamDeviceController {
    private final CurrentDoctorService currentDoctor;
    private final ExamDeviceUsageService usage;

    public ExamDeviceController(CurrentDoctorService currentDoctor, ExamDeviceUsageService usage) {
        this.currentDoctor = currentDoctor;
        this.usage = usage;
    }

    @GetMapping
    public Result<List<ExamDeviceUsageService.DeviceOption>> available(
            @RequestHeader("Authorization") String token,
            @RequestParam(required = false) Long orderId) {
        return Result.success(usage.available(currentDoctor.requireDoctor(token), orderId));
    }

    @GetMapping("/availability")
    public Result<ExamDeviceUsageService.DeviceAvailability> availability(
            @RequestHeader("Authorization") String token,
            @RequestParam Long orderId) {
        return Result.success(usage.availability(currentDoctor.requireDoctor(token), orderId));
    }

    @GetMapping("/usage/{orderId}")
    public Result<MedicalDeviceManagementService.UsageRecordResponse> record(
            @RequestHeader("Authorization") String token, @PathVariable Long orderId) {
        return Result.success(usage.usage(currentDoctor.requireDoctor(token), orderId));
    }

    @PostMapping("/bind")
    public Result<Void> bind(@RequestHeader("Authorization") String token, @RequestBody BindRequest request) {
        usage.bindProcessing(currentDoctor.requireDoctor(token), request.orderId(), request.deviceId());
        return Result.success(null);
    }

    public record BindRequest(Long orderId, Long deviceId) {
    }
}
