package com.cloudbrain.consultation.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.Result;
import com.cloudbrain.consultation.dto.ConsultationDetailResponse;
import com.cloudbrain.consultation.dto.ConsultationSaveRequest;
import com.cloudbrain.consultation.dto.ConsultationSaveResponse;
import com.cloudbrain.consultation.service.ConsultationService;
import com.cloudbrain.outpatient.auth.CurrentDoctorContext;
import com.cloudbrain.outpatient.auth.OutpatientCurrentUserService;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConsultationControllerTest {

    private final OutpatientCurrentUserService currentUserService = mock(OutpatientCurrentUserService.class);
    private final ConsultationService consultationService = mock(ConsultationService.class);
    private final ConsultationController controller = new ConsultationController(currentUserService, consultationService);

    @Test
    void saveReturnsResponse() {
        var doctor = new CurrentDoctorContext(1L, "doctor", "张医生", "doctor",
                "门诊医生", "呼吸内科", "主任医师", 1L);
        when(currentUserService.requireDoctor(any())).thenReturn(doctor);
        when(consultationService.save(any(), any())).thenReturn(new ConsultationSaveResponse(1L, "task-123"));

        var request = new ConsultationSaveRequest(1L, 1L, "主诉", "现病史", "既往史",
                "体格检查", "初步诊断", null);
        var result = controller.save("Bearer test-jwt", request);

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().consultationId()).isEqualTo(1L);
    }

    @Test
    void currentReturnsDetail() {
        var doctor = new CurrentDoctorContext(1L, "doctor", "张医生", "doctor",
                "门诊医生", "呼吸内科", "主任医师", 1L);
        when(currentUserService.requireDoctor(any())).thenReturn(doctor);
        when(consultationService.current(any(), any())).thenReturn(
                new ConsultationDetailResponse(1L, 1L, 1L, "主诉", "现病史",
                        "既往史", "体格检查", "初步诊断", null, "IN_PROGRESS",
                        LocalDateTime.now(), LocalDateTime.now()));

        var result = controller.current("Bearer test-jwt", 1L);

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().chiefComplaint()).isEqualTo("主诉");
    }

    @Test
    void saveWithoutAuthThrowsException() {
        when(currentUserService.requireDoctor(any()))
                .thenThrow(new BusinessException(401, "未登录"));

        assertThatThrownBy(() -> controller.save(null, new ConsultationSaveRequest(1L, 1L, "主诉",
                "现病史", "既往史", "体格检查", "初步诊断", null)))
                .isInstanceOf(BusinessException.class);
    }
}
