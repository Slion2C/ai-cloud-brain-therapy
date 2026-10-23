package com.cloudbrain.common.internal.client;

import com.cloudbrain.common.Result;
import com.cloudbrain.common.internal.InternalRestClientFactory;
import com.cloudbrain.common.internal.InternalServiceEndpointsProperties;
import org.springframework.core.ParameterizedTypeReference;

import java.time.LocalDateTime;
import java.util.List;

public class AuthInternalClient extends AbstractInternalClient {

    public AuthInternalClient(InternalRestClientFactory restClientFactory,
                              InternalServiceEndpointsProperties endpoints) {
        super(restClientFactory, endpoints.baseUrl("auth-service"));
    }

    public PatientSummary patient(Long patientId) {
        return get("/internal/auth/patients/" + patientId, new ParameterizedTypeReference<Result<PatientSummary>>() {});
    }

    public DoctorAccountSummary doctorAccount(Long doctorAccountId) {
        return get("/internal/auth/doctor-accounts/" + doctorAccountId,
                new ParameterizedTypeReference<Result<DoctorAccountSummary>>() {});
    }

    public AdminAccountSummary adminAccount(Long adminAccountId) {
        return get("/internal/auth/admin-accounts/" + adminAccountId,
                new ParameterizedTypeReference<Result<AdminAccountSummary>>() {});
    }

    public boolean canAccessAdminApi(Long accountId, String method, String path) {
        AccessCheckResponse response = post("/internal/admin/rbac/access-check",
                new AccessCheckRequest(accountId, method, path),
                new ParameterizedTypeReference<Result<AccessCheckResponse>>() {});
        return response != null && response.allowed();
    }

    public List<PatientSummary> adminPatients() {
        return get("/internal/admin/patients", new ParameterizedTypeReference<Result<List<PatientSummary>>>() {});
    }

    public PatientSummary adminSavePatient(PatientSaveRequest request) {
        return post("/internal/admin/patients/save", request,
                new ParameterizedTypeReference<Result<PatientSummary>>() {});
    }

    public PatientSummary adminUpdatePatientStatus(PatientStatusRequest request) {
        return post("/internal/admin/patients/status", request,
                new ParameterizedTypeReference<Result<PatientSummary>>() {});
    }

    public List<DoctorAccountSummary> adminDoctorAccounts() {
        return get("/internal/admin/doctor-accounts",
                new ParameterizedTypeReference<Result<List<DoctorAccountSummary>>>() {});
    }

    public List<StudentAccountSummary> adminStudentAccounts() {
        return get("/internal/admin/student-accounts",
                new ParameterizedTypeReference<Result<List<StudentAccountSummary>>>() {});
    }

    public DoctorAccountSummary adminSaveDoctorAccount(DoctorAccountSaveRequest request) {
        return post("/internal/admin/doctor-accounts/save", request,
                new ParameterizedTypeReference<Result<DoctorAccountSummary>>() {});
    }

    public DoctorAccountSummary adminUpdateDoctorAccountStatus(DoctorAccountStatusRequest request) {
        return post("/internal/admin/doctor-accounts/status", request,
                new ParameterizedTypeReference<Result<DoctorAccountSummary>>() {});
    }

    public List<AdminAccountSummary> adminAccounts() {
        return get("/internal/admin/admin-accounts",
                new ParameterizedTypeReference<Result<List<AdminAccountSummary>>>() {});
    }

    public AdminAccountSummary adminSaveAccount(AdminAccountSaveRequest request) {
        return post("/internal/admin/admin-accounts/save", request,
                new ParameterizedTypeReference<Result<AdminAccountSummary>>() {});
    }

    public AdminAccountSummary adminUpdateAccountStatus(AdminAccountStatusRequest request) {
        return post("/internal/admin/admin-accounts/status", request,
                new ParameterizedTypeReference<Result<AdminAccountSummary>>() {});
    }

    public RoleListResponse rbacRoles(String keyword, Boolean enabled) {
        String query = query(
                param("keyword", keyword),
                param("enabled", enabled)
        );
        return get("/internal/admin/rbac/roles" + query,
                new ParameterizedTypeReference<Result<RoleListResponse>>() {});
    }

    public RoleSaveResponse rbacSaveRole(RoleSaveRequest request) {
        return post("/internal/admin/rbac/role/save", request,
                new ParameterizedTypeReference<Result<RoleSaveResponse>>() {});
    }

    public RoleStatusResponse rbacUpdateRoleStatus(RoleStatusRequest request) {
        return post("/internal/admin/rbac/role/status", request,
                new ParameterizedTypeReference<Result<RoleStatusResponse>>() {});
    }

    public MenuListResponse rbacMenus(Boolean enabled, String appCode) {
        String query = query(
                param("enabled", enabled),
                param("appCode", appCode)
        );
        return get("/internal/admin/rbac/menus" + query,
                new ParameterizedTypeReference<Result<MenuListResponse>>() {});
    }

    public MenuSaveResponse rbacSaveMenu(MenuSaveRequest request) {
        return post("/internal/admin/rbac/menu/save", request,
                new ParameterizedTypeReference<Result<MenuSaveResponse>>() {});
    }

    public MenuStatusResponse rbacUpdateMenuStatus(MenuStatusRequest request) {
        return post("/internal/admin/rbac/menu/status", request,
                new ParameterizedTypeReference<Result<MenuStatusResponse>>() {});
    }

    public PermissionListResponse rbacPermissions(String keyword, Boolean enabled) {
        String query = query(
                param("keyword", keyword),
                param("enabled", enabled)
        );
        return get("/internal/admin/rbac/permissions" + query,
                new ParameterizedTypeReference<Result<PermissionListResponse>>() {});
    }

    public PermissionSaveResponse rbacSavePermission(PermissionSaveRequest request) {
        return post("/internal/admin/rbac/permission/save", request,
                new ParameterizedTypeReference<Result<PermissionSaveResponse>>() {});
    }

    public PermissionStatusResponse rbacUpdatePermissionStatus(PermissionStatusRequest request) {
        return post("/internal/admin/rbac/permission/status", request,
                new ParameterizedTypeReference<Result<PermissionStatusResponse>>() {});
    }

    public RoleAssignMenusResponse rbacAssignMenus(RoleAssignMenusRequest request) {
        return post("/internal/admin/rbac/role/assign-menus", request,
                new ParameterizedTypeReference<Result<RoleAssignMenusResponse>>() {});
    }

    public RoleAssignPermissionsResponse rbacAssignPermissions(RoleAssignPermissionsRequest request) {
        return post("/internal/admin/rbac/role/assign-permissions", request,
                new ParameterizedTypeReference<Result<RoleAssignPermissionsResponse>>() {});
    }

    public AccountAssignRolesResponse rbacAssignAccountRoles(AccountAssignRolesRequest request) {
        return post("/internal/admin/rbac/account/assign-roles", request,
                new ParameterizedTypeReference<Result<AccountAssignRolesResponse>>() {});
    }

    public record PatientSummary(Long patientId, String username, String name, Integer age, String gender,
                                 String phone, String allergyHistory, String pastHistory, String currentMedication,
                                 Boolean enabled, boolean profileCompleted, boolean passwordLoginEnabled) {
        public PatientSummary(Long patientId, String username, String name, Integer age, String gender,
                              String phone, String allergyHistory, String pastHistory,
                              String currentMedication, Boolean enabled, boolean profileCompleted) {
            this(patientId, username, name, age, gender, phone, allergyHistory, pastHistory,
                    currentMedication, enabled, profileCompleted, true);
        }
        public PatientSummary(Long patientId, String username, String name, Integer age, String gender,
                              String phone, String allergyHistory, String pastHistory,
                              String currentMedication, Boolean enabled) {
            this(patientId, username, name, age, gender, phone, allergyHistory, pastHistory,
                    currentMedication, enabled, true);
        }
    }

    public record DoctorAccountSummary(Long doctorAccountId, String username, String name, String roleId,
                                       String roleName, String departmentName, String title, Long linkedDoctorId,
                                       Boolean enabled) {
    }

    public record StudentAccountSummary(Long doctorAccountId, String username, Boolean enabled,
                                        java.time.LocalDateTime createdAt, Long trainingInviteId, String inviteLabel,
                                        Integer startedCount, Integer submittedCount) {
    }

    public record AdminAccountSummary(Long adminAccountId, String username, String name, String roleId,
                                      String roleName, String phone, Boolean enabled) {
        public AdminAccountSummary(Long adminAccountId, String username, String name, String roleId,
                                   String roleName, Boolean enabled) {
            this(adminAccountId, username, name, roleId, roleName, null, enabled);
        }
    }

    public record AdminAccountSaveRequest(Long adminAccountId, String username, String password, String name,
                                          String roleCode, String phone) {
    }

    public record AdminAccountStatusRequest(Long adminAccountId, Boolean enabled) {
    }

    public record AccessCheckRequest(Long accountId, String method, String path) {
    }

    public record AccessCheckResponse(boolean allowed) {
    }

    public record PatientSaveRequest(Long patientId, String username, String password, String name, String phone,
                                     Integer age, String gender, String allergyHistory, String pastHistory,
                                     String currentMedication) {
    }

    public record PatientStatusRequest(Long patientId, Boolean enabled) {
    }

    public record DoctorAccountSaveRequest(Long doctorAccountId, String username, String password, String name,
                                           String roleId, String roleName, String departmentName, String title,
                                           Long linkedDoctorId) {
    }

    public record DoctorAccountStatusRequest(Long doctorAccountId, Boolean enabled) {
    }

    public record RoleListResponse(List<RoleResponse> items) {
    }

    public record RoleResponse(Long roleId, String roleCode, String roleName, Boolean enabled,
                               List<String> menus, List<String> permissions, LocalDateTime updatedAt) {
    }

    public record RoleSaveRequest(Long roleId, String roleCode, String roleName, Boolean enabled, String remark) {
    }

    public record RoleSaveResponse(Long roleId, String roleCode, String roleName, Boolean enabled,
                                   LocalDateTime updatedAt) {
    }

    public record RoleStatusRequest(Long roleId, Boolean enabled, String remark) {
    }

    public record RoleStatusResponse(Long roleId, Boolean enabled, LocalDateTime updatedAt) {
    }

    public record MenuListResponse(List<MenuResponse> items) {
    }

    public record MenuResponse(Long menuId, Long parentId, String menuCode, String menuName, String path,
                               String component, String icon, Integer sortOrder, Boolean enabled,
                               List<MenuResponse> children) {
    }

    public record MenuSaveRequest(Long menuId, Long parentId, String menuCode, String menuName, String path,
                                  String component, String icon, String appCode, Integer sortOrder, Boolean enabled) {
    }

    public record MenuSaveResponse(Long menuId, String menuCode, String menuName, Boolean enabled,
                                   LocalDateTime updatedAt) {
    }

    public record MenuStatusRequest(Long menuId, Boolean enabled, String remark) {
    }

    public record MenuStatusResponse(Long menuId, Boolean enabled, LocalDateTime updatedAt) {
    }

    public record PermissionListResponse(List<PermissionResponse> items) {
    }

    public record PermissionResponse(Long permissionId, String permissionCode, String permissionName,
                                     String apiPattern, String method, Boolean enabled) {
    }

    public record PermissionSaveRequest(Long permissionId, String permissionCode, String permissionName,
                                        String apiPattern, String method, Boolean enabled, String remark) {
    }

    public record PermissionSaveResponse(Long permissionId, String permissionCode, String permissionName,
                                         Boolean enabled, LocalDateTime updatedAt) {
    }

    public record PermissionStatusRequest(Long permissionId, Boolean enabled, String remark) {
    }

    public record PermissionStatusResponse(Long permissionId, Boolean enabled, LocalDateTime updatedAt) {
    }

    public record RoleAssignMenusRequest(Long roleId, List<Long> menuIds) {
    }

    public record RoleAssignMenusResponse(Long roleId, List<Long> menuIds, LocalDateTime updatedAt) {
    }

    public record RoleAssignPermissionsRequest(Long roleId, List<Long> permissionIds) {
    }

    public record RoleAssignPermissionsResponse(Long roleId, List<Long> permissionIds, LocalDateTime updatedAt) {
    }

    public record AccountAssignRolesRequest(String accountType, Long accountId, List<Long> roleIds) {
    }

    public record AccountAssignRolesResponse(String accountType, Long accountId, List<Long> roleIds,
                                             LocalDateTime updatedAt) {
    }

    private String query(String... parts) {
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isBlank()) {
                continue;
            }
            builder.append(builder.isEmpty() ? '?' : '&').append(part);
        }
        return builder.toString();
    }

    private String param(String name, Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString();
        if (text.isBlank()) {
            return null;
        }
        return name + "=" + encode(text);
    }
}
