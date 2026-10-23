package com.cloudbrain.examorder.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.inspection.dto.ClinicalResultAiInterpretationRequest;
import com.cloudbrain.inspection.dto.ClinicalResultAiInterpretationResponse;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.examorder.dto.DoctorExamResultResponse;
import com.cloudbrain.examorder.dto.ExamDoctorOrderDetailResponse;
import com.cloudbrain.examorder.dto.ExamOrderCompleteRequest;
import com.cloudbrain.examorder.dto.ExamOrderCreateRequest;
import com.cloudbrain.examorder.dto.ExamOrderResponse;
import com.cloudbrain.examresult.dto.ExamResultResponse;
import com.cloudbrain.examorder.service.ExamOrderService;
import com.cloudbrain.inspection.stream.SseStreamService;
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
@RequestMapping("/api/exam-order")
public class ExamOrderController {

    private final CurrentDoctorService currentDoctorService;
    private final ExamOrderService examOrderService;
    private final SseStreamService sseStreamService;

    public ExamOrderController(CurrentDoctorService currentDoctorService,
                               ExamOrderService examOrderService,
                               SseStreamService sseStreamService) {
        this.currentDoctorService = currentDoctorService;
        this.examOrderService = examOrderService;
        this.sseStreamService = sseStreamService;
    }

    @PostMapping("/create")
    public Result<List<ExamOrderResponse>> create(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody ExamOrderCreateRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(examOrderService.create(account, request));
    }

    @GetMapping("/doctor/list")
    public Result<List<ExamOrderResponse>> doctorList(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) Long patientId,
            @RequestParam(required = false) Long registrationId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(examOrderService.doctorList(account, patientId, registrationId));
    }

    @GetMapping("/doctor/result-list")
    public Result<List<DoctorExamResultResponse>> doctorResultList(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) Long patientId,
            @RequestParam(required = false) Long registrationId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(examOrderService.doctorResultList(account, patientId, registrationId));
    }

    @GetMapping("/exam-doctor/list")
    public Result<List<ExamOrderResponse>> examDoctorList(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(examOrderService.examDoctorList(account, status, keyword));
    }

    @GetMapping("/exam-doctor/detail/{orderId}")
    public Result<ExamDoctorOrderDetailResponse> examDoctorDetail(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long orderId) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(examOrderService.examDoctorDetail(account, orderId));
    }

    @PostMapping("/exam-doctor/start")
    public Result<ExamOrderResponse> startExam(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody ExamStartRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(examOrderService.startExam(account, request == null ? null : request.orderId(),
                request == null ? null : request.deviceId()));
    }

    public record ExamStartRequest(Long orderId, Long deviceId) {
    }

    @PostMapping("/exam-doctor/complete")
    public Result<ExamResultResponse> completeExam(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody ExamOrderCompleteRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(examOrderService.completeExam(account, request));
    }

    @PostMapping("/exam-doctor/ai-interpret")
    public Result<ClinicalResultAiInterpretationResponse> interpretExam(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody ClinicalResultAiInterpretationRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return Result.success(examOrderService.interpretExamResult(account, request));
    }

    @PostMapping(path = "/exam-doctor/ai-interpret/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public StreamingResponseBody interpretExamStream(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody ClinicalResultAiInterpretationRequest request) {
        DoctorAccount account = currentDoctorService.requireDoctor(authorization);
        return sseStreamService.stream(
                () -> examOrderService.interpretExamResult(account, request),
                ClinicalResultAiInterpretationResponse::aiInterpretation
        );
    }
}

