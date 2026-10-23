package com.cloudbrain.triage.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import com.cloudbrain.triage.dto.RecommendedDepartmentResponse;
import com.cloudbrain.triage.dto.RecommendedDoctorResponse;
import com.cloudbrain.triage.dto.TriageConsultRequest;
import com.cloudbrain.triage.dto.TriageResultResponse;
import com.cloudbrain.triage.service.TriageService;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TriageControllerTest {

    private final CurrentPatientService currentPatientService = mock(CurrentPatientService.class);
    private final TriageService triageService = mock(TriageService.class);
    private final TriageController controller = new TriageController(currentPatientService, triageService);

    private Patient mockPatient() {
        return new Patient("patient001", "hash", "小明", "13800138000");
    }

    private TriageResultResponse sampleResult() {
        return new TriageResultResponse(
                1L, "COMPLETED", "胸闷气短", "3天", 30, "男", true, 6,
                new RecommendedDepartmentResponse(1L, "呼吸内科"),
                new RecommendedDoctorResponse(1L, "张医生", "主任医师", "呼吸内科"),
                "中风险", "症状匹配", List.of("建议及时就医"),
                true, true, false, LocalDateTime.now());
    }

    @Test
    void consultReturnsTriageResult() {
        when(currentPatientService.requirePatient(any())).thenReturn(mockPatient());
        when(triageService.confirm(any(), any())).thenReturn(sampleResult());

        var result = controller.consult("Bearer test-jwt", new TriageConsultRequest(1L));

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().riskLevel()).isEqualTo("中风险");
    }

    @Test
    void getResultReturnsTriageResult() {
        when(currentPatientService.requirePatient(any())).thenReturn(mockPatient());
        when(triageService.getResult(any(), any())).thenReturn(sampleResult());

        var result = controller.result("Bearer test-jwt", 1L);

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().riskLevel()).isEqualTo("中风险");
    }

    @Test
    void historyReturnsList() {
        when(currentPatientService.requirePatient(any())).thenReturn(mockPatient());
        when(triageService.history(any())).thenReturn(List.of());

        var result = controller.history("Bearer test-jwt");

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data()).isEmpty();
    }

    @Test
    void consultWithoutAuthThrowsException() {
        when(currentPatientService.requirePatient(any()))
                .thenThrow(new BusinessException(401, "未登录"));

        assertThatThrownBy(() -> controller.consult(null, new TriageConsultRequest(1L)))
                .isInstanceOf(BusinessException.class);
    }
}
