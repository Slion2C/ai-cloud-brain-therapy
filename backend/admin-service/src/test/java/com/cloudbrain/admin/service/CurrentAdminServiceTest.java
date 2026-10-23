package com.cloudbrain.admin.service;

import com.cloudbrain.auth.service.JwtTokenService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CurrentAdminServiceTest {

    private static final String VALID_TOKEN_STRING = "eyJhbGciOiJIUzI1NiJ9.valid-token";
    private static final String BEARER_VALID = "Bearer " + VALID_TOKEN_STRING;
    private static final Long ADMIN_ACCOUNT_ID = 1001L;
    private static final JwtTokenService.AdminToken ADMIN_TOKEN =
            new JwtTokenService.AdminToken(ADMIN_ACCOUNT_ID, "admin", "role-1");

    @Mock
    private JwtTokenService jwtTokenService;

    @Mock
    private AuthInternalClient authInternalClient;

    private CurrentAdminService service;

    @BeforeEach
    void setUp() {
        service = new CurrentAdminService(jwtTokenService, authInternalClient);
    }

    @Test
    void requireAdmin_withValidBearerToken_shouldReturnAccount() {
        AuthInternalClient.AdminAccountSummary expectedAccount =
                new AuthInternalClient.AdminAccountSummary(ADMIN_ACCOUNT_ID, "admin", "管理员", "role-1", "超级管理员", true);

        when(jwtTokenService.parseAdminToken(VALID_TOKEN_STRING)).thenReturn(ADMIN_TOKEN);
        when(authInternalClient.adminAccount(ADMIN_ACCOUNT_ID)).thenReturn(expectedAccount);

        AuthInternalClient.AdminAccountSummary result = service.requireAdmin(BEARER_VALID);

        assertThat(result).isNotNull();
        assertThat(result.adminAccountId()).isEqualTo(ADMIN_ACCOUNT_ID);
        assertThat(result.username()).isEqualTo("admin");
        assertThat(result.enabled()).isTrue();
        verify(jwtTokenService).parseAdminToken(VALID_TOKEN_STRING);
        verify(authInternalClient).adminAccount(ADMIN_ACCOUNT_ID);
    }

    @Test
    void requireAdmin_withNullAuthorization_shouldThrow401() {
        assertThatThrownBy(() -> service.requireAdmin(null))
                .isInstanceOf(BusinessException.class)
                .hasMessage("未登录或 Token 缺失")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));

        verifyNoInteractions(jwtTokenService, authInternalClient);
    }

    @Test
    void requireAdmin_withMissingPrefix_shouldThrow401() {
        assertThatThrownBy(() -> service.requireAdmin("InvalidPrefix token123"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("未登录或 Token 缺失")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));

        verifyNoInteractions(jwtTokenService, authInternalClient);
    }

    @Test
    void requireAdmin_withWrongPrefix_shouldThrow401() {
        assertThatThrownBy(() -> service.requireAdmin("Basic dG9rZW4="))
                .isInstanceOf(BusinessException.class)
                .hasMessage("未登录或 Token 缺失")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));

        verifyNoInteractions(jwtTokenService, authInternalClient);
    }

    @Test
    void requireAdmin_withEmptyTokenAfterBearerPrefix_shouldThrow401() {
        assertThatThrownBy(() -> service.requireAdmin("Bearer "))
                .isInstanceOf(BusinessException.class)
                .hasMessage("未登录或 Token 缺失")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));

        verifyNoInteractions(jwtTokenService, authInternalClient);
    }

    @Test
    void requireAdmin_withBearerWhitespaceOnly_shouldThrow401() {
        assertThatThrownBy(() -> service.requireAdmin("Bearer    "))
                .isInstanceOf(BusinessException.class)
                .hasMessage("未登录或 Token 缺失")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));

        verifyNoInteractions(jwtTokenService, authInternalClient);
    }

    @Test
    void requireAdmin_withLowercaseBearerPrefix_shouldThrow401() {
        assertThatThrownBy(() -> service.requireAdmin("bearer token123"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("未登录或 Token 缺失")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));

        verifyNoInteractions(jwtTokenService, authInternalClient);
    }

    @Test
    void requireAdmin_withValidTokenButAccountNotFound_shouldThrow401() {
        when(jwtTokenService.parseAdminToken(VALID_TOKEN_STRING)).thenReturn(ADMIN_TOKEN);
        when(authInternalClient.adminAccount(ADMIN_ACCOUNT_ID)).thenReturn(null);

        assertThatThrownBy(() -> service.requireAdmin(BEARER_VALID))
                .isInstanceOf(BusinessException.class)
                .hasMessage("管理员账号不存在")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));

        verify(jwtTokenService).parseAdminToken(VALID_TOKEN_STRING);
        verify(authInternalClient).adminAccount(ADMIN_ACCOUNT_ID);
    }

    @Test
    void requireAdmin_withValidTokenButAccountDisabled_shouldThrow403() {
        AuthInternalClient.AdminAccountSummary disabledAccount =
                new AuthInternalClient.AdminAccountSummary(ADMIN_ACCOUNT_ID, "admin", "管理员", "role-1", "超级管理员", false);

        when(jwtTokenService.parseAdminToken(VALID_TOKEN_STRING)).thenReturn(ADMIN_TOKEN);
        when(authInternalClient.adminAccount(ADMIN_ACCOUNT_ID)).thenReturn(disabledAccount);

        assertThatThrownBy(() -> service.requireAdmin(BEARER_VALID))
                .isInstanceOf(BusinessException.class)
                .hasMessage("管理员账号不可用")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));

        verify(jwtTokenService).parseAdminToken(VALID_TOKEN_STRING);
        verify(authInternalClient).adminAccount(ADMIN_ACCOUNT_ID);
    }

    @Test
    void requireAdmin_withEnabledNull_shouldThrow403() {
        AuthInternalClient.AdminAccountSummary accountWithNullEnabled =
                new AuthInternalClient.AdminAccountSummary(ADMIN_ACCOUNT_ID, "admin", "管理员", "role-1", "超级管理员", null);

        when(jwtTokenService.parseAdminToken(VALID_TOKEN_STRING)).thenReturn(ADMIN_TOKEN);
        when(authInternalClient.adminAccount(ADMIN_ACCOUNT_ID)).thenReturn(accountWithNullEnabled);

        assertThatThrownBy(() -> service.requireAdmin(BEARER_VALID))
                .isInstanceOf(BusinessException.class)
                .hasMessage("管理员账号不可用")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(403));

        verify(jwtTokenService).parseAdminToken(VALID_TOKEN_STRING);
        verify(authInternalClient).adminAccount(ADMIN_ACCOUNT_ID);
    }

    @Test
    void requireAdmin_whenJwtTokenServiceThrowsBusinessException_shouldPropagate() {
        BusinessException authException = new BusinessException(401, "Token 无效或已过期");
        when(jwtTokenService.parseAdminToken(VALID_TOKEN_STRING)).thenThrow(authException);

        assertThatThrownBy(() -> service.requireAdmin(BEARER_VALID))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Token 无效或已过期")
                .satisfies(ex -> assertThat(((BusinessException) ex).getCode()).isEqualTo(401));

        verify(jwtTokenService).parseAdminToken(VALID_TOKEN_STRING);
        verifyNoInteractions(authInternalClient);
    }
}
