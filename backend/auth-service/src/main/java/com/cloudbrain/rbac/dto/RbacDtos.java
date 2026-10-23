package com.cloudbrain.rbac.dto;

import java.time.LocalDateTime;
import java.util.List;

public final class RbacDtos {

    private RbacDtos() {
    }

    public record AccessCheckRequest(Long accountId, String method, String path) {
    }

    public record AccessCheckResponse(boolean allowed) {
    }

    public record RoleListResponse(List<RoleResponse> items) {
    }

    public record RoleResponse(Long roleId,
                               String roleCode,
                               String roleName,
                               Boolean enabled,
                               List<String> menus,
                               List<String> permissions,
                               LocalDateTime updatedAt) {
    }

    public record RoleSaveRequest(Long roleId,
                                  String roleCode,
                                  String roleName,
                                  Boolean enabled,
                                  String remark) {
    }

    public record RoleSaveResponse(Long roleId,
                                   String roleCode,
                                   String roleName,
                                   Boolean enabled,
                                   LocalDateTime updatedAt) {
    }

    public record RoleStatusRequest(Long roleId,
                                    Boolean enabled,
                                    String remark) {
    }

    public record RoleStatusResponse(Long roleId,
                                     Boolean enabled,
                                     LocalDateTime updatedAt) {
    }

    public record MenuListResponse(List<MenuResponse> items) {
    }

    public record MenuResponse(Long menuId,
                               Long parentId,
                               String menuCode,
                               String menuName,
                               String path,
                               String component,
                               String icon,
                               Integer sortOrder,
                               Boolean enabled,
                               List<MenuResponse> children) {
    }

    public record MenuSaveRequest(Long menuId,
                                  Long parentId,
                                  String menuCode,
                                  String menuName,
                                  String path,
                                  String component,
                                  String icon,
                                  String appCode,
                                  Integer sortOrder,
                                  Boolean enabled) {
    }

    public record MenuSaveResponse(Long menuId,
                                   String menuCode,
                                   String menuName,
                                   Boolean enabled,
                                   LocalDateTime updatedAt) {
    }

    public record MenuStatusRequest(Long menuId,
                                    Boolean enabled,
                                    String remark) {
    }

    public record MenuStatusResponse(Long menuId,
                                     Boolean enabled,
                                     LocalDateTime updatedAt) {
    }

    public record PermissionListResponse(List<PermissionResponse> items) {
    }

    public record PermissionResponse(Long permissionId,
                                     String permissionCode,
                                     String permissionName,
                                     String apiPattern,
                                     String method,
                                     Boolean enabled) {
    }

    public record PermissionSaveRequest(Long permissionId,
                                        String permissionCode,
                                        String permissionName,
                                        String apiPattern,
                                        String method,
                                        Boolean enabled,
                                        String remark) {
    }

    public record PermissionSaveResponse(Long permissionId,
                                         String permissionCode,
                                         String permissionName,
                                         Boolean enabled,
                                         LocalDateTime updatedAt) {
    }

    public record PermissionStatusRequest(Long permissionId,
                                          Boolean enabled,
                                          String remark) {
    }

    public record PermissionStatusResponse(Long permissionId,
                                           Boolean enabled,
                                           LocalDateTime updatedAt) {
    }

    public record RoleAssignMenusRequest(Long roleId,
                                         List<Long> menuIds) {
    }

    public record RoleAssignMenusResponse(Long roleId,
                                          List<Long> menuIds,
                                          LocalDateTime updatedAt) {
    }

    public record RoleAssignPermissionsRequest(Long roleId,
                                               List<Long> permissionIds) {
    }

    public record RoleAssignPermissionsResponse(Long roleId,
                                                List<Long> permissionIds,
                                                LocalDateTime updatedAt) {
    }

    public record AccountAssignRolesRequest(String accountType,
                                            Long accountId,
                                            List<Long> roleIds) {
    }

    public record AccountAssignRolesResponse(String accountType,
                                             Long accountId,
                                             List<Long> roleIds,
                                             LocalDateTime updatedAt) {
    }

    public record LoginUserInfo(Long accountId,
                                String username,
                                String displayName,
                                String roleId,
                                List<String> roleCodes,
                                List<String> permissions,
                                List<MenuResponse> menus) {
    }
}
