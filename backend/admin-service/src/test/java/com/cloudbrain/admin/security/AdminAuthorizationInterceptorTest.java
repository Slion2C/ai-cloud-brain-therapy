package com.cloudbrain.admin.security;

import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminAuthorizationInterceptorTest {

    private final CurrentAdminService currentAdminService = mock(CurrentAdminService.class);
    private final AuthInternalClient authInternalClient = mock(AuthInternalClient.class);
    private final AdminAuthorizationInterceptor interceptor =
            new AdminAuthorizationInterceptor(currentAdminService, authInternalClient);

    @Test
    void loginIsPublicButAdministrativeEndpointsRequireAccessCheck() {
        HttpServletRequest login = request("/api/admin/login", "POST");
        assertDoesNotThrow(() -> interceptor.preHandle(login, mock(HttpServletResponse.class), new Object()));
        verify(currentAdminService, never()).requireAdmin(any());
        verify(authInternalClient, never()).canAccessAdminApi(any(), any(), any());

        HttpServletRequest asrConfig = request("/api/admin/asr-config", "GET");
        when(asrConfig.getHeader("Authorization")).thenReturn("Bearer token");
        when(currentAdminService.requireAdmin("Bearer token"))
                .thenReturn(new AuthInternalClient.AdminAccountSummary(7L, "ops", "运营", "OPS_ADMIN", "运营管理员", true));
        when(authInternalClient.canAccessAdminApi(7L, "GET", "/api/admin/asr-config")).thenReturn(false);

        assertThrows(BusinessException.class,
                () -> interceptor.preHandle(asrConfig, mock(HttpServletResponse.class), new Object()));
        verify(authInternalClient).canAccessAdminApi(7L, "GET", "/api/admin/asr-config");
    }

    @Test
    void deniedAccessUsesBusinessForbiddenException() {
        HttpServletRequest request = request("/api/admin/pharmacy/inventory/list", "GET");
        when(request.getHeader("Authorization")).thenReturn("Bearer token");
        when(currentAdminService.requireAdmin("Bearer token"))
                .thenReturn(new AuthInternalClient.AdminAccountSummary(8L, "audit", "审计", "AUDIT_ADMIN", "审计管理员", true));
        when(authInternalClient.canAccessAdminApi(8L, "GET", "/api/admin/pharmacy/inventory/list")).thenReturn(false);

        BusinessException exception = assertThrows(BusinessException.class,
                () -> interceptor.preHandle(request, mock(HttpServletResponse.class), new Object()));

        org.junit.jupiter.api.Assertions.assertEquals(403, exception.getCode());
        org.junit.jupiter.api.Assertions.assertEquals("当前角色无权访问该功能", exception.getMessage());
    }

    private HttpServletRequest request(String path, String method) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn(path);
        when(request.getMethod()).thenReturn(method);
        return request;
    }
}
