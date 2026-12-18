package com.cloudbrain.registration.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.department.domain.Department;
import com.cloudbrain.department.repository.DepartmentRepository;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.registration.domain.DoctorSchedule;
import com.cloudbrain.registration.domain.Registration;
import com.cloudbrain.registration.repository.DoctorScheduleRepository;
import com.cloudbrain.registration.repository.DoctorScheduleSlotRepository;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * RegistrationService 单元测试（JUnit 5 + Mockito）
 * 正常/异常/边界三种场景
 */
@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

    @Mock
    private RegistrationRepository registrationRepository;
    @Mock
    private DoctorScheduleRepository scheduleRepository;
    @Mock
    private DoctorScheduleSlotRepository slotRepository;
    @Mock
    private DepartmentRepository departmentRepository;
    @Mock
    private DoctorRepository doctorRepository;

    private RegistrationService service;

    @BeforeEach
    void setUp() {
        service = new RegistrationService(registrationRepository, scheduleRepository, slotRepository,
                departmentRepository, doctorRepository);
    }

    // ──────────────────────────────────────────────
    // 正常场景
    // ──────────────────────────────────────────────

    @Test
    void listByPatientReturnsRegistrations() {
        var patient = mock(com.cloudbrain.patient.domain.Patient.class);
        when(patient.getId()).thenReturn(1L);
        when(registrationRepository.findByPatientIdOrderByCreatedAtDesc(1L)).thenReturn(List.of());
        assertThat(service.list(patient)).isEmpty();
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void detailNonExistingThrows404() {
        var patient = mock(com.cloudbrain.patient.domain.Patient.class);
        when(registrationRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.detail(patient, 999L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("挂号记录不存在");
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void listByPatientWithNullIdDoesNotThrow() {
        var patient = mock(com.cloudbrain.patient.domain.Patient.class);
        when(patient.getId()).thenReturn(null);
        when(registrationRepository.findByPatientIdOrderByCreatedAtDesc(null)).thenReturn(List.of());
        assertThat(service.list(patient)).isEmpty();
    }

    @Test
    void detailRejectsAnotherPatientsRegistrationWith403() {
        var patient = mock(com.cloudbrain.patient.domain.Patient.class);
        when(patient.getId()).thenReturn(1L);
        var otherPatient = mock(com.cloudbrain.patient.domain.Patient.class);
        when(otherPatient.getId()).thenReturn(2L);
        Registration registration = mock(Registration.class);
        when(registration.getPatient()).thenReturn(otherPatient);
        when(registrationRepository.findById(10L)).thenReturn(Optional.of(registration));

        assertThatThrownBy(() -> service.detail(patient, 10L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("无权访问该挂号记录")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));
    }

    @Test
    void checkInRejectsAnotherPatientsRegistrationWith403() {
        var patient = mock(com.cloudbrain.patient.domain.Patient.class);
        when(patient.getId()).thenReturn(1L);
        var otherPatient = mock(com.cloudbrain.patient.domain.Patient.class);
        when(otherPatient.getId()).thenReturn(2L);
        Registration registration = mock(Registration.class);
        when(registration.getPatient()).thenReturn(otherPatient);
        when(registrationRepository.findById(11L)).thenReturn(Optional.of(registration));

        assertThatThrownBy(() -> service.checkIn(patient, 11L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("无权访问该挂号记录")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));
    }
}
