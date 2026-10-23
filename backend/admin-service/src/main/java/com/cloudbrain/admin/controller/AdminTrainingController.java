package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.service.AdminOperationAuditStore;
import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.common.internal.client.InspectionInternalClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 实训教学监督：总览、案例下线、场次邀请码和学生账号。出题与答案编辑仍在医生工作站，这里不返回题目内容和答案键。
 */
@RestController
@RequestMapping("/api/admin/training")
public class AdminTrainingController {

    private static final String MODULE = "training";

    private final CurrentAdminService currentAdminService;
    private final InspectionInternalClient inspectionInternalClient;
    private final AuthInternalClient authInternalClient;
    private final AdminOperationAuditStore auditStore;

    public AdminTrainingController(CurrentAdminService currentAdminService,
                                   InspectionInternalClient inspectionInternalClient,
                                   AuthInternalClient authInternalClient,
                                   AdminOperationAuditStore auditStore) {
        this.currentAdminService = currentAdminService;
        this.inspectionInternalClient = inspectionInternalClient;
        this.authInternalClient = authInternalClient;
        this.auditStore = auditStore;
    }

    @GetMapping("/overview")
    public Result<InspectionInternalClient.TrainingOverview> overview(@RequestHeader("Authorization") String authorization) {
        currentAdminService.requireAdmin(authorization);
        return Result.success(inspectionInternalClient.adminTrainingOverview());
    }

    @GetMapping("/cases")
    public Result<List<InspectionInternalClient.TrainingCaseSummary>> cases(@RequestHeader("Authorization") String authorization) {
        currentAdminService.requireAdmin(authorization);
        return Result.success(inspectionInternalClient.adminTrainingCases());
    }

    @PostMapping("/cases/{caseId}/retire")
    public Result<InspectionInternalClient.TrainingCaseSummary> retire(@RequestHeader("Authorization") String authorization,
                                                                      @PathVariable Long caseId,
                                                                      @RequestBody(required = false) ReasonRequest request) {
        AuthInternalClient.AdminAccountSummary admin = currentAdminService.requireAdmin(authorization);
        String reason = request == null || request.reason() == null ? "" : request.reason().trim();
        if (reason.isEmpty() || reason.length() > 500) {
            throw new BusinessException(400, "请填写下线原因（最多 500 字）");
        }
        InspectionInternalClient.TrainingCaseSummary after = inspectionInternalClient.adminRetireTrainingCase(caseId);
        auditStore.record(admin.adminAccountId(), MODULE, "case:" + caseId, "RETIRE", "PUBLISHED", after.status(), reason);
        return Result.success(after);
    }

    @GetMapping("/invites")
    public Result<List<InspectionInternalClient.TrainingInviteSummary>> invites(@RequestHeader("Authorization") String authorization) {
        currentAdminService.requireAdmin(authorization);
        return Result.success(inspectionInternalClient.adminTrainingInvites());
    }

    /** 明文邀请码只在这次响应里出现一次，库里只存哈希。 */
    @PostMapping("/invites")
    public Result<InspectionInternalClient.TrainingInviteSummary> createInvite(
            @RequestHeader("Authorization") String authorization,
            @RequestBody InspectionInternalClient.TrainingInviteCreateRequest request) {
        AuthInternalClient.AdminAccountSummary admin = currentAdminService.requireAdmin(authorization);
        InspectionInternalClient.TrainingInviteSummary created =
                inspectionInternalClient.adminCreateTrainingInvite(admin.adminAccountId(), request);
        auditStore.record(admin.adminAccountId(), MODULE, "invite:" + created.id(), "INVITE_CREATE", null,
                created.label() + " / " + created.maxUses(), "");
        return Result.success(created);
    }

    @PutMapping("/invites/{inviteId}")
    public Result<InspectionInternalClient.TrainingInviteSummary> updateInvite(
            @RequestHeader("Authorization") String authorization, @PathVariable Long inviteId,
            @RequestBody InspectionInternalClient.TrainingInviteUpdateRequest request) {
        AuthInternalClient.AdminAccountSummary admin = currentAdminService.requireAdmin(authorization);
        InspectionInternalClient.TrainingInviteSummary updated = inspectionInternalClient.adminUpdateTrainingInvite(inviteId, request);
        auditStore.record(admin.adminAccountId(), MODULE, "invite:" + inviteId, "INVITE_UPDATE", null,
                (updated.enabled() ? "ENABLED" : "DISABLED") + " / " + updated.maxUses() + " / " + updated.expiresAt(), "");
        return Result.success(updated);
    }

    @GetMapping("/export.csv")
    public ResponseEntity<byte[]> export(@RequestHeader("Authorization") String authorization) {
        AuthInternalClient.AdminAccountSummary admin = currentAdminService.requireAdmin(authorization);
        String csv = inspectionInternalClient.adminTrainingExportCsv();
        auditStore.record(admin.adminAccountId(), MODULE, "export", "EXPORT", null, null, "training CSV export");
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=training-export.csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/students")
    public Result<List<AuthInternalClient.StudentAccountSummary>> students(@RequestHeader("Authorization") String authorization) {
        currentAdminService.requireAdmin(authorization);
        return Result.success(authInternalClient.adminStudentAccounts());
    }

    /** 只接受学生账号，避免教学管理员借这个接口停用医生。 */
    @PostMapping("/students/{doctorAccountId}/status")
    public Result<AuthInternalClient.StudentAccountSummary> updateStudentStatus(
            @RequestHeader("Authorization") String authorization, @PathVariable Long doctorAccountId,
            @RequestBody StatusRequest request) {
        AuthInternalClient.AdminAccountSummary admin = currentAdminService.requireAdmin(authorization);
        if (request == null || request.enabled() == null) {
            throw new BusinessException(400, "请指定启用或禁用");
        }
        AuthInternalClient.StudentAccountSummary student = authInternalClient.adminStudentAccounts().stream()
                .filter(item -> doctorAccountId.equals(item.doctorAccountId()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(404, "学生账号不存在"));
        authInternalClient.adminUpdateDoctorAccountStatus(
                new AuthInternalClient.DoctorAccountStatusRequest(doctorAccountId, request.enabled()));
        auditStore.record(admin.adminAccountId(), MODULE, "student:" + doctorAccountId, "STUDENT_STATUS",
                Boolean.TRUE.equals(student.enabled()) ? "ENABLED" : "DISABLED",
                request.enabled() ? "ENABLED" : "DISABLED", "");
        return Result.success(new AuthInternalClient.StudentAccountSummary(student.doctorAccountId(), student.username(),
                request.enabled(), student.createdAt(), student.trainingInviteId(), student.inviteLabel(),
                student.startedCount(), student.submittedCount()));
    }

    public record ReasonRequest(String reason) {
    }

    public record StatusRequest(Boolean enabled) {
    }
}
