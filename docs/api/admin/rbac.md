# RBAC 权限管理（EXT-ARBAC）

> Extracted from admin-api.md



### EXT-ARBAC1 GET /api/admin/rbac/roles

- 用途：角色管理列表。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| keyword | string | 否 | 角色编码或名称 |
| enabled | boolean | 否 | 是否启用 |

- 响应字段 `data`：

```json
{
  "items": [
    {
      "roleId": 1,
      "roleCode": "ADMIN",
      "roleName": "系统管理员",
      "enabled": true,
      "menus": ["dashboard", "users"],
      "permissions": ["admin:user:list"],
      "updatedAt": "2026-06-24T12:00:00"
    }
  ]
}
```

- 前端处理说明：
  - 用于角色表格和分配弹窗。

### EXT-ARBAC2 POST /api/admin/rbac/role/save

- 用途：新增或编辑角色。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "roleId": 1,
  "roleCode": "ADMIN",
  "roleName": "系统管理员",
  "enabled": true,
  "remark": "管理全部后台功能"
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "roleId": 1,
  "roleCode": "ADMIN",
  "roleName": "系统管理员",
  "enabled": true,
  "updatedAt": "2026-06-24T12:05:00"
}
```

- 前端处理说明：
  - 保存成功后刷新角色列表。

### EXT-ARBAC3 POST /api/admin/rbac/role/status

- 用途：启用或停用角色。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "roleId": 1,
  "enabled": false,
  "remark": "临时停用"
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "roleId": 1,
  "enabled": false,
  "updatedAt": "2026-06-24T12:10:00"
}
```

- 前端处理说明：
  - 停用角色后相关账号重新登录时不再获得该角色权限。

### EXT-ARBAC4 GET /api/admin/rbac/menus

- 用途：菜单树管理。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| enabled | boolean | 否 | 是否启用 |
| appCode | string | 否 | `ADMIN / DOCTOR / PATIENT` |

- 响应字段 `data`：

```json
{
  "items": [
    {
      "menuId": 1,
      "parentId": null,
      "menuCode": "dashboard",
      "menuName": "工作台",
      "path": "/",
      "component": "HomeView",
      "icon": "Home",
      "sortOrder": 1,
      "enabled": true,
      "children": []
    }
  ]
}
```

- 前端处理说明：
  - 用树表格展示。

### EXT-ARBAC5 POST /api/admin/rbac/menu/save

- 用途：新增或编辑菜单。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "menuId": 1,
  "parentId": null,
  "menuCode": "dashboard",
  "menuName": "工作台",
  "path": "/",
  "component": "HomeView",
  "icon": "Home",
  "appCode": "ADMIN",
  "sortOrder": 1,
  "enabled": true
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "menuId": 1,
  "menuCode": "dashboard",
  "menuName": "工作台",
  "enabled": true,
  "updatedAt": "2026-06-24T12:15:00"
}
```

- 前端处理说明：
  - 保存成功后刷新菜单树。

### EXT-ARBAC6 POST /api/admin/rbac/menu/status

- 用途：启用或停用菜单。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "menuId": 1,
  "enabled": false,
  "remark": "暂不显示"
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "menuId": 1,
  "enabled": false,
  "updatedAt": "2026-06-24T12:20:00"
}
```

- 前端处理说明：
  - 停用后前端菜单树不展示该菜单。

### EXT-ARBAC7 GET /api/admin/rbac/permissions

- 用途：接口权限点列表。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| keyword | string | 否 | 权限编码、名称、API 匹配 |
| enabled | boolean | 否 | 是否启用 |

- 响应字段 `data`：

```json
{
  "items": [
    {
      "permissionId": 1,
      "permissionCode": "admin:user:list",
      "permissionName": "用户列表查询",
      "apiPattern": "/api/admin/users/**",
      "method": "GET",
      "enabled": true
    }
  ]
}
```

- 前端处理说明：
  - 用于权限点表格和角色分配弹窗。

### EXT-ARBAC8 POST /api/admin/rbac/permission/save

- 用途：新增或编辑接口权限点。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "permissionId": 1,
  "permissionCode": "admin:user:list",
  "permissionName": "用户列表查询",
  "apiPattern": "/api/admin/users/**",
  "method": "GET",
  "enabled": true,
  "remark": "管理端用户查询"
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "permissionId": 1,
  "permissionCode": "admin:user:list",
  "permissionName": "用户列表查询",
  "enabled": true,
  "updatedAt": "2026-06-24T12:25:00"
}
```

- 前端处理说明：
  - 保存成功后刷新权限列表。

### EXT-ARBAC9 POST /api/admin/rbac/permission/status

- 用途：启用或停用接口权限点。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "permissionId": 1,
  "enabled": false,
  "remark": "临时停用"
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "permissionId": 1,
  "enabled": false,
  "updatedAt": "2026-06-24T12:30:00"
}
```

- 前端处理说明：
  - 停用后不再作为角色授权依据。

### EXT-ARBAC10 POST /api/admin/rbac/role/assign-menus

- 用途：给角色分配菜单。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "roleId": 1,
  "menuIds": [1, 2, 3]
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "roleId": 1,
  "menuIds": [1, 2, 3],
  "updatedAt": "2026-06-24T12:35:00"
}
```

- 前端处理说明：
  - 保存成功后刷新角色详情。

### EXT-ARBAC11 POST /api/admin/rbac/role/assign-permissions

- 用途：给角色分配接口权限。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "roleId": 1,
  "permissionIds": [1, 2, 3]
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "roleId": 1,
  "permissionIds": [1, 2, 3],
  "updatedAt": "2026-06-24T12:40:00"
}
```

- 前端处理说明：
  - 保存成功后刷新角色详情。

### EXT-ARBAC12 POST /api/admin/rbac/account/assign-roles

- 用途：给患者、医生、管理员账号分配角色。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "accountType": "DOCTOR",
  "accountId": 2,
  "roleIds": [1, 4]
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "accountType": "DOCTOR",
  "accountId": 2,
  "roleIds": [1, 4],
  "updatedAt": "2026-06-24T12:45:00"
}
```

- 前端处理说明：
  - 保存成功后刷新账号权限展示。

### EXT-ARBAC13 登录响应扩展说明

- 用途：患者、医生、管理员登录后返回菜单与权限，兼容旧 `roleId`。
- Token：不需要。
- 角色要求：无。
- 关联接口：`POST /api/patient/login`、`POST /api/doctor/login`、`POST /api/admin/login`。
- 请求字段：

```json
{
  "username": "admin",
  "password": "123456"
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "token": "jwt-token",
  "userInfo": {
    "accountId": 1,
    "username": "admin",
    "displayName": "系统管理员",
    "roleId": "admin",
    "roleCodes": ["ADMIN"],
    "permissions": ["admin:user:list"],
    "menus": [
      {
        "menuCode": "dashboard",
        "menuName": "工作台",
        "path": "/",
        "component": "HomeView",
        "children": []
      }
    ]
  }
}
```

- 前端处理说明：
  - 保留旧 `roleId` 分流逻辑。
  - 新增菜单渲染优先使用 `menus`。
  - 按钮级控制可使用 `permissions`。
<!-- five-extension-admin:end -->

