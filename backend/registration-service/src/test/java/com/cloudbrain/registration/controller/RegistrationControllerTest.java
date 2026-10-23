package com.cloudbrain.registration.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.service.CurrentPatientService;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.registration.dto.AvailableScheduleResponse;
import com.cloudbrain.registration.dto.AvailableScheduleResponse.ScheduleSlotResponse;
import com.cloudbrain.registration.dto.QueueEstimateResponse;
import com.cloudbrain.registration.dto.DoctorPatientQueueResponse;
import com.cloudbrain.registration.service.DoctorPatientQueueService;
import com.cloudbrain.registration.service.RegistrationService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

class RegistrationControllerTest {

    private final RegistrationService registrationService = mock(RegistrationService.class);
    private final CurrentPatientService currentPatientService = mock(CurrentPatientService.class);
    private final CurrentDoctorService currentDoctorService = mock(CurrentDoctorService.class);
    private final DoctorPatientQueueService doctorPatientQueueService = mock(DoctorPatientQueueService.class);
    private final RegistrationController controller = new RegistrationController(
            registrationService, currentPatientService, currentDoctorService, doctorPatientQueueService);

    @Test
    void schedulesReturnsList() {
        var slot = new ScheduleSlotResponse(
                1L, "09:00-10:00", LocalTime.of(9, 0), LocalTime.of(10, 0), 10, 8, true);
        var schedule = new AvailableScheduleResponse(1L, 1L, "张医生", 1L,
                "呼吸内科", "主任医师", "呼吸系统疾病", LocalDate.of(2026, 7, 1),
                "08:00-12:00", "MORNING", LocalTime.of(8, 0), LocalTime.of(12, 0),
                30, 15, 30, 15, "ENABLED", List.of(slot));
        when(registrationService.availableSchedules(1L, "2026-07-01")).thenReturn(List.of(schedule));

        var result = controller.schedules(1L, "2026-07-01");

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().get(0).doctorName()).isEqualTo("张医生");
    }

    @Test
    void queueEstimateReturnsResult() {
        var estimate = new QueueEstimateResponse(1L, "2026-07-01", "09:30", 3, 8, 30, null);
        when(registrationService.estimate(1L, "2026-07-01", "09:30")).thenReturn(estimate);

        var result = controller.queueEstimate(1L, "2026-07-01", "09:30");

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().estimatedWaitMinutes()).isEqualTo(30);
    }

    @Test
    void doctorHistoryUsesRequestedSevenDayWindow() {
        var account = mock(com.cloudbrain.doctor.domain.DoctorAccount.class);
        when(currentDoctorService.requireDoctor("Bearer doctor-token")).thenReturn(account);
        when(doctorPatientQueueService.recentHistory(account, 7)).thenReturn(List.of(
                new DoctorPatientQueueResponse(9L, 4L, "患者", 32, "F", "咳嗽", "低风险",
                        "A001", "COMPLETED", "已完成", null)));

        var result = controller.doctorHistory("Bearer doctor-token", 7);

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data()).hasSize(1);
        verify(doctorPatientQueueService).recentHistory(account, 7);
    }
}
