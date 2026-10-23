package com.cloudbrain.rbac.service;

import com.cloudbrain.admin.domain.AdminAccount;
import com.cloudbrain.admin.repository.AdminAccountRepository;
import com.cloudbrain.common.BusinessException;
import com.cloudbrain.doctor.repository.DoctorAccountRepository;
import com.cloudbrain.patient.repository.PatientRepository;
import com.cloudbrain.rbac.domain.RbacAccountRole;
import com.cloudbrain.rbac.domain.RbacMenu;
import com.cloudbrain.rbac.domain.RbacPermission;
import com.cloudbrain.rbac.domain.RbacRole;
import com.cloudbrain.rbac.domain.RbacRoleMenu;
import com.cloudbrain.rbac.domain.RbacRolePermission;
import com.cloudbrain.rbac.dto.RbacDtos;
import com.cloudbrain.rbac.repository.RbacAccountRoleRepository;
import com.cloudbrain.rbac.repository.RbacMenuRepository;
import com.cloudbrain.rbac.repository.RbacPermissionRepository;
import com.cloudbrain.rbac.repository.RbacRoleMenuRepository;
import com.cloudbrain.rbac.repository.RbacRolePermissionRepository;
import com.cloudbrain.rbac.repository.RbacRoleRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.AntPathMatcher;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RbacService {

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private static final String ACCOUNT_PATIENT = "PATIENT";
    private static final String ACCOUNT_DOCTOR = "DOCTOR";
    private static final String ACCOUNT_ADMIN = "ADMIN";

    private final RbacRoleRepository roleRepository;
    private final RbacMenuRepository menuRepository;
    private final RbacPermissionRepository permissionRepository;
    private final RbacRoleMenuRepository roleMenuRepository;
    private final RbacRolePermissionRepository rolePermissionRepository;
    private final RbacAccountRoleRepository accountRoleRepository;
    private final PatientRepository patientRepository;
    private final DoctorAccountRepository doctorAccountRepository;
    private final AdminAccountRepository adminAccountRepository;

    public RbacService(RbacRoleRepository roleRepository,
                       RbacMenuRepository menuRepository,
                       RbacPermissionRepository permissionRepository,
                       RbacRoleMenuRepository roleMenuRepository,
                       RbacRolePermissionRepository rolePermissionRepository,
                       RbacAccountRoleRepository accountRoleRepository,
                       PatientRepository patientRepository,
                       DoctorAccountRepository doctorAccountRepository,
                       AdminAccountRepository adminAccountRepository) {
        this.roleRepository = roleRepository;
        this.menuRepository = menuRepository;
        this.permissionRepository = permissionRepository;
        this.roleMenuRepository = roleMenuRepository;
        this.rolePermissionRepository = rolePermissionRepository;
        this.accountRoleRepository = accountRoleRepository;
        this.patientRepository = patientRepository;
        this.doctorAccountRepository = doctorAccountRepository;
        this.adminAccountRepository = adminAccountRepository;
    }

    @Transactional(readOnly = true)
    public RbacDtos.RoleListResponse roles(String keyword, Boolean enabled) {
        String normalizedKeyword = normalize(keyword);
        List<RbacRole> roles = roleRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .filter(role -> enabled == null || enabled.equals(role.getEnabled()))
                .filter(role -> normalizedKeyword == null
                        || contains(role.getRoleCode(), normalizedKeyword)
                        || contains(role.getRoleName(), normalizedKeyword))
                .toList();
        List<Long> roleIds = roles.stream().map(RbacRole::getId).toList();
        Map<Long, List<String>> menusByRole = menuCodesByRole(roleIds);
        Map<Long, List<String>> permissionsByRole = permissionCodesByRole(roleIds);
        return new RbacDtos.RoleListResponse(roles.stream()
                .map(role -> new RbacDtos.RoleResponse(role.getId(), role.getRoleCode(), role.getRoleName(),
                        role.getEnabled(), menusByRole.getOrDefault(role.getId(), List.of()),
                        permissionsByRole.getOrDefault(role.getId(), List.of()), role.getUpdatedAt()))
                .toList());
    }

    @Transactional
    public RbacDtos.RoleSaveResponse saveRole(RbacDtos.RoleSaveRequest request) {
        String roleCode = normalizeRequired(request.roleCode(), "角色编码不能为空");
        String roleName = normalizeRequired(request.roleName(), "角色名称不能为空");
        RbacRole role;
        if (request.roleId() == null) {
            roleRepository.findByRoleCode(roleCode).ifPresent(existing -> {
                throw new BusinessException(400, "角色编码已存在");
            });
            role = new RbacRole(roleCode, roleName, request.enabled(), normalize(request.remark()));
        } else {
            role = role(request.roleId());
            roleRepository.findByRoleCode(roleCode)
                    .filter(existing -> !existing.getId().equals(request.roleId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "角色编码已存在");
                    });
            role.update(roleCode, roleName, request.enabled(), normalize(request.remark()));
        }
        RbacRole saved = roleRepository.save(role);
        return new RbacDtos.RoleSaveResponse(saved.getId(), saved.getRoleCode(), saved.getRoleName(),
                saved.getEnabled(), saved.getUpdatedAt());
    }

    @Transactional
    public RbacDtos.RoleStatusResponse updateRoleStatus(RbacDtos.RoleStatusRequest request) {
        RbacRole role = role(requiredId(request.roleId(), "角色 ID 不能为空"));
        role.setEnabled(requiredBoolean(request.enabled(), "启用状态不能为空"));
        RbacRole saved = roleRepository.save(role);
        return new RbacDtos.RoleStatusResponse(saved.getId(), saved.getEnabled(), saved.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public RbacDtos.MenuListResponse menus(Boolean enabled, String appCode) {
        String normalizedAppCode = normalizeUpper(appCode);
        List<RbacMenu> menus = menuRepository.findAll(Sort.by(Sort.Direction.ASC, "sortOrder")).stream()
                .filter(menu -> enabled == null || enabled.equals(menu.getEnabled()))
                .filter(menu -> normalizedAppCode == null || normalizedAppCode.equals(menu.getAppCode()))
                .toList();
        return new RbacDtos.MenuListResponse(buildMenuTree(menus));
    }

    @Transactional
    public RbacDtos.MenuSaveResponse saveMenu(RbacDtos.MenuSaveRequest request) {
        String menuCode = normalizeRequired(request.menuCode(), "菜单编码不能为空");
        String menuName = normalizeRequired(request.menuName(), "菜单名称不能为空");
        String appCode = normalizeRequiredUpper(request.appCode(), "应用编码不能为空");
        RbacMenu menu;
        if (request.menuId() == null) {
            menuRepository.findByMenuCodeAndAppCode(menuCode, appCode).ifPresent(existing -> {
                throw new BusinessException(400, "菜单编码已存在");
            });
            menu = new RbacMenu(request.parentId(), menuCode, menuName, normalize(request.path()),
                    normalize(request.component()), normalize(request.icon()), appCode, request.sortOrder(),
                    request.enabled());
        } else {
            menu = menu(requiredId(request.menuId(), "菜单 ID 不能为空"));
            menuRepository.findByMenuCodeAndAppCode(menuCode, appCode)
                    .filter(existing -> !existing.getId().equals(request.menuId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "菜单编码已存在");
                    });
            menu.update(request.parentId(), menuCode, menuName, normalize(request.path()), normalize(request.component()),
                    normalize(request.icon()), appCode, request.sortOrder(), request.enabled());
        }
        RbacMenu saved = menuRepository.save(menu);
        return new RbacDtos.MenuSaveResponse(saved.getId(), saved.getMenuCode(), saved.getMenuName(),
                saved.getEnabled(), saved.getUpdatedAt());
    }

    @Transactional
    public RbacDtos.MenuStatusResponse updateMenuStatus(RbacDtos.MenuStatusRequest request) {
        RbacMenu menu = menu(requiredId(request.menuId(), "菜单 ID 不能为空"));
        menu.setEnabled(requiredBoolean(request.enabled(), "启用状态不能为空"));
        RbacMenu saved = menuRepository.save(menu);
        return new RbacDtos.MenuStatusResponse(saved.getId(), saved.getEnabled(), saved.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public RbacDtos.PermissionListResponse permissions(String keyword, Boolean enabled) {
        String normalizedKeyword = normalize(keyword);
        return new RbacDtos.PermissionListResponse(permissionRepository.findAll(Sort.by(Sort.Direction.ASC, "id"))
                .stream()
                .filter(permission -> enabled == null || enabled.equals(permission.getEnabled()))
                .filter(permission -> normalizedKeyword == null
                        || contains(permission.getPermissionCode(), normalizedKeyword)
                        || contains(permission.getPermissionName(), normalizedKeyword)
                        || contains(permission.getApiPattern(), normalizedKeyword))
                .map(this::permissionResponse)
                .toList());
    }

    @Transactional
    public RbacDtos.PermissionSaveResponse savePermission(RbacDtos.PermissionSaveRequest request) {
        String permissionCode = normalizeRequired(request.permissionCode(), "权限编码不能为空");
        String permissionName = normalizeRequired(request.permissionName(), "权限名称不能为空");
        String apiPattern = normalizeRequired(request.apiPattern(), "API 匹配不能为空");
        String method = normalizeRequiredUpper(request.method(), "请求方法不能为空");
        RbacPermission permission;
        if (request.permissionId() == null) {
            permissionRepository.findByPermissionCode(permissionCode).ifPresent(existing -> {
                throw new BusinessException(400, "权限编码已存在");
            });
            permission = new RbacPermission(permissionCode, permissionName, apiPattern, method, request.enabled(),
                    normalize(request.remark()));
        } else {
            permission = permission(requiredId(request.permissionId(), "权限 ID 不能为空"));
            permissionRepository.findByPermissionCode(permissionCode)
                    .filter(existing -> !existing.getId().equals(request.permissionId()))
                    .ifPresent(existing -> {
                        throw new BusinessException(400, "权限编码已存在");
                    });
            permission.update(permissionCode, permissionName, apiPattern, method, request.enabled(),
                    normalize(request.remark()));
        }
        RbacPermission saved = permissionRepository.save(permission);
        return new RbacDtos.PermissionSaveResponse(saved.getId(), saved.getPermissionCode(),
                saved.getPermissionName(), saved.getEnabled(), saved.getUpdatedAt());
    }

    @Transactional
    public RbacDtos.PermissionStatusResponse updatePermissionStatus(RbacDtos.PermissionStatusRequest request) {
        RbacPermission permission = permission(requiredId(request.permissionId(), "权限 ID 不能为空"));
        permission.setEnabled(requiredBoolean(request.enabled(), "启用状态不能为空"));
        RbacPermission saved = permissionRepository.save(permission);
        return new RbacDtos.PermissionStatusResponse(saved.getId(), saved.getEnabled(), saved.getUpdatedAt());
    }

    @Transactional
    public RbacDtos.RoleAssignMenusResponse assignMenus(RbacDtos.RoleAssignMenusRequest request) {
        Long roleId = requiredId(request.roleId(), "角色 ID 不能为空");
        role(roleId);
        List<Long> menuIds = distinctIds(request.menuIds());
        ensureMenuIds(menuIds);
        roleMenuRepository.deleteByRoleId(roleId);
        roleMenuRepository.saveAll(menuIds.stream().map(menuId -> new RbacRoleMenu(roleId, menuId)).toList());
        return new RbacDtos.RoleAssignMenusResponse(roleId, menuIds, LocalDateTime.now());
    }

    @Transactional
    public RbacDtos.RoleAssignPermissionsResponse assignPermissions(RbacDtos.RoleAssignPermissionsRequest request) {
        Long roleId = requiredId(request.roleId(), "角色 ID 不能为空");
        role(roleId);
        List<Long> permissionIds = distinctIds(request.permissionIds());
        ensurePermissionIds(permissionIds);
        rolePermissionRepository.deleteByRoleId(roleId);
        rolePermissionRepository.saveAll(permissionIds.stream()
                .map(permissionId -> new RbacRolePermission(roleId, permissionId))
                .toList());
        return new RbacDtos.RoleAssignPermissionsResponse(roleId, permissionIds, LocalDateTime.now());
    }

    @Transactional
    public RbacDtos.AccountAssignRolesResponse assignAccountRoles(RbacDtos.AccountAssignRolesRequest request) {
        String accountType = normalizeRequiredUpper(request.accountType(), "账号类型不能为空");
        if (!Set.of(ACCOUNT_PATIENT, ACCOUNT_DOCTOR, ACCOUNT_ADMIN).contains(accountType)) {
            throw new BusinessException(400, "账号类型不合法");
        }
        Long accountId = requiredId(request.accountId(), "账号 ID 不能为空");
        ensureAccountExists(accountType, accountId);
        List<Long> roleIds = distinctIds(request.roleIds());
        ensureRoleIds(roleIds);
        if (ACCOUNT_ADMIN.equals(accountType)) {
            AdminAccount account = adminAccountRepository.findById(accountId).orElseThrow();
            if ("admin".equalsIgnoreCase(account.getUsername())
                    && roleRepository.findByIdIn(roleIds).stream()
                    .noneMatch(role -> "SUPER_ADMIN".equals(role.getRoleCode()))) {
                throw new BusinessException(403, "默认超级管理员角色不可移除");
            }
        }
        accountRoleRepository.deleteByAccountTypeAndAccountId(accountType, accountId);
        accountRoleRepository.saveAll(roleIds.stream()
                .map(roleId -> new RbacAccountRole(accountType, accountId, roleId))
                .toList());
        if (ACCOUNT_ADMIN.equals(accountType)) {
            syncAdminAccountPrimaryRole(accountId, roleIds);
        }
        return new RbacDtos.AccountAssignRolesResponse(accountType, accountId, roleIds, LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public RbacDtos.LoginUserInfo loginUserInfo(String accountType, Long accountId, String username,
                                                String displayName, String roleId) {
        String normalizedAccountType = normalizeRequiredUpper(accountType, "账号类型不能为空");
        List<RbacRole> roles = enabledRolesForAccount(normalizedAccountType, accountId);
        List<String> roleCodes = roles.stream().map(RbacRole::getRoleCode).distinct().toList();
        List<String> permissions = enabledPermissions(roles.stream().map(RbacRole::getId).toList()).stream()
                .map(RbacPermission::getPermissionCode)
                .distinct()
                .toList();
        List<RbacDtos.MenuResponse> menus = buildMenuTree(enabledMenus(roles.stream().map(RbacRole::getId).toList()));
        String effectiveRoleId = ACCOUNT_ADMIN.equals(normalizedAccountType) && !roleCodes.isEmpty()
                ? roleCodes.get(0)
                : roleId;
        return new RbacDtos.LoginUserInfo(accountId, username, displayName, effectiveRoleId,
                roleCodes, permissions, menus);
    }

    @Transactional(readOnly = true)
    public boolean canAccessAdminApi(Long accountId, String method, String path) {
        if (accountId == null || method == null || path == null || !path.startsWith("/api/admin/")) {
            return false;
        }
        AdminAccount account = adminAccountRepository.findById(accountId).orElse(null);
        if (account == null || !Boolean.TRUE.equals(account.getEnabled())) {
            return false;
        }
        List<RbacRole> roles = enabledRolesForAccount(ACCOUNT_ADMIN, accountId);
        List<RbacPermission> permissions = enabledPermissions(roles.stream().map(RbacRole::getId).toList());
        return permissions.stream().anyMatch(permission ->
                ("*".equals(permission.getMethod()) || method.equalsIgnoreCase(permission.getMethod()))
                        && matchesApiPattern(permission.getApiPattern(), path));
    }

    @Transactional
    public void replaceAdminRole(Long accountId, String roleCode) {
        RbacRole role = roleRepository.findByRoleCode(normalizeRequiredUpper(roleCode, "管理员角色不能为空"))
                .filter(item -> Boolean.TRUE.equals(item.getEnabled()))
                .orElseThrow(() -> new BusinessException(400, "管理员角色不存在或已禁用"));
        ensureAccountExists(ACCOUNT_ADMIN, accountId);
        accountRoleRepository.deleteByAccountTypeAndAccountId(ACCOUNT_ADMIN, accountId);
        accountRoleRepository.save(new RbacAccountRole(ACCOUNT_ADMIN, accountId, role.getId()));
        syncAdminAccountPrimaryRole(accountId, List.of(role.getId()));
    }

    private boolean matchesApiPattern(String pattern, String path) {
        if (pattern == null) {
            return false;
        }
        if (pattern.startsWith("regex:")) {
            return path.matches(pattern.substring("regex:".length()));
        }
        return PATH_MATCHER.match(pattern, path);
    }


    private Map<Long, List<String>> menuCodesByRole(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, RbacMenu> menus = menuRepository.findAllById(roleMenuRepository.findByRoleIdIn(roleIds).stream()
                        .map(RbacRoleMenu::getMenuId)
                        .collect(Collectors.toCollection(LinkedHashSet::new)))
                .stream()
                .collect(Collectors.toMap(RbacMenu::getId, Function.identity()));
        return roleMenuRepository.findByRoleIdIn(roleIds).stream()
                .filter(link -> menus.containsKey(link.getMenuId()))
                .collect(Collectors.groupingBy(RbacRoleMenu::getRoleId, LinkedHashMap::new,
                        Collectors.mapping(link -> menus.get(link.getMenuId()).getMenuCode(), Collectors.toList())));
    }

    private Map<Long, List<String>> permissionCodesByRole(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, RbacPermission> permissions = permissionRepository.findAllById(
                        rolePermissionRepository.findByRoleIdIn(roleIds).stream()
                                .map(RbacRolePermission::getPermissionId)
                                .collect(Collectors.toCollection(LinkedHashSet::new)))
                .stream()
                .collect(Collectors.toMap(RbacPermission::getId, Function.identity()));
        return rolePermissionRepository.findByRoleIdIn(roleIds).stream()
                .filter(link -> permissions.containsKey(link.getPermissionId()))
                .collect(Collectors.groupingBy(RbacRolePermission::getRoleId, LinkedHashMap::new,
                        Collectors.mapping(link -> permissions.get(link.getPermissionId()).getPermissionCode(),
                                Collectors.toList())));
    }

    private List<RbacRole> enabledRolesForAccount(String accountType, Long accountId) {
        List<Long> roleIds = accountRoleRepository.findByAccountTypeAndAccountId(accountType, accountId).stream()
                .map(RbacAccountRole::getRoleId)
                .distinct()
                .toList();
        if (roleIds.isEmpty() && !ACCOUNT_ADMIN.equals(accountType)) {
            return fallbackRole(accountType);
        }
        return roleRepository.findByIdIn(roleIds).stream()
                .filter(role -> Boolean.TRUE.equals(role.getEnabled()))
                .sorted(Comparator.comparing(RbacRole::getId))
                .toList();
    }

    private List<RbacRole> fallbackRole(String accountType) {
        String roleCode = switch (accountType) {
            case ACCOUNT_ADMIN -> "ADMIN";
            case ACCOUNT_DOCTOR -> "DOCTOR_OUTPATIENT";
            case ACCOUNT_PATIENT -> "PATIENT";
            default -> null;
        };
        if (roleCode == null) {
            return List.of();
        }
        return roleRepository.findByRoleCode(roleCode)
                .filter(role -> Boolean.TRUE.equals(role.getEnabled()))
                .map(List::of)
                .orElse(List.of());
    }

    private List<RbacPermission> enabledPermissions(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return List.of();
        }
        List<Long> permissionIds = rolePermissionRepository.findByRoleIdIn(roleIds).stream()
                .map(RbacRolePermission::getPermissionId)
                .distinct()
                .toList();
        if (permissionIds.isEmpty()) {
            return List.of();
        }
        return permissionRepository.findByIdIn(permissionIds).stream()
                .filter(permission -> Boolean.TRUE.equals(permission.getEnabled()))
                .sorted(Comparator.comparing(RbacPermission::getId))
                .toList();
    }

    private List<RbacMenu> enabledMenus(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return List.of();
        }
        List<Long> menuIds = roleMenuRepository.findByRoleIdIn(roleIds).stream()
                .map(RbacRoleMenu::getMenuId)
                .distinct()
                .toList();
        if (menuIds.isEmpty()) {
            return List.of();
        }
        return menuRepository.findByIdIn(menuIds).stream()
                .filter(menu -> Boolean.TRUE.equals(menu.getEnabled()))
                .sorted(Comparator.comparing(RbacMenu::getSortOrder).thenComparing(RbacMenu::getId))
                .toList();
    }

    private void syncAdminAccountPrimaryRole(Long accountId, List<Long> roleIds) {
        AdminAccount account = adminAccountRepository.findById(accountId).orElseThrow();
        RbacRole primaryRole = roleRepository.findByIdIn(roleIds).stream()
                .filter(role -> Boolean.TRUE.equals(role.getEnabled()))
                .sorted(Comparator.comparing(RbacRole::getId))
                .findFirst()
                .orElse(null);
        if (primaryRole == null) {
            account.updateProfile(account.getName(), null, "无业务权限", account.getPhone());
        } else {
            account.updateProfile(account.getName(), primaryRole.getRoleCode(), primaryRole.getRoleName(),
                    account.getPhone());
        }
        adminAccountRepository.save(account);
    }

    private List<RbacDtos.MenuResponse> buildMenuTree(List<RbacMenu> menus) {
        Map<Long, List<RbacMenu>> childrenByParent = menus.stream()
                .collect(Collectors.groupingBy(menu -> menu.getParentId() == null ? 0L : menu.getParentId()));
        return buildChildren(0L, childrenByParent);
    }

    private List<RbacDtos.MenuResponse> buildChildren(Long parentId, Map<Long, List<RbacMenu>> childrenByParent) {
        return childrenByParent.getOrDefault(parentId, List.of()).stream()
                .sorted(Comparator.comparing(RbacMenu::getSortOrder).thenComparing(RbacMenu::getId))
                .map(menu -> menuResponse(menu, buildChildren(menu.getId(), childrenByParent)))
                .toList();
    }

    private RbacDtos.MenuResponse menuResponse(RbacMenu menu, List<RbacDtos.MenuResponse> children) {
        return new RbacDtos.MenuResponse(menu.getId(), menu.getParentId(), menu.getMenuCode(), menu.getMenuName(),
                menu.getPath(), menu.getComponent(), menu.getIcon(), menu.getSortOrder(), menu.getEnabled(),
                children == null ? List.of() : children);
    }

    private RbacDtos.PermissionResponse permissionResponse(RbacPermission permission) {
        return new RbacDtos.PermissionResponse(permission.getId(), permission.getPermissionCode(),
                permission.getPermissionName(), permission.getApiPattern(), permission.getMethod(),
                permission.getEnabled());
    }

    private RbacRole role(Long roleId) {
        return roleRepository.findById(roleId)
                .orElseThrow(() -> new BusinessException(404, "角色不存在"));
    }

    private RbacMenu menu(Long menuId) {
        return menuRepository.findById(menuId)
                .orElseThrow(() -> new BusinessException(404, "菜单不存在"));
    }

    private RbacPermission permission(Long permissionId) {
        return permissionRepository.findById(permissionId)
                .orElseThrow(() -> new BusinessException(404, "权限不存在"));
    }

    private void ensureRoleIds(List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return;
        }
        if (roleRepository.findByIdIn(roleIds).size() != new HashSet<>(roleIds).size()) {
            throw new BusinessException(400, "角色 ID 不存在");
        }
    }

    private void ensureMenuIds(List<Long> menuIds) {
        if (menuIds.isEmpty()) {
            return;
        }
        if (menuRepository.findByIdIn(menuIds).size() != new HashSet<>(menuIds).size()) {
            throw new BusinessException(400, "菜单 ID 不存在");
        }
    }

    private void ensurePermissionIds(List<Long> permissionIds) {
        if (permissionIds.isEmpty()) {
            return;
        }
        if (permissionRepository.findByIdIn(permissionIds).size() != new HashSet<>(permissionIds).size()) {
            throw new BusinessException(400, "权限 ID 不存在");
        }
    }

    private void ensureAccountExists(String accountType, Long accountId) {
        boolean exists = switch (accountType) {
            case ACCOUNT_PATIENT -> patientRepository.existsById(accountId);
            case ACCOUNT_DOCTOR -> doctorAccountRepository.existsById(accountId);
            case ACCOUNT_ADMIN -> adminAccountRepository.existsById(accountId);
            default -> false;
        };
        if (!exists) {
            throw new BusinessException(404, "账号不存在");
        }
    }

    private List<Long> distinctIds(List<Long> ids) {
        if (ids == null) {
            return List.of();
        }
        List<Long> normalized = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (Long id : ids) {
            if (id != null && seen.add(id)) {
                normalized.add(id);
            }
        }
        return normalized;
    }

    private static String normalizeRequired(String value, String message) {
        String normalized = normalize(value);
        if (normalized == null || normalized.isBlank()) {
            throw new BusinessException(400, message);
        }
        return normalized;
    }

    private static String normalizeRequiredUpper(String value, String message) {
        return normalizeRequired(value, message).toUpperCase(Locale.ROOT);
    }

    private static String normalizeUpper(String value) {
        String normalized = normalize(value);
        return normalized == null ? null : normalized.toUpperCase(Locale.ROOT);
    }

    private static String normalize(String value) {
        String normalized = value == null ? null : value.trim();
        return normalized == null || normalized.isBlank() ? null : normalized;
    }

    private static boolean contains(String value, String keyword) {
        return value != null && keyword != null
                && value.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT));
    }

    private static Long requiredId(Long id, String message) {
        if (id == null) {
            throw new BusinessException(400, message);
        }
        return id;
    }

    private static Boolean requiredBoolean(Boolean value, String message) {
        if (value == null) {
            throw new BusinessException(400, message);
        }
        return value;
    }
}
