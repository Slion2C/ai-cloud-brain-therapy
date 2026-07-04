package com.cloudbrain.patient.controller;

import com.cloudbrain.common.BusinessException;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.cloudbrain.patient.dto.PatientLoginResponse;
import com.cloudbrain.patient.dto.PatientProfile;
import com.cloudbrain.patient.dto.PatientRegisterRequest;
import com.cloudbrain.patient.service.PatientAuthService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PatientAuthControllerTest {

    private final PatientAuthService patientAuthService = mock(PatientAuthService.class);
    private final PatientAuthController controller = new PatientAuthController(patientAuthService);

    @Test
    void loginWithValidCredentialsReturnsToken() {
        var request = new PatientLoginRequest("patient001", "123456", "123456", "captcha", false, null);
        var profile = new PatientProfile(1L, "patient001", "小明", "138****5678", "PATIENT");
        when(patientAuthService.login(any())).thenReturn(
                new PatientLoginResponse("jwt-token", "Bearer", 7200L, profile, null));

        var result = controller.login(request);

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().token()).isEqualTo("jwt-token");
        assertThat(result.data().patient().name()).isEqualTo("小明");
    }

    @Test
    void loginWithWrongPasswordThrowsException() {
        var request = new PatientLoginRequest("patient001", "wrong", "123456", "captcha", false, null);
        when(patientAuthService.login(any())).thenThrow(new BusinessException(400, "账号或密码错误"));

        assertThatThrownBy(() -> controller.login(request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("账号或密码错误");
    }

    @Test
    void infoWithNonPatientRoleThrows403() {
        assertThatThrownBy(() -> controller.info("1", "DOCTOR_USER"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("仅患者账号可访问");
    }

    @Test
    void infoWithInvalidTokenThrows401() {
        assertThatThrownBy(() -> controller.info("not-a-number", "PATIENT"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Token 无效");
    }

    @Test
    void infoWithValidPatientReturnsProfile() {
        var profile = new PatientProfile(1L, "patient001", "小明", "138****5678", "PATIENT");
        when(patientAuthService.currentProfile(1L)).thenReturn(profile);

        var result = controller.info("1", "PATIENT");

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().name()).isEqualTo("小明");
    }

    @Test
    void registerDelegatesToService() {
        var request = new PatientRegisterRequest("patient001", "123456", "小明",
                "13800138000", 25, "男", "", "", "");
        when(patientAuthService.register(any())).thenReturn(
                new PatientProfile(1L, "patient001", "小明", "138****5678", "PATIENT"));

        var result = controller.register(request);

        assertThat(result.code()).isEqualTo(200);
        assertThat(result.data().username()).isEqualTo("patient001");
    }
}
