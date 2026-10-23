package com.cloudbrain.rbac.controller;

import com.cloudbrain.common.Result;
import com.cloudbrain.rbac.dto.RbacDtos;
import com.cloudbrain.rbac.service.RbacService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/admin/rbac")
public class InternalRbacController {

    private final RbacService rbacService;

    public InternalRbacController(RbacService rbacService) {
        this.rbacService = rbacService;
    }

    @PostMapping("/access-check")
    public Result<RbacDtos.AccessCheckResponse> accessCheck(@RequestBody RbacDtos.AccessCheckRequest request) {
        return Result.success(new RbacDtos.AccessCheckResponse(
                rbacService.canAccessAdminApi(request.accountId(), request.method(), request.path())));
    }

    @GetMapping("/roles")
    public Result<RbacDtos.RoleListResponse> roles(@RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) Boolean enabled) {
        return Result.success(rbacService.roles(keyword, enabled));
    }

    @PostMapping("/role/save")
    public Result<RbacDtos.RoleSaveResponse> saveRole(@RequestBody RbacDtos.RoleSaveRequest request) {
        return Result.success(rbacService.saveRole(request));
    }

    @PostMapping("/role/status")
    public Result<RbacDtos.RoleStatusResponse> updateRoleStatus(@RequestBody RbacDtos.RoleStatusRequest request) {
        return Result.success(rbacService.updateRoleStatus(request));
    }

    @GetMapping("/menus")
    public Result<RbacDtos.MenuListResponse> menus(@RequestParam(required = false) Boolean enabled,
                                                   @RequestParam(required = false) String appCode) {
        return Result.success(rbacService.menus(enabled, appCode));
    }

    @PostMapping("/menu/save")
    public Result<RbacDtos.MenuSaveResponse> saveMenu(@RequestBody RbacDtos.MenuSaveRequest request) {
        return Result.success(rbacService.saveMenu(request));
    }

    @PostMapping("/menu/status")
    public Result<RbacDtos.MenuStatusResponse> updateMenuStatus(@RequestBody RbacDtos.MenuStatusRequest request) {
        return Result.success(rbacService.updateMenuStatus(request));
    }

    @GetMapping("/permissions")
    public Result<RbacDtos.PermissionListResponse> permissions(@RequestParam(required = false) String keyword,
                                                               @RequestParam(required = false) Boolean enabled) {
        return Result.success(rbacService.permissions(keyword, enabled));
    }

    @PostMapping("/permission/save")
    public Result<RbacDtos.PermissionSaveResponse> savePermission(
            @RequestBody RbacDtos.PermissionSaveRequest request) {
        return Result.success(rbacService.savePermission(request));
    }

    @PostMapping("/permission/status")
    public Result<RbacDtos.PermissionStatusResponse> updatePermissionStatus(
            @RequestBody RbacDtos.PermissionStatusRequest request) {
        return Result.success(rbacService.updatePermissionStatus(request));
    }

    @PostMapping("/role/assign-menus")
    public Result<RbacDtos.RoleAssignMenusResponse> assignMenus(
            @RequestBody RbacDtos.RoleAssignMenusRequest request) {
        return Result.success(rbacService.assignMenus(request));
    }

    @PostMapping("/role/assign-permissions")
    public Result<RbacDtos.RoleAssignPermissionsResponse> assignPermissions(
            @RequestBody RbacDtos.RoleAssignPermissionsRequest request) {
        return Result.success(rbacService.assignPermissions(request));
    }

    @PostMapping("/account/assign-roles")
    public Result<RbacDtos.AccountAssignRolesResponse> assignAccountRoles(
            @RequestBody RbacDtos.AccountAssignRolesRequest request) {
        return Result.success(rbacService.assignAccountRoles(request));
    }
}
