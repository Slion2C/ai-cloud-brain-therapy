package com.cloudbrain.doctor.service;

import com.cloudbrain.common.internal.client.InspectionInternalClient;
import com.cloudbrain.common.internal.client.PrescriptionInternalClient;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.registration.repository.RegistrationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DoctorWorkbenchServiceTest {

    @Mock
    private RegistrationRepository registrationRepository;
    @Mock
    private InspectionInternalClient inspectionInternalClient;
    @Mock
    private PrescriptionInternalClient prescriptionInternalClient;

    private DoctorWorkbenchService service;

    @BeforeEach
    void setUp() {
        service = new DoctorWorkbenchService(
                registrationRepository,
                inspectionInternalClient,
                prescriptionInternalClient
        );
    }

    @Test
    void nonOutpatientAccountCannotBeSwitchedToOutpatientQueueByRequestParameter() {
        DoctorAccount account = mock(DoctorAccount.class);
        when(account.getRoleId()).thenReturn("exam");
        when(inspectionInternalClient.activeExamOrders(100)).thenReturn(List.of());
        when(inspectionInternalClient.activeExamOrders(5)).thenReturn(List.of());

        var statistics = service.statistics(account, "doctor");
        var workbench = service.workbench(account, "doctor");

        assertThat(statistics.pendingCount()).isZero();
        assertThat(workbench.quickActions())
                .extracting(item -> item.targetPath())
                .containsOnly("/exam-orders");
        verify(inspectionInternalClient).activeExamOrders(100);
        verify(inspectionInternalClient).activeExamOrders(5);
        verifyNoInteractions(registrationRepository, prescriptionInternalClient);
        verify(account, never()).getLinkedDoctor();
    }

    @Test
    void outpatientAccountStillUsesOutpatientQueueWhenRequestRoleIsDifferent() {
        DoctorAccount account = mock(DoctorAccount.class);
        when(account.getRoleId()).thenReturn("doctor");
        when(account.getLinkedDoctor()).thenReturn(null);

        var statistics = service.statistics(account, "pharmacy");

        assertThat(statistics.pendingCount()).isZero();
        verifyNoInteractions(registrationRepository, inspectionInternalClient, prescriptionInternalClient);
    }
}
