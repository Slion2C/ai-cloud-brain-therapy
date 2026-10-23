package com.cloudbrain.admin.security;

import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AdminAuthorizationInterceptor implements HandlerInterceptor {

    private static final String ADMIN_PREFIX = "/api/admin/";

    private final CurrentAdminService currentAdminService;
    private final AuthInternalClient authInternalClient;

    public AdminAuthorizationInterceptor(CurrentAdminService currentAdminService,
                                         AuthInternalClient authInternalClient) {
        this.currentAdminService = currentAdminService;
        this.authInternalClient = authInternalClient;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String path = request.getRequestURI();
        if (path == null || !path.startsWith(ADMIN_PREFIX)
                || "/api/admin/login".equals(path)) {
            return true;
        }
        var account = currentAdminService.requireAdmin(request.getHeader("Authorization"));
        if (!authInternalClient.canAccessAdminApi(account.adminAccountId(), request.getMethod(), path)) {
            throw new BusinessException(403, "当前角色无权访问该功能");
        }
        request.setAttribute(CurrentAdminService.CURRENT_ADMIN_ATTRIBUTE, account);
        return true;
    }
}
