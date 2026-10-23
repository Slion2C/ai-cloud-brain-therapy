package com.cloudbrain.admin.controller;

import com.cloudbrain.admin.service.AdminFacadeService;
import com.cloudbrain.admin.service.CurrentAdminService;
import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.client.AuthInternalClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/rbac")
public class AdminRbacController {

    private final CurrentAdminService currentAdminService;
    private final AdminFacadeService adminFacadeService;

    public AdminRbacController(CurrentAdminService currentAdminService,
                               AdminFacadeService adminFacadeService) {
        this.currentAdminService = currentAdminService;
        this.adminFacadeService = adminFacadeService;
    }

    @GetMapping("/roles")
    public Result<AuthInternalClient.RoleListResponse> roles(@RequestHeader("Authorization") String authorization,
                                                             @RequestParam(required = false) String keyword,
                                                             @RequestParam(required = false) Boolean enabled) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.rbacRoles(keyword, enabled));
    }

    @PostMapping("/role/save")
    public Result<AuthInternalClient.RoleSaveResponse> saveRole(
            @RequestHeader("Authorization") String authorization,
            @RequestBody AuthInternalClient.RoleSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.saveRbacRole(request));
    }

    @PostMapping("/role/status")
    public Result<AuthInternalClient.RoleStatusResponse> updateRoleStatus(
            @RequestHeader("Authorization") String authorization,
            @RequestBody AuthInternalClient.RoleStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.updateRbacRoleStatus(request));
    }

    @GetMapping("/menus")
    public Result<AuthInternalClient.MenuListResponse> menus(@RequestHeader("Authorization") String authorization,
                                                             @RequestParam(required = false) Boolean enabled,
                                                             @RequestParam(required = false) String appCode) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.rbacMenus(enabled, appCode));
    }

    @PostMapping("/menu/save")
    public Result<AuthInternalClient.MenuSaveResponse> saveMenu(
            @RequestHeader("Authorization") String authorization,
            @RequestBody AuthInternalClient.MenuSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.saveRbacMenu(request));
    }

    @PostMapping("/menu/status")
    public Result<AuthInternalClient.MenuStatusResponse> updateMenuStatus(
            @RequestHeader("Authorization") String authorization,
            @RequestBody AuthInternalClient.MenuStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.updateRbacMenuStatus(request));
    }

    @GetMapping("/permissions")
    public Result<AuthInternalClient.PermissionListResponse> permissions(
            @RequestHeader("Authorization") String authorization,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean enabled) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.rbacPermissions(keyword, enabled));
    }

    @PostMapping("/permission/save")
    public Result<AuthInternalClient.PermissionSaveResponse> savePermission(
            @RequestHeader("Authorization") String authorization,
            @RequestBody AuthInternalClient.PermissionSaveRequest request) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.saveRbacPermission(request));
    }

    @PostMapping("/permission/status")
    public Result<AuthInternalClient.PermissionStatusResponse> updatePermissionStatus(
            @RequestHeader("Authorization") String authorization,
            @RequestBody AuthInternalClient.PermissionStatusRequest request) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.updateRbacPermissionStatus(request));
    }

    @PostMapping("/role/assign-menus")
    public Result<AuthInternalClient.RoleAssignMenusResponse> assignMenus(
            @RequestHeader("Authorization") String authorization,
            @RequestBody AuthInternalClient.RoleAssignMenusRequest request) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.assignRbacMenus(request));
    }

    @PostMapping("/role/assign-permissions")
    public Result<AuthInternalClient.RoleAssignPermissionsResponse> assignPermissions(
            @RequestHeader("Authorization") String authorization,
            @RequestBody AuthInternalClient.RoleAssignPermissionsRequest request) {
        requireAdmin(authorization);
        return Result.success(adminFacadeService.assignRbacPermissions(request));
    }

    @PostMapping("/account/assign-roles")
    public Result<AuthInternalClient.AccountAssignRolesResponse> assignAccountRoles(
            @RequestHeader("Authorization") String authorization,
            @RequestBody AuthInternalClient.AccountAssignRolesRequest request) {
        AuthInternalClient.AdminAccountSummary current = currentAdminService.requireAdmin(authorization);
        if (!"SUPER_ADMIN".equalsIgnoreCase(current.roleId())) {
            throw new com.cloudbrain.common.BusinessException(403, "只有超级管理员可以分配管理员角色");
        }
        return Result.success(adminFacadeService.assignRbacAccountRoles(request));
    }

    private void requireAdmin(String authorization) {
        currentAdminService.requireAdmin(authorization);
    }
}
