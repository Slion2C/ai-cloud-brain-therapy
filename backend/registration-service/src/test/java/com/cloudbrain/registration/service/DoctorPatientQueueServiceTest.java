package com.cloudbrain.registration.service;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.NotificationInternalClient;
import com.cloudbrain.common.internal.client.OutpatientInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;
import com.cloudbrain.doctor.domain.Doctor;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * DoctorPatientQueueService 单元测试（JUnit 5 + Mockito）
 * 注意：Doctor.getLinkedDoctor() 是 final 方法，无法被 Mockito 拦截，
 * 因此涉及完整权限校验链路的测试需简化。
 */
@ExtendWith(MockitoExtension.class)
class DoctorPatientQueueServiceTest {

    @Mock
    private RegistrationRepository registrationRepository;
    @Mock
    private OutpatientInternalClient outpatientClient;
    @Mock
    private PrescriptionInternalClient prescriptionClient;
    @Mock
    private NotificationInternalClient notificationClient;

    private DoctorPatientQueueService service;

    @BeforeEach
    void setUp() {
        service = new DoctorPatientQueueService(registrationRepository, outpatientClient, prescriptionClient, notificationClient);
    }

    @Test
    void todayListWithNonDoctorRoleThrows403() {
        var account = mock(DoctorAccount.class);
        when(account.getRoleId()).thenReturn("exam");

        assertThatThrownBy(() -> service.todayList(account))
                .isInstanceOf(BusinessException.class)
                .hasMessage("仅门诊医生可访问患者队列");
    }

    @Test
    void todayListWithNoLinkedDoctorThrows403() {
        var account = mock(DoctorAccount.class);
        when(account.getRoleId()).thenReturn("doctor");
        // getLinkedDoctor() 是 final → 返回 null（Mockito 默认）
        // requireOutpatientDoctor 检查到 null 后抛出 403

        assertThatThrownBy(() -> service.todayList(account))
                .isInstanceOf(BusinessException.class)
                .hasMessage("医生账号未关联门诊医生");
    }
}
