package com.cloudbrain.auth.service;

import com.cloudbrain.admin.domain.AdminAccount;
import com.cloudbrain.admin.dto.AdminLoginRequest;
import com.cloudbrain.admin.repository.AdminAccountRepository;
import com.cloudbrain.admin.service.AdminAuthService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.doctor.service.DoctorAuthService;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.cloudbrain.patient.repository.PatientPhoneBindingRepository;
import com.cloudbrain.patient.repository.PatientRepository;
import com.cloudbrain.patient.service.PatientAuthService;
import com.cloudbrain.rbac.service.RbacService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoginSecurityHardeningTest {

    private final LoginAttemptService attempts = new LoginAttemptService();

    @Test
    void patientPasswordLoginDoesNotRevealWhetherAccountExistsAndLocksAfterFiveFailures() {
        PatientRepository patients = mock(PatientRepository.class);
        PasswordEncoder passwords = mock(PasswordEncoder.class);
        PatientAuthService service = new PatientAuthService(patients, mock(PatientPhoneBindingRepository.class),
                passwords, mock(CaptchaService.class), mock(JwtTokenService.class), mock(RbacService.class), attempts);
        when(patients.findByUsername("unknown")).thenReturn(Optional.empty());
        Patient patient = mock(Patient.class);
        when(patient.isPasswordLoginEnabled()).thenReturn(true);
        when(patient.getEnabled()).thenReturn(true);
        when(patient.getPasswordHash()).thenReturn("hash");
        when(passwords.matches("wrong", "hash")).thenReturn(false);
        when(patients.findByUsername("patient001")).thenReturn(Optional.of(patient));

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> service.login(password("unknown", "wrong"), "203.0.113.10"))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("账号或密码错误");
        }
        assertThatThrownBy(() -> service.login(password("unknown", "wrong"), "203.0.113.10"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(LoginAttemptService.LOCKED_MESSAGE);
    }

    @Test
    void patientPasswordLoginErrorIsSameForWrongPasswordAndDisabledAccount() {
        PatientRepository patients = mock(PatientRepository.class);
        PasswordEncoder passwords = mock(PasswordEncoder.class);
        PatientAuthService service = new PatientAuthService(patients, mock(PatientPhoneBindingRepository.class),
                passwords, mock(CaptchaService.class), mock(JwtTokenService.class), mock(RbacService.class), attempts);
        Patient patient = mock(Patient.class);
        when(patient.isPasswordLoginEnabled()).thenReturn(true);
        when(patient.getPasswordHash()).thenReturn("hash");
        when(patients.findByUsername("patient001")).thenReturn(Optional.of(patient));
        when(passwords.matches("wrong", "hash")).thenReturn(false);
        assertThatThrownBy(() -> service.login(password("patient001", "wrong"), "203.0.113.11"))
                .isInstanceOf(BusinessException.class).hasMessage("账号或密码错误");

        Patient disabled = mock(Patient.class);
        when(disabled.isPasswordLoginEnabled()).thenReturn(true);
        when(disabled.getPasswordHash()).thenReturn("hash");
        when(disabled.getEnabled()).thenReturn(false);
        when(passwords.matches("correct", "hash")).thenReturn(true);
        when(patients.findByUsername("disabled")).thenReturn(Optional.of(disabled));
        assertThatThrownBy(() -> service.login(password("disabled", "correct"), "203.0.113.11"))
                .isInstanceOf(BusinessException.class).hasMessage("账号或密码错误");
    }

    @Test
    void doctorLoginUsesGenericErrorAndLocksAfterRepeatedFailures() {
        DoctorAccountRepository accounts = mock(DoctorAccountRepository.class);
        PasswordEncoder passwords = mock(PasswordEncoder.class);
        DoctorAuthService service = new DoctorAuthService(accounts, passwords, mock(JwtTokenService.class),
                mock(RbacService.class), attempts);
        when(accounts.findByUsername("missing")).thenReturn(Optional.empty());
        DoctorAccount account = mock(DoctorAccount.class);
        when(account.getEnabled()).thenReturn(true);
        when(account.getPasswordHash()).thenReturn("hash");
        when(accounts.findByUsername("doctor001")).thenReturn(Optional.of(account));
        when(passwords.matches("wrong", "hash")).thenReturn(false);

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> service.login(new DoctorLoginRequest("doctor001", "wrong"), "203.0.113.20"))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("账号或密码错误");
        }
        assertThatThrownBy(() -> service.login(new DoctorLoginRequest("doctor001", "wrong"), "203.0.113.20"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(LoginAttemptService.LOCKED_MESSAGE);
    }

    @Test
    void adminLoginUsesGenericErrorAndLocksAfterRepeatedFailures() {
        AdminAccountRepository accounts = mock(AdminAccountRepository.class);
        PasswordEncoder passwords = mock(PasswordEncoder.class);
        AdminAuthService service = new AdminAuthService(accounts, passwords, mock(JwtTokenService.class),
                mock(RbacService.class), attempts);
        when(accounts.findByUsername("missing")).thenReturn(Optional.empty());
        AdminAccount account = mock(AdminAccount.class);
        when(account.getEnabled()).thenReturn(true);
        when(account.getPasswordHash()).thenReturn("hash");
        when(accounts.findByUsername("admin")).thenReturn(Optional.of(account));
        when(passwords.matches("wrong", "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.login(new AdminLoginRequest("missing", "wrong"), "203.0.113.30"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("账号或密码错误");
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> service.login(new AdminLoginRequest("admin", "wrong"), "203.0.113.30"))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("账号或密码错误");
        }
        assertThatThrownBy(() -> service.login(new AdminLoginRequest("admin", "wrong"), "203.0.113.30"))
                .isInstanceOf(BusinessException.class)
                .hasMessage(LoginAttemptService.LOCKED_MESSAGE);
    }

    @Test
    void successfulLoginClearsPreviousFailures() {
        PatientRepository patients = mock(PatientRepository.class);
        PasswordEncoder passwords = mock(PasswordEncoder.class);
        JwtTokenService tokens = mock(JwtTokenService.class);
        PatientAuthService service = new PatientAuthService(patients, mock(PatientPhoneBindingRepository.class),
                passwords, mock(CaptchaService.class), tokens, mock(RbacService.class), attempts);
        Patient patient = mock(Patient.class);
        when(patient.getId()).thenReturn(7L);
        when(patient.getUsername()).thenReturn("patient001");
        when(patient.isPasswordLoginEnabled()).thenReturn(true);
        when(patient.getEnabled()).thenReturn(true);
        when(patient.getPasswordHash()).thenReturn("hash");
        when(patients.findByUsername("patient001")).thenReturn(Optional.of(patient));
        when(passwords.matches("wrong", "hash")).thenReturn(false);
        when(passwords.matches("right", "hash")).thenReturn(true);
        when(tokens.createPatientToken(anyLong(), anyString())).thenReturn("token");
        when(tokens.expiresInSeconds()).thenReturn(7200L);

        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> service.login(password("patient001", "wrong"), "203.0.113.40"))
                    .isInstanceOf(BusinessException.class);
        }
        assertThat(service.login(password("patient001", "right"), "203.0.113.40").token()).isEqualTo("token");
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> service.login(password("patient001", "wrong"), "203.0.113.40"))
                    .isInstanceOf(BusinessException.class);
        }
        assertThat(attempts.isLocked("patient", "patient001", "203.0.113.40")).isFalse();
    }

    private static PatientLoginRequest password(String username, String password) {
        return new PatientLoginRequest(username, password, "", "", false, null);
    }
}
