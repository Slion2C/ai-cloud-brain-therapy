package com.cloudbrain.doctor.service;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.domain.DoctorAccount;
import com.cloudbrain.doctor.dto.DoctorLoginRequest;
import com.cloudbrain.doctor.dto.DoctorLoginResponse;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * DoctorAuthService 单元测试（JUnit 5 + Mockito）
 * 正常/异常/边界三种场景
 *
 * 注意：DoctorAccount 无参构造器为 protected，使用 Mockito mock 代替直接 new。
 */
@ExtendWith(MockitoExtension.class)
class DoctorAuthServiceTest {

    @Mock
    private DoctorAccountRepository repository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtTokenService jwtTokenService;

    private DoctorAuthService service;

    @BeforeEach
    void setUp() {
        service = new DoctorAuthService(repository, passwordEncoder, jwtTokenService);
    }

    // ──────────────────────────────────────────────
    // 正常场景
    // ──────────────────────────────────────────────

    @Test
    void loginWithValidCredentialsReturnsToken() {
        var account = mock(DoctorAccount.class);
        when(repository.findByUsername("doctor001")).thenReturn(Optional.of(account));
        when(account.getEnabled()).thenReturn(true);
        when(account.getPasswordHash()).thenReturn("hashed123");
        when(account.getId()).thenReturn(1L);
        when(account.getUsername()).thenReturn("doctor001");
        when(account.getRoleId()).thenReturn("doctor");

        when(passwordEncoder.matches("123456", "hashed123")).thenReturn(true);
        when(jwtTokenService.createDoctorToken(1L, "doctor001", "doctor")).thenReturn("jwt-token");
        when(jwtTokenService.expiresInSeconds()).thenReturn(7200L);

        DoctorLoginResponse response = service.login(new DoctorLoginRequest("doctor001", "123456"));

        assertThat(response.token()).isEqualTo("jwt-token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(7200L);
    }

    // ──────────────────────────────────────────────
    // 异常场景
    // ──────────────────────────────────────────────

    @Test
    void loginWithNonExistentUsernameThrows404() {
        when(repository.findByUsername("nonexistent")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new DoctorLoginRequest("nonexistent", "pwd")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("医生账号不存在");
    }

    @Test
    void loginWithDisabledAccountThrows403() {
        var account = mock(DoctorAccount.class);
        when(repository.findByUsername("disabled")).thenReturn(Optional.of(account));
        when(account.getEnabled()).thenReturn(false);

        assertThatThrownBy(() -> service.login(new DoctorLoginRequest("disabled", "pwd")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("医生账号不可用");
    }

    @Test
    void loginWithWrongPasswordThrows400() {
        var account = mock(DoctorAccount.class);
        when(repository.findByUsername("doctor")).thenReturn(Optional.of(account));
        when(account.getEnabled()).thenReturn(true);
        when(account.getPasswordHash()).thenReturn("hash");

        when(passwordEncoder.matches("wrong", "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.login(new DoctorLoginRequest("doctor", "wrong")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("账号或密码错误");
    }

    // ──────────────────────────────────────────────
    // 边界场景
    // ──────────────────────────────────────────────

    @Test
    void loginWithNullUsername() {
        when(repository.findByUsername(null)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new DoctorLoginRequest(null, "pwd")))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void loginWithNullPassword() {
        var account = mock(DoctorAccount.class);
        when(repository.findByUsername("doctor")).thenReturn(Optional.of(account));
        when(account.getEnabled()).thenReturn(true);
        when(account.getPasswordHash()).thenReturn("hash");
        when(passwordEncoder.matches(null, "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.login(new DoctorLoginRequest("doctor", null)))
                .isInstanceOf(BusinessException.class);
    }
}
