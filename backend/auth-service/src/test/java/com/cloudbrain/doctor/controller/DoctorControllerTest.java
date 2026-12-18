package com.cloudbrain.doctor.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.service.DoctorAuthService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DoctorControllerTest {

    private final DoctorAuthService doctorAuthService = mock(DoctorAuthService.class);
    private final DoctorController controller = new DoctorController(doctorAuthService,
            mock(com.cloudbrain.doctor.service.StudentRegisterService.class),
            new com.cloudbrain.doctor.service.StudentRegisterRateLimiter());

    @Test
    void loginWithValidCredentialsReturnsToken() {
        when(doctorAuthService.login(any(), any())).thenReturn(
                new DoctorLoginResponse("jwt-token", "Bearer", 7200L, null, null));

        var result = controller.login(new DoctorLoginRequest("doctor001", "123456"), new MockHttpServletRequest());

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().token()).isEqualTo("jwt-token");
    }

    @Test
    void loginFailureIsGenericForUnknownOrDisabledAccount() {
        when(doctorAuthService.login(any(), any())).thenThrow(new BusinessException(400, "账号或密码错误"));

        assertThatThrownBy(() -> controller.login(new DoctorLoginRequest("nonexistent", "123456"), new MockHttpServletRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("账号或密码错误");
        assertThatThrownBy(() -> controller.login(new DoctorLoginRequest("disabled", "123456"), new MockHttpServletRequest()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("账号或密码错误");
    }

    @Test
    void clientIpUsesLastForwardedHop() {
        MockHttpServletRequest http = new MockHttpServletRequest();
        http.setRemoteAddr("10.0.0.9");
        assertThat(DoctorController.clientIp(http)).isEqualTo("10.0.0.9");
        http.addHeader("X-Forwarded-For", "6.6.6.6, 203.0.113.7");
        assertThat(DoctorController.clientIp(http)).isEqualTo("203.0.113.7");
    }
}
