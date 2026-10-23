package com.cloudbrain.patient.service;

import com.cloudbrain.auth.service.CaptchaService;
import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.patient.domain.Patient;
import com.cloudbrain.patient.domain.PatientPhoneBinding;
import com.cloudbrain.patient.dto.PatientLoginRequest;
import com.cloudbrain.patient.repository.PatientRepository;
import com.cloudbrain.patient.repository.PatientPhoneBindingRepository;
import com.cloudbrain.rbac.service.RbacService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PatientAuthServiceTest {
    private final PatientRepository repository = mock(PatientRepository.class);
    private final PatientPhoneBindingRepository bindings = mock(PatientPhoneBindingRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final CaptchaService captcha = mock(CaptchaService.class);
    private final JwtTokenService tokens = mock(JwtTokenService.class);
    private final RbacService rbac = mock(RbacService.class);
    private final PatientAuthService service = new PatientAuthService(repository, bindings, passwords, captcha, tokens, rbac);
    private Patient patient;

    @BeforeEach
    void setUp() {
        patient = new Patient("patient001", "hash", "测试患者", "13800138000");
        ReflectionTestUtils.setField(patient, "id", 7L);
        when(tokens.createPatientToken(7L, "patient001")).thenReturn("test-token");
        when(bindings.findLockedByPhone("13800138000"))
                .thenReturn(Optional.of(new PatientPhoneBinding("13800138000", null)));
    }

    private PatientLoginRequest phoneRequest() {
        return new PatientLoginRequest("13800138000", "", "654321", "sent-token", false, null, "PHONE_CODE");
    }

    @Test
    void phoneLoginUsesBoundPhoneInsteadOfUsernameAndPassword() {
        when(repository.findTop2ByPhone("13800138000")).thenReturn(List.of(patient));
        assertThat(service.login(phoneRequest()).token()).isEqualTo("test-token");
        verify(captcha).verify("sent-token", "654321", "13800138000");
        verify(repository, never()).findByUsername(anyString());
        verifyNoInteractions(passwords);
    }

    @Test
    void oldPhoneClientWithNoModeStillRequiresSmsAndUsesBoundPhone() {
        when(repository.findTop2ByPhone("13800138000")).thenReturn(List.of(patient));
        var legacy = new PatientLoginRequest("13800138000", "123456", "654321", "sent-token", false, null);
        assertThat(service.login(legacy).token()).isEqualTo("test-token");
        verify(captcha).verify("sent-token", "654321", "13800138000");
        verify(repository, never()).findByUsername(anyString());
        verifyNoInteractions(passwords);
    }

    @Test
    void oldPhoneClientCannotLoginUsingPasswordWhenSmsIsWrong() {
        doThrow(new BusinessException("验证码错误")).when(captcha).verify("sent-token", "654321", "13800138000");
        var legacy = new PatientLoginRequest("13800138000", "123456", "654321", "sent-token", false, null);
        assertThatThrownBy(() -> service.login(legacy)).hasMessage("验证码错误");
        verifyNoInteractions(repository, tokens, passwords);
    }

    @Test
    void incorrectCodeNeverLooksUpAccountOrIssuesToken() {
        doThrow(new BusinessException("验证码错误")).when(captcha).verify("sent-token", "654321", "13800138000");
        assertThatThrownBy(() -> service.login(phoneRequest())).hasMessage("验证码错误");
        verifyNoInteractions(repository, tokens, passwords);
    }

    @Test
    void unregisteredPhoneWithoutConsentDoesNotCreateAccount() {
        when(repository.findTop2ByPhone("13800138000")).thenReturn(List.of());
        assertThatThrownBy(() -> service.login(phoneRequest())).hasMessage("首次使用手机号登录，请先同意用户协议与隐私政策");
        verify(repository, never()).save(any());
        verify(repository, never()).saveAndFlush(any());
        verifyNoInteractions(tokens);
    }

    @Test
    void ambiguousPhoneDoesNotChooseAnArbitraryPatient() {
        when(repository.findTop2ByPhone("13800138000")).thenReturn(List.of(patient, patient));
        assertThatThrownBy(() -> service.login(phoneRequest())).hasMessage("该手机号绑定多个账号，请使用账号密码登录");
        verifyNoInteractions(tokens);
    }

    @Test
    void disabledPatientCannotLoginByPhone() {
        patient.setEnabled(false);
        when(repository.findTop2ByPhone("13800138000")).thenReturn(List.of(patient));
        assertThatThrownBy(() -> service.login(phoneRequest())).hasMessage("账号不可用");
        verifyNoInteractions(tokens);
    }

    @Test
    void missingCodeAndUnknownModesCannotBypassAuthentication() {
        assertThatThrownBy(() -> service.login(new PatientLoginRequest("13800138000", "", "", "", false, null, "PHONE_CODE")))
                .hasMessage("请先获取验证码并输入6位验证码");
        assertThatThrownBy(() -> service.login(new PatientLoginRequest("patient001", "123456", "", "", false, null, "OTHER")))
                .hasMessage("不支持的登录方式");
        verifyNoInteractions(repository, tokens, captcha);
    }

    @Test
    void legacyPasswordLoginRequiresPasswordAndDoesNotSendSms() {
        when(repository.findByUsername("patient001")).thenReturn(Optional.of(patient));
        when(passwords.matches("123456", "hash")).thenReturn(true);
        assertThat(service.login(new PatientLoginRequest("patient001", "123456", "", "", false, null)).token())
                .isEqualTo("test-token");
        assertThatThrownBy(() -> service.login(new PatientLoginRequest("patient001", "", "", "", false, null)))
                .hasMessage("密码不能为空");
        verifyNoInteractions(captcha);
    }
}
