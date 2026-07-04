package com.cloudbrain.prescription.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.*;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.prescription.repository.PrescriptionRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * PrescriptionService 单元测试（JUnit 5 + Mockito）
 * 正常/异常/边界
 */
@ExtendWith(MockitoExtension.class)
class PrescriptionServiceTest {

    @Mock private PrescriptionRepository repository;
    @Mock private PrescriptionReviewService reviewService;
    @Mock private RegistrationInternalClient registrationClient;
    @Mock private OutpatientInternalClient outpatientClient;
    @Mock private AuthInternalClient authClient;
    @Mock private NotificationInternalClient notificationClient;
    @Mock private EntityManager entityManager;

    private PrescriptionService service;

    @BeforeEach
    void setUp() {
        service = new PrescriptionService(repository, reviewService, registrationClient, outpatientClient,
                authClient, notificationClient, entityManager);
    }

    @Test
    void doctorDetailExistingReturns() {
        var account = mock(DoctorAccount.class);
        var doctor = mock(Doctor.class);
        when(account.getLinkedDoctor()).thenReturn(doctor);
        when(account.getRoleId()).thenReturn("doctor");
        when(doctor.getId()).thenReturn(1L);
        when(repository.findByIdAndDoctorId(1L, 1L))
                .thenReturn(Optional.of(mock(com.cloudbrain.prescription.domain.Prescription.class)));

        assertThat(service.doctorDetail(account, 1L)).isNotNull();
    }

    @Test
    void doctorDetailNonExistingThrows404() {
        var account = mock(DoctorAccount.class);
        var doctor = mock(Doctor.class);
        when(account.getLinkedDoctor()).thenReturn(doctor);
        when(account.getRoleId()).thenReturn("doctor");
        when(doctor.getId()).thenReturn(1L);
        when(repository.findByIdAndDoctorId(999L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.doctorDetail(account, 999L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("处方记录不存在");
    }
}
