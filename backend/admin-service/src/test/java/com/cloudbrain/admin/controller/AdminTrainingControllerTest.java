package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.service.AdminOperationAuditStore;
import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.common.internal.client.InspectionInternalClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminTrainingControllerTest {

    private static final String AUTH = "Bearer t";

    private final CurrentAdminService currentAdmin = mock(CurrentAdminService.class);
    private final InspectionInternalClient inspection = mock(InspectionInternalClient.class);
    private final AuthInternalClient auth = mock(AuthInternalClient.class);
    private final AdminOperationAuditStore audit = mock(AdminOperationAuditStore.class);
    private final AdminTrainingController controller = new AdminTrainingController(currentAdmin, inspection, auth, audit);

    @BeforeEach
    void init() {
        when(currentAdmin.requireAdmin(AUTH)).thenReturn(
                new AuthInternalClient.AdminAccountSummary(1L, "teach", "教学管理员", "TEACHING_ADMIN", "教学管理员", null, true));
        when(auth.adminStudentAccounts()).thenReturn(List.of(new AuthInternalClient.StudentAccountSummary(
                20L, "S01", true, LocalDateTime.now(), 9L, "第1场", 2, 1)));
    }

    @Test
    void studentStatusRejectsNonStudentAccounts() {
        assertThatThrownBy(() -> controller.updateStudentStatus(AUTH, 3L, new AdminTrainingController.StatusRequest(false)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("学生账号不存在");
        verify(auth, never()).adminUpdateDoctorAccountStatus(any());
    }

    @Test
    void studentStatusUpdatesAndAudits() {
        var result = controller.updateStudentStatus(AUTH, 20L, new AdminTrainingController.StatusRequest(false)).data();
        assertThat(result.enabled()).isFalse();
        verify(auth).adminUpdateDoctorAccountStatus(new AuthInternalClient.DoctorAccountStatusRequest(20L, false));
        verify(audit).record(eq(1L), eq("training"), eq("student:20"), eq("STUDENT_STATUS"), eq("ENABLED"), eq("DISABLED"), anyString());
    }

    @Test
    void retireNeedsReasonAndIsAudited() {
        assertThatThrownBy(() -> controller.retire(AUTH, 5L, new AdminTrainingController.ReasonRequest("  ")))
                .hasMessageContaining("下线原因");
        verify(inspection, never()).adminRetireTrainingCase(anyLong());

        when(inspection.adminRetireTrainingCase(5L)).thenReturn(new InspectionInternalClient.TrainingCaseSummary(
                5L, "TC-1", "病例", "STAGED", "ABNORMAL", "FICTIONAL", "RETIRED", 7L, "张医生",
                null, null, null, null, 3, 2, null));
        assertThat(controller.retire(AUTH, 5L, new AdminTrainingController.ReasonRequest("答案键有误")).data().status())
                .isEqualTo("RETIRED");
        verify(audit).record(1L, "training", "case:5", "RETIRE", "PUBLISHED", "RETIRED", "答案键有误");
    }
}
