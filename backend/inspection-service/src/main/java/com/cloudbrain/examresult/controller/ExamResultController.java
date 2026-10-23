package com.cloudbrain.examresult.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.examresult.dto.ExamLesionViewResponse;
import com.cloudbrain.examresult.dto.ExamResultResponse;
import com.cloudbrain.examresult.dto.ExamLesionViewResponse;
import com.cloudbrain.examresult.service.ExamResultService;
import com.cloudbrain.attachment.dto.AttachmentResponse;
import com.cloudbrain.attachment.service.ExamAttachmentService;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.beans.factory.annotation.Value;

import java.util.List;

@RestController
@RequestMapping("/api/exam-result")
public class ExamResultController {

    private final CurrentPatientService currentPatientService;
    private final ExamResultService examResultService;
    private final ExamAttachmentService examAttachmentService;
    private final boolean demoMockSyncEnabled;

    public ExamResultController(CurrentPatientService currentPatientService,
                                ExamResultService examResultService,
                                ExamAttachmentService examAttachmentService,
                                @Value("${cloudbrain.demo.mock-sync-enabled:false}") boolean demoMockSyncEnabled) {
        this.currentPatientService = currentPatientService;
        this.examResultService = examResultService;
        this.examAttachmentService = examAttachmentService;
        this.demoMockSyncEnabled = demoMockSyncEnabled;
    }

    @GetMapping("/list")
    public Result<List<ExamResultResponse>> list(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(examResultService.list(patient));
    }

    @GetMapping("/detail/{examId}")
    public Result<ExamResultResponse> detail(@RequestHeader(value = "Authorization", required = false) String authorization,
                                             @PathVariable Long examId) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(examResultService.detail(patient, examId));
    }

    @GetMapping("/detail/{examId}/lesion-view")
    public Result<ExamLesionViewResponse> lesionView(@RequestHeader(value = "Authorization", required = false) String authorization,
                                                     @PathVariable Long examId) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(examResultService.lesionView(patient, examId));
    }

    /** 患者只读附件列表：服务层只返回 READY 且 patient_id 匹配的对象，并生成短时下载地址。 */
    @GetMapping("/attachments")
    public Result<List<AttachmentResponse>> attachments(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(examAttachmentService.listByPatient(patient.getId()));
    }

    @PostMapping("/mock-sync")
    public Result<ExamResultResponse> mockSync(@RequestHeader(value = "Authorization", required = false) String authorization) {
        if (!demoMockSyncEnabled) {
            throw new com.cloudbrain.common.BusinessException(404, "该演示接口未启用");
        }
        Patient patient = currentPatientService.requirePatient(authorization);
        return Result.success(examResultService.mockSync(patient));
    }
}
