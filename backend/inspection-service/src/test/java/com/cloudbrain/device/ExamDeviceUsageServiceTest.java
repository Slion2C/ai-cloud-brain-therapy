package com.cloudbrain.device;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import com.cloudbrain.common.internal.client.RegistrationInternalClient;
import com.cloudbrain.device.domain.*;
import com.cloudbrain.device.repository.*;
import com.cloudbrain.device.service.*;
import com.cloudbrain.doctor.domain.*;
import com.cloudbrain.examorder.domain.ExamOrder;
import com.cloudbrain.examorder.repository.ExamOrderRepository;
import com.cloudbrain.patient.domain.Patient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExamDeviceUsageServiceTest {
    final MedicalDeviceRepository devices = mock(MedicalDeviceRepository.class);
    final MedicalDeviceUsageRecordRepository records = mock(MedicalDeviceUsageRecordRepository.class);
    final ExamOrderRepository orders = mock(ExamOrderRepository.class);
    final AuthInternalClient auth = mock(AuthInternalClient.class);
    final ExamDeviceUsageService service = new ExamDeviceUsageService(devices, records, orders, auth);
    final DoctorAccount actor = mock(DoctorAccount.class);
    final ExamOrder order = mock(ExamOrder.class);
    final MedicalDeviceCategory category = new MedicalDeviceCategory("IMG", "影像", true, null);
    final MedicalDevice device = new MedicalDevice("TEST-CT", "测试设备", category, 1L, "影像科", null, null, null, "ENABLED", null, null);

    @BeforeEach void setup() {
        ReflectionTestUtils.setField(device, "id", 5L);
        when(actor.getId()).thenReturn(7L);
        when(auth.doctorAccount(7L)).thenReturn(new AuthInternalClient.DoctorAccountSummary(
            7L, "exam", "执行医生", "exam", "检查医生", "影像科", "医生", null, true));
        when(devices.lock(5L)).thenReturn(Optional.of(device));
        when(order.getId()).thenReturn(11L);
        when(order.getOrderNo()).thenReturn("EXO-TEST");
        Patient patient = mock(Patient.class); when(patient.getName()).thenReturn("测试患者");
        Doctor doctor = mock(Doctor.class); when(doctor.getId()).thenReturn(3L); when(doctor.getName()).thenReturn("开单医生");
        when(order.getPatient()).thenReturn(patient); when(order.getDoctor()).thenReturn(doctor);
    }

    @Test void recordsActualOrderAndAuthenticatedOperator() {
        service.start(actor, order, 5L);
        var captor = org.mockito.ArgumentCaptor.forClass(MedicalDeviceUsageRecord.class);
        verify(records).save(captor.capture());
        var record = captor.getValue();
        assertThat(record.getExamOrderId()).isEqualTo(11L);
        assertThat(record.getDoctorId()).isEqualTo(3L);
        assertThat(record.getDoctorName()).isEqualTo("开单医生");
        assertThat(record.getOperatorName()).isEqualTo("执行医生");
        assertThat(record.getOperatorAccountId()).isEqualTo(7L);
        assertThat(record.getSource()).isEqualTo("DOCTOR_WORKFLOW");
        assertThat(record.getResultStatus()).isEqualTo("PROCESSING");
        assertThat(record.getDuration()).isNull();
    }

    @Test void rejectsMissingDeviceInsteadOfGuessing() {
        assertThatThrownBy(() -> service.start(actor, order, null)).isInstanceOf(BusinessException.class);
        verify(records, never()).save(any());
    }

    @Test void retryIsIdempotentAndCannotChangeRecordedDevice() {
        var record = new MedicalDeviceUsageRecord(device, order, 7L, "执行医生");
        when(records.findByExamOrderIdAndSource(11L, "DOCTOR_WORKFLOW"))
            .thenReturn(Optional.of(record));
        service.start(actor, order, 5L);
        assertThatThrownBy(() -> service.start(actor, order, 9L)).isInstanceOf(BusinessException.class);
        verify(records, never()).save(any());
    }

    @Test void rejectsStoppedMaintenanceAbnormalAndDisabledCategory() {
        for (String state : List.of("STOPPED", "MAINTENANCE", "ABNORMAL")) {
            device.setStatus(state);
            assertThatThrownBy(() -> service.start(actor, order, 5L)).isInstanceOf(BusinessException.class);
        }
        device.setStatus("ENABLED"); category.setEnabled(false);
        assertThatThrownBy(() -> service.start(actor, order, 5L)).isInstanceOf(BusinessException.class);
        verify(records, never()).save(any());
    }

    @Test void rejectsBusyDevice() {
        when(records.existsByDeviceIdAndSourceAndResultStatus(5L, "DOCTOR_WORKFLOW", "PROCESSING")).thenReturn(true);
        assertThatThrownBy(() -> service.start(actor, order, 5L)).isInstanceOf(BusinessException.class);
        verify(records, never()).save(any());
    }

    @Test void rejectsWrongRoleAndDisabledAccount() {
        for (var summary : List.of(
            new AuthInternalClient.DoctorAccountSummary(7L, "user", "医生", "doctor", "门诊", "内科", "医生", 1L, true),
            new AuthInternalClient.DoctorAccountSummary(7L, "user", "医生", "exam", "检查", "影像科", "医生", null, false))) {
            when(auth.doctorAccount(7L)).thenReturn(summary);
            assertThatThrownBy(() -> service.start(actor, order, 5L)).isInstanceOf(BusinessException.class);
        }
        verify(records, never()).save(any());
    }

    @Test void completionUpdatesExistingRecordAndKeepsOriginalExecutionActor() {
        var record = new MedicalDeviceUsageRecord(device, order, 9L, "另一位执行医生");
        when(records.findByExamOrderIdAndSource(11L, "DOCTOR_WORKFLOW")).thenReturn(Optional.of(record));
        when(order.getCompletedAt()).thenReturn(record.getUsedAt().plusMinutes(12));
        service.complete(actor, order);
        assertThat(record.getOperatorAccountId()).isEqualTo(9L);
        assertThat(record.getCompletedByAccountId()).isEqualTo(7L);
        assertThat(record.getDuration()).isEqualTo(12);
        assertThat(record.getResultStatus()).isEqualTo("COMPLETED");
        when(order.getCompletedAt()).thenReturn(record.getUsedAt().plusMinutes(20));
        service.complete(actor, order);
        assertThat(record.getDuration()).isEqualTo(12);
    }

    @Test void historicalCompletionDoesNotInventDeviceUsage() {
        service.complete(actor, order);
        verify(records, never()).save(any());
    }

    @Test void completedOrderCannotBeBackfilled() {
        when(orders.lock(11L)).thenReturn(Optional.of(order));
        when(order.getStatus()).thenReturn("COMPLETED");
        assertThatThrownBy(() -> service.bindProcessing(actor, 11L, 5L)).isInstanceOf(BusinessException.class);
        verify(records, never()).save(any());
    }

    @Test void statisticsExcludeDemoAndLegacyAndRateIsBounded() {
        var real = new MedicalDeviceUsageRecord(device, order, 7L, "执行医生");
        var demo = new MedicalDeviceUsageRecord(device, order, 7L, "演示医生");
        ReflectionTestUtils.setField(demo, "source", "DEMO");
        var legacy = new MedicalDeviceUsageRecord(device, order, 7L, "未核验");
        ReflectionTestUtils.setField(legacy, "source", "LEGACY");
        when(devices.findAll()).thenReturn(List.of(device));
        when(records.findAll()).thenReturn(List.of(real, real, demo, legacy));
        when(records.findAll(any(Sort.class))).thenReturn(List.of(real, demo, legacy));
        var management = new MedicalDeviceManagementService(mock(MedicalDeviceCategoryRepository.class), devices,
            mock(MedicalDeviceMaintenanceRepository.class), records, mock(RegistrationInternalClient.class));
        var stats = management.statistics(LocalDate.now(), LocalDate.now(), null, null);
        assertThat(stats.usageCount()).isEqualTo(2);
        assertThat(stats.usageRate()).isEqualTo(1);
        assertThat(stats.topDevices().get(0).usageCount()).isEqualTo(2);
        assertThat(management.usageRecords(null, null, null, null, 1, 20).total()).isEqualTo(3);
    }
}
