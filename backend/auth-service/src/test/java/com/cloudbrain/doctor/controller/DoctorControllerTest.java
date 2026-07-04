package com.cloudbrain.doctor.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.service.DoctorAuthService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DoctorControllerTest {

    private final DoctorAuthService doctorAuthService = mock(DoctorAuthService.class);
    private final DoctorController controller = new DoctorController(doctorAuthService);

    @Test
    void loginWithValidCredentialsReturnsToken() {
        when(doctorAuthService.login(any())).thenReturn(
                new DoctorLoginResponse("jwt-token", "Bearer", 7200L, null, null));

        var result = controller.login(new DoctorLoginRequest("doctor001", "123456"));

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().token()).isEqualTo("jwt-token");
    }

    @Test
    void loginWithNonExistentAccountThrowsException() {
        when(doctorAuthService.login(any())).thenThrow(new BusinessException(404, "医生账号不存在"));

        assertThatThrownBy(() -> controller.login(new DoctorLoginRequest("nonexistent", "123456")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("医生账号不存在");
    }

    @Test
    void loginWithDisabledAccountThrowsException() {
        when(doctorAuthService.login(any())).thenThrow(new BusinessException(403, "医生账号不可用"));

        assertThatThrownBy(() -> controller.login(new DoctorLoginRequest("disabled", "123456")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("医生账号不可用");
    }
}
