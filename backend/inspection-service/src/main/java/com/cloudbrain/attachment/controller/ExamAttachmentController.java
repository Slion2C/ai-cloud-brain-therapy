package com.cloudbrain.attachment.controller;

import com.cloudbrain.attachment.dto.AttachmentConfirmRequest;
import com.cloudbrain.attachment.dto.AttachmentPresignRequest;
import com.cloudbrain.attachment.dto.AttachmentPresignResponse;
import com.cloudbrain.attachment.dto.AttachmentResponse;
import com.cloudbrain.attachment.service.ExamAttachmentService;
import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import org.springframework.web.bind.annotation.DeleteMapping;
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
@RequestMapping("/api/exam-order/attachments")
public class ExamAttachmentController {

    private final CurrentDoctorService currentDoctorService;
    private final ExamAttachmentService attachmentService;

    public ExamAttachmentController(CurrentDoctorService currentDoctorService,
                                    ExamAttachmentService attachmentService) {
        this.currentDoctorService = currentDoctorService;
        this.attachmentService = attachmentService;
    }

    @PostMapping("/presign")
    public Result<AttachmentPresignResponse> presign(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody AttachmentPresignRequest request) {
        DoctorAccount doctor = currentDoctorService.requireDoctor(authorization);
        return Result.success(attachmentService.presignUpload(doctor, request));
    }

    @PostMapping("/confirm")
    public Result<AttachmentResponse> confirm(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody AttachmentConfirmRequest request) {
        DoctorAccount doctor = currentDoctorService.requireDoctor(authorization);
        return Result.success(attachmentService.confirmUpload(doctor, request));
    }

    @GetMapping("/list")
    public Result<List<AttachmentResponse>> list(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) Long patientId) {
        DoctorAccount doctor = currentDoctorService.requireDoctor(authorization);
        if (orderId != null) {
            return Result.success(attachmentService.listByOrder(doctor, orderId));
        }
        if (patientId != null) {
            return Result.success(attachmentService.listByPatient(doctor, patientId));
        }
        return Result.success(List.of());
    }

    @DeleteMapping("/{attachmentId}")
    public Result<Void> delete(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @PathVariable Long attachmentId) {
        DoctorAccount doctor = currentDoctorService.requireDoctor(authorization);
        attachmentService.delete(doctor, attachmentId);
        return Result.success(null);
    }
}
