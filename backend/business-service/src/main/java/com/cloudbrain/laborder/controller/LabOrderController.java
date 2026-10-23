package com.cloudbrain.laborder.controller;

import com.cloudbrain.ai.stream.SseStreamService;
import com.cloudbrain.common.Result;
import com.cloudbrain.clinicalai.dto.ClinicalResultAiInterpretationRequest;
import com.cloudbrain.clinicalai.dto.ClinicalResultAiInterpretationResponse;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.laborder.dto.DoctorLabResultResponse;
import com.cloudbrain.laborder.dto.LabDoctorOrderDetailResponse;
import com.cloudbrain.laborder.dto.LabOrderCompleteRequest;
import com.cloudbrain.laborder.dto.LabOrderCreateRequest;
import com.cloudbrain.laborder.dto.LabOrderResponse;
import com.cloudbrain.laborder.service.LabOrderService;
import com.cloudbrain.laborder.service.LabDeviceService;
import com.cloudbrain.labresult.dto.LabResultResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.util.List;

@RestController
@RequestMapping("/api/lab-order")
public class LabOrderController {

    private final CurrentDoctorService currentDoctorService;
    private final LabOrderService labOrderService;
    private final SseStreamService sseStreamService;
    private final LabDeviceService labDeviceService;

    public LabOrderController(CurrentDoctorService currentDoctorService,
                              LabOrderService labOrderService,
                              SseStreamService sseStreamService,
                              LabDeviceService labDeviceService) {
        this.currentDoctorService = currentDoctorService;
        this.labOrderService = labOrderService;
        this.sseStreamService = sseStreamService;
        this.labDeviceService = labDeviceService;
    }

    @PostMapping("/create")
    public Result<List<LabOrderResponse>> create(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody LabOrderCreateRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(labOrderService.create(account, request));
    }

    @GetMapping("/doctor/list")
    public Result<List<LabOrderResponse>> doctorList(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) Long patientId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(labOrderService.doctorList(account, patientId));
    }

    @GetMapping("/doctor/result-list")
    public Result<List<DoctorLabResultResponse>> doctorResultList(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) Long patientId,
            @RequestParam(required = false) Long registrationId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(labOrderService.doctorResultList(account, patientId, registrationId));
    }

    @GetMapping("/lab-doctor/list")
    public Result<List<LabDoctorOrderDetailResponse>> labDoctorList(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(labOrderService.labDoctorList(account, status, keyword));
    }

    @GetMapping("/lab-doctor/detail/{orderId}")
    public Result<LabDoctorOrderDetailResponse> labDoctorDetail(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long orderId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(labOrderService.labDoctorDetail(account, orderId));
    }

    @PostMapping("/lab-doctor/start")
    public Result<LabDoctorOrderDetailResponse> startLab(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody LabOrderCompleteRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(labOrderService.startLab(account, request.orderId(), request.deviceId()));
    }

    @GetMapping("/lab-doctor/orders/{orderId}/device-availability")
    public Result<LabDeviceService.Availability> deviceAvailability(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long orderId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(labDeviceService.availability(account, orderId));
    }

    @PostMapping("/lab-doctor/complete")
    public Result<LabResultResponse> completeLab(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody LabOrderCompleteRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(labOrderService.completeLab(account, request));
    }

    @PostMapping("/lab-doctor/ai-interpret")
    public Result<ClinicalResultAiInterpretationResponse> interpretLab(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody ClinicalResultAiInterpretationRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(labOrderService.interpretLabResult(account, request));
    }

    @PostMapping(path = "/lab-doctor/ai-interpret/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public StreamingResponseBody interpretLabStream(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody ClinicalResultAiInterpretationRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return sseStreamService.stream(
                () -> labOrderService.interpretLabResult(account, request),
                ClinicalResultAiInterpretationResponse::aiInterpretation
        );
    }
}

