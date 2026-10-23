package com.cloudbrain.doctor.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.repository.DoctorRepository;
import com.cloudbrain.doctor.service.CurrentDoctorService;
import com.cloudbrain.doctor.service.DoctorWorkbenchService;
import com.cloudbrain.registration.repository.DoctorScheduleRepository;
import com.cloudbrain.registration.service.RegistrationService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class DoctorControllerTest {

    private final DoctorRepository doctorRepository = mock(DoctorRepository.class);
    private final CurrentDoctorService currentDoctorService = mock(CurrentDoctorService.class);
    private final DoctorWorkbenchService doctorWorkbenchService = mock(DoctorWorkbenchService.class);
    private final DoctorScheduleRepository doctorScheduleRepository = mock(DoctorScheduleRepository.class);
    private final RegistrationService registrationService = mock(RegistrationService.class);
    private final DoctorController controller = new DoctorController(
            doctorRepository,
            currentDoctorService,
            doctorWorkbenchService,
            doctorScheduleRepository,
            registrationService
    );

    @Test
    void nonOutpatientRoleDoesNotReceiveOutpatientSchedule() {
        DoctorAccount account = mock(DoctorAccount.class);
        when(account.getRoleId()).thenReturn("lab");
        when(currentDoctorService.requireDoctor("Bearer token")).thenReturn(account);

        Result<List<com.cloudbrain.doctor.dto.DoctorScheduleResponse>> result =
                controller.mySchedule("Bearer token");

        assertThat(result.data()).isEmpty();
        verifyNoInteractions(doctorScheduleRepository);
        verify(account, never()).getLinkedDoctor();
    }
}
