package com.cloudbrain.healthadvice.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.healthadvice.dto.HealthAdviceResponse;
import com.cloudbrain.healthadvice.service.HealthAdviceService;
import com.cloudbrain.patient.service.CurrentPatientService;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HealthAdviceControllerTest {

    private final CurrentPatientService currentPatientService = mock(CurrentPatientService.class);
    private final HealthAdviceService healthAdviceService = mock(HealthAdviceService.class);
    private final HealthAdviceController controller = new HealthAdviceController(currentPatientService, healthAdviceService);

    @Test
    void latestReturnsAdvice() {
        var advice = new HealthAdviceResponse(
                List.of("清淡饮食"), List.of("规律作息"), List.of("散步30分钟"),
                List.of(), "及时复诊", "症状匹配", false, true, LocalDateTime.now());
        when(healthAdviceService.latest(any())).thenReturn(advice);

        var result = controller.latest("Bearer test-jwt");

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().dietAdvice().get(0)).isEqualTo("清淡饮食");
        assertThat(result.data().followUpReminder()).isEqualTo("及时复诊");
    }
}
