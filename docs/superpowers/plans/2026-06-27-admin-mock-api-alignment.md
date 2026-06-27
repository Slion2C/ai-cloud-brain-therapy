# 管理端 Mock API 与文档对齐 + 页面集成完善计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 对齐 admin-management 子应用中 Mock API 响应字段、TypeScript 类型、视图模板字段三者与 API 文档的一致性，并修复因字段不匹配导致的运行时错误。

**Architecture:** 按依赖关系分 4 个阶段推进：先修复类型定义 → 再修复 Mock 处理器的字段映射 → 然后修复视图模板字段访问 → 最后连接视图的保存/状态切换操作到实际 API 调用。

**Tech Stack:** Vue 3 + TypeScript + Element Plus + Vite

---

## Phase 0: 跨域共享问题（先决条件）

### 全局约束

1. **响应结构约定**：API 文档将 `data` 内容展示为裸数组，但所有 composable 读取 `res.items`。需确保 Mock 处理器的输出包装在 `{ items: [...] }` 中（已完成），且 API 文档需注明 wrapper 结构。
2. **ID 命名统一**：API 文档主键命名规则为 `<entity>Id`（`roleId`、`menuId`、`permissionId`），类型文件需从 `id` 改为对应 `<entity>Id`。
3. **状态字段统一**：API 文档用 `enabled: boolean`，类型文件从 `status: 'active'|'inactive'` 改为 `enabled: boolean`。
4. **Composable 调用接入**：所有视图目前执行本地数据突变，需要改为调用 composable 暴露的 `save()`/`toggleStatus()` 方法。

---

## Phase 1: 类型定义修复（types/index.ts）

### Task 1.1: 修复 RbacRole 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:267-275`

**API Doc Reference:** EXT-ARBAC1 (`docs/api/admin/rbac.md:33-46`)

**Changes:**
- Add missing fields: `menus: string[]`, `permissions: string[]`, `updatedAt: string`
- Remove extra fields: `description`, `userCount`, `createdAt`

- [ ] **Step 1: Update RbacRole interface**

  ```typescript
  // ─── RBAC 角色 ───
  export interface RbacRole {
    roleId: number
    roleName: string
    roleCode: string
    enabled: boolean
    menus: string[]
    permissions: string[]
    updatedAt: string
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.2: 修复 RbacMenu 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:278-287`

**API Doc Reference:** EXT-ARBAC4 (`docs/api/admin/rbac.md:131-173`)

**Changes:**
- Add missing fields: `menuCode: string`, `component: string`, `sortOrder: number`
- Rename `sort` to `sortOrder`

- [ ] **Step 1: Update RbacMenu interface**

  ```typescript
  // ─── RBAC 菜单 ───
  export interface RbacMenu {
    menuId: number
    parentId: number | null
    menuName: string
    menuCode: string
    path: string
    component: string
    icon: string
    sortOrder: number
    enabled: boolean
    children?: RbacMenu[]
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.3: 修复 RbacPermission 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:290-298`

**API Doc Reference:** EXT-ARBAC7 (`docs/api/admin/rbac.md:263-304`)

**Changes:**
- Rename `path` to `apiPattern`
- Remove extra field: `module`

- [ ] **Step 1: Update RbacPermission interface**

  ```typescript
  // ─── RBAC 权限点 ───
  export interface RbacPermission {
    permissionId: number
    permissionName: string
    permissionCode: string
    apiPattern: string
    method: string
    enabled: boolean
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.4: 修复 AdminUser 接口（患者）

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:2-10`

**API Doc Reference:** `docs/api/admin/patients.md`

**Changes:**
- Rename `id` → `patientId`, `account` → `username`, `status` → `enabled: boolean`
- Remove extra fields: `role`, `createdAt`
- Add missing fields: `age?`, `gender?`

- [ ] **Step 1: Update AdminUser interface**

  ```typescript
  // 患者（管理端用户管理）
  export interface AdminUser {
    patientId: number
    username: string
    name: string
    phone: string
    age?: number
    gender?: string
    enabled: boolean
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.5: 修复 AdminAccount 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:96-107`

**API Doc Reference:** `docs/api/admin/admins.md`

**Changes:**
- Rename `id` → `adminId`, `account` → `username`, `role` → `roleId: string`, `status` → `enabled: boolean`
- Remove extra fields: `phone`, `email`, `lastLoginAt`, `createdAt`
- Add `roleName: string` (用于显示)

- [ ] **Step 1: Update AdminAccount interface**

  ```typescript
  // 管理员账号（管理端登录账号）
  export interface AdminAccount {
    adminId: number
    username: string
    name: string
    roleId: string
    roleName?: string
    enabled: boolean
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.6: 修复 Doctor 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:13-20`

**API Doc Reference:** `docs/api/admin/doctors.md`

**Changes:**
- Rename `id` → `doctorAccountId: number`, `dept` → `departmentName`, `status` → `enabled: boolean`
- Add missing fields: `username`, `roleId`, `roleName`, `linkedDoctorId`
- Remove extra field: `specialty`

- [ ] **Step 1: Update Doctor interface**

  ```typescript
  // 医生账号
  export interface Doctor {
    doctorAccountId: number
    username: string
    name: string
    roleId: string
    roleName: string
    departmentName: string
    title: string
    linkedDoctorId: number
    enabled: boolean
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.7: 修复 Department 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:22-29`

**API Doc Reference:** `docs/api/admin/departments.md`

**Changes:**
- Rename `id` → `departmentId: number`, `intro` → `description`, `status` → `enabled: boolean`
- Remove extra field: `parent`

- [ ] **Step 1: Update Department interface**

  ```typescript
  // 科室
  export interface Department {
    departmentId: number
    name: string
    description: string
    enabled: boolean
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.8: 修复 Drug 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:44-57`

**API Doc Reference:** `docs/api/admin/drugs.md`

**Changes:**
- Rename `id` → `drugId: number`, `name` → `drugName`, `spec` → `specification`, `stock` → `stockQuantity`, `status` → `enabled: boolean`
- Add missing fields: `warningThreshold`
- Remove extra fields: `category`, `manufacturer`, `price`, `usage`, `taboo`, `note`, `unit`

- [ ] **Step 1: Update Drug interface**

  ```typescript
  // 药品
  export interface Drug {
    drugId: number
    drugName: string
    specification: string
    stockQuantity: number
    warningThreshold: number
    enabled: boolean
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.9: 修复 ExamItem 和 LabItem 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:109-134`

**API Doc Reference:** `docs/api/admin/exam-lab.md`

**Changes:**
- ExamItem: rename `id` → `itemId`, `name` → `itemName`, `status` → `enabled: boolean`; remove extras
- LabItem: rename `id` → `itemId`, `name` → `itemName`, `status` → `enabled: boolean`; remove extras

- [ ] **Step 1: Update ExamItem interface**

  ```typescript
  // 检查项目
  export interface ExamItem {
    itemId: number
    itemName: string
    category: string
    price: number
    enabled: boolean
  }
  ```

- [ ] **Step 2: Update LabItem interface**

  ```typescript
  // 检验项目
  export interface LabItem {
    itemId: number
    itemName: string
    sampleType: string
    price: number
    enabled: boolean
  }
  ```

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.10: 修复 Schedule 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:32-41`

**API Doc Reference:** `docs/api/admin/schedules.md` + `docs/api/admin/schedules-ext.md`

**Changes:**
- Rename `id` → `scheduleId: number`, `dept` → `departmentName`, `doctor` → `doctorName`, `date` → `scheduleDate`, `maxCount` → `totalQuota`, `booked` → `leftQuota`, `status` → `enabled: boolean`

- [ ] **Step 1: Update Schedule interface**

  ```typescript
  // 排班
  export interface Schedule {
    scheduleId: number
    doctorId: number
    doctorName: string
    departmentName: string
    scheduleDate: string
    timeSlot: string
    totalQuota: number
    leftQuota: number
    enabled: boolean
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.11: 修复 AiLog 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:70-85`

**API Doc Reference:** `docs/api/admin/ai-logs.md`

**Changes:**
- Rename `model` → `modelName`, `duration` → `durationMs`, `status` → `success: boolean`, `isMock` → `mockUsed`
- Add missing fields: `scene`, `modelUsed`, `mockUsed`, `durationMs`, `success`
- Remove unused fields: `user`, `action`, `tokens`, `module?`, `role?`, `time?`

- [ ] **Step 1: Update AiLog interface**

  ```typescript
  // AI 日志
  export interface AiLog {
    id: number
    scene: string
    modelName: string
    modelUsed: boolean
    mockUsed: boolean
    success: boolean
    durationMs: number
    createdAt: string
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.12: 修复 NotificationTemplate 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:137-147`

**API Doc Reference:** `docs/api/admin/notification-templates.md`

**Changes:**
- Replace all fields to match API doc: `id`, `messageType`, `receiverType`, `sceneName`, `titleTemplate`, `contentTemplate`, `templateEnabled`, `websocketEnabled`, `sseEnabled`, `updatedAt`, `remark?`

- [ ] **Step 1: Update NotificationTemplate interface**

  ```typescript
  // 通知模板
  export interface NotificationTemplate {
    id: number
    messageType: string
    receiverType: string
    sceneName: string
    titleTemplate: string
    contentTemplate: string
    templateEnabled: boolean
    websocketEnabled: boolean
    sseEnabled: boolean
    updatedAt: string
    remark?: string
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.13: 修复 NotificationAuditLog 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:149-158`

**API Doc Reference:** `docs/api/admin/notification-audit.md`

**Changes:**
- Replace all fields: `id`, `eventId`, `receiverType`, `receiverId`, `messageType`, `title`, `content`, `read`, `deliveryStatus`, `retryCount`, `createdAt`

- [ ] **Step 1: Update NotificationAuditLog interface**

  ```typescript
  // 通知审计日志
  export interface NotificationAuditLog {
    id: number
    eventId: string
    receiverType: string
    receiverId: number
    messageType: string
    title: string
    content: string
    read: boolean
    deliveryStatus: 'DELIVERED' | 'FAILED' | 'PENDING' | 'ACKED'
    retryCount: number
    createdAt: string
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.14: 修复 KnowledgeEntry 接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:59-67`

**API Doc Reference:** `docs/api/admin/rag.md`

**Changes:**
- Replace all fields to match RAG API: `id`, `title`, `docType`, `scene`, `version`, `chunkCount`, `enabled`, `vectorStatus`, `vectorSyncedAt`, `errorMessage?`

- [ ] **Step 1: Update KnowledgeEntry interface**

  ```typescript
  // 知识库文档（RAG）
  export interface KnowledgeEntry {
    id: number
    title: string
    docType: string
    scene: string
    version: string
    chunkCount: number
    enabled: boolean
    vectorStatus: string
    vectorSyncedAt: string
    errorMessage?: string
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.15: 修复统计相关接口

**Files:**
- Modify: `frontend/admin-management/src/types/index.ts:303-339`

**API Doc References:** `docs/api/admin/statistics.md`, `docs/api/admin/charts.md`

**Changes:**
- `StatisticsOverview`: rename fields to match API: `visitCount`, `completedVisitCount`, `prescriptionCount`, `examOrderCount`, `labOrderCount`, `pharmacyDispenseCount`, `deviceUsageCount`, `highRiskCount`
- `DoctorRanking`: add `doctorId`, `visitCount` (rename from `consultationCount`), `completedVisitCount`, `highRiskPrescriptionCount`
- `DepartmentStats`: add `departmentId`, `visitCount`, `completedVisitCount`, `prescriptionCount`, `examOrderCount`, `labOrderCount`; remove `revenue`

- [ ] **Step 1: Update StatisticsOverview interface**

  ```typescript
  // 统计概览
  export interface StatisticsOverview {
    visitCount: number
    completedVisitCount: number
    prescriptionCount: number
    examOrderCount: number
    labOrderCount: number
    pharmacyDispenseCount: number
    deviceUsageCount: number
    highRiskCount: number
  }
  ```

- [ ] **Step 2: Update DoctorRanking interface**

  ```typescript
  // 医生排行
  export interface DoctorRanking {
    doctorId: number
    doctorName: string
    departmentName: string
    visitCount: number
    completedVisitCount: number
    completionRate: number
    prescriptionCount: number
    highRiskPrescriptionCount: number
  }
  ```

- [ ] **Step 3: Update DepartmentStats interface**

  ```typescript
  // 科室统计
  export interface DepartmentStats {
    departmentId: number
    departmentName: string
    visitCount: number
    completedVisitCount: number
    prescriptionCount: number
    examOrderCount: number
    labOrderCount: number
  }
  ```

- [ ] **Step 4: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 1.16: 通知相关类型在视图中位置修复

**Files:**
- Modify: `frontend/admin-management/src/views/NotificationTemplatesView.vue`
- Modify: `frontend/admin-management/src/views/NotificationAuditView.vue`

**Changes:**
- NotificationTemplatesView.vue: 移除表单中引用已删除类型字段的代码（如 `form.channel`、`form.name`）
- NotificationAuditView.vue: 移除 `row.error` 的引用（该字段不在 API 中）

- [ ] **Step 1: 审查 NotificationTemplatesView 中过时的字段引用并修复**

  查找并替换表单中使用了 `channel`、`name` 等已删除字段的代码。

- [ ] **Step 2: 审查 NotificationAuditView 中 `row.error` 的引用**

  将失败状态显示从 `row.error` 改为静态文本 "查看详情" 或移除。

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

---

## Phase 2: Mock 处理器修复（mockHandlers.ts）

### 全局规则

- 确保所有 Mock 处理器输出的字段名与 API 文档完全一致
- 确保数据类型正确（数字 vs 字符串 vs 布尔）
- 移除 API 文档中不存在的额外遗留字段

### Task 2.1: Mock 数据源与处理器对齐（全部域）

**Files:**
- Modify: `frontend/admin-management/src/api/mockHandlers.ts`

**Scope:**
逐个检查每个 handler 的输出字段名是否与 API 文档字段名一致，修正以下已知问题：

- [ ] **Step 1: 审阅各 handler 输出字段**

  对比每个 handler 的输出 keys 与对应 API doc 响应字段，列出差异项。

  | 端点 | 需修复的问题 |
  |------|------------|
  | `GET /api/admin/rbac/menus` | `sortOrder` 从 mock 数据的 `sort` 映射 |
  | `GET /api/admin/users/admins` | `roleId` 应从 mock 数据 `role` 名称映射到数字 (已完成) |
  | `GET /api/admin/departments` | `departmentId` 在字符串 ID 时可能返回 `NaN` |
  | `GET /api/admin/devices/maintenance/save` | handler 已存在但缺少 GET list endpoint |
  | `GET /api/admin/ai-logs` | 移除 `summary`、`error` 等非 API 字段（如视图需要则添加） |

- [ ] **Step 2: 修复 departments handler 的 NaN 问题**

  ```typescript
  'GET /api/admin/departments': () => list(mapItems(mockDepartments, (d: any) => ({
    departmentId: Number(d.id?.toString().replace('dept-', '')) || 999,
    name: d.name,
    description: d.intro || '',
    enabled: d.status === 'active',
  }))),
  ```

- [ ] **Step 3: 修复 RBAC menus handler 的 fabricated 值**

  修改 handler 不为不存在的数据生成虚假值，对无真实数据源的字段返回空字符串。

- [ ] **Step 4: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 2.2: 添加缺失的 Mock 端点

**Files:**
- Modify: `frontend/admin-management/src/api/mockHandlers.ts`

**Missing endpoints (used by composables/views but no handler):**

- [ ] **Step 1: 添加 `GET /api/admin/devices/maintenance/list` handler**

  此端点被 `useDeviceMaintenance` composable 调用但无 Mock handler 和 API 文档。

  ```typescript
  'GET /api/admin/devices/maintenance/list': () => ({
    items: mapItems(mockDeviceMaintenanceRecords, (r: any) => ({
      maintenanceId: r.recordId,
      deviceId: r.deviceId,
      deviceName: r.deviceName,
      maintenanceType: r.type,
      description: r.description,
      result: r.result || '',
      operatorName: r.handler,
      maintenanceTime: r.happenedAt,
      nextMaintenanceDate: '',
      remark: '',
      deviceStatus: 'ENABLED',
    })),
  }),
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

---

## Phase 3: 视图模板字段修复

### Task 3.1: 修复 AdminAccountsView 字段引用

**Files:**
- Modify: `frontend/admin-management/src/views/AdminAccountsView.vue`

**Changes:**
- `AccountItem` 接口中 `roleDisplay` → `roleName`、`roleId: string` → `roleId: number`
- 表格列 `prop="roleDisplay"` → `row.roleName`
- 过滤条件 `a.roleDisplay` → `a.roleName`

**Status:** ✅ 已完成（上一轮修改中已修复）

### Task 3.2: 修复 UserManagementView 字段引用

**Files:**
- Modify: `frontend/admin-management/src/views/UserManagementView.vue`
- Modify: `frontend/admin-management/src/composables/useUsers.ts`

**Critical issues:**
- 视图引用了 `row.role`、`row.createdAt`，但这些字段不在 API 响应中
- `toggleUserStatus` 发送 `{ id, status }` 但 API 期望 `{ patientId, enabled }`
- 视图使用管理员的角色名作为过滤器（"超级管理员"等），但这是患者端点

- [ ] **Step 1: 移除视图中 `role` 列和 `createdAt` 列**

  删除或注释掉角色列和创建时间列。
  
- [ ] **Step 2: 修正 `toggleUserStatus` 方法**

  ```typescript
  // useUsers.ts
  async function toggleUserStatus(data: { patientId: number; enabled: boolean }) {
    return post('/api/admin/patient/status', data)
  }
  ```

- [ ] **Step 3: 修正用户过滤器**

  从硬编码的管理员角色名改为基于 API 返回的数据进行过滤，或移除角色过滤器（因为是患者数据）。

- [ ] **Step 4: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.3: 修复 DoctorManagementView 字段引用

**Files:**
- Modify: `frontend/admin-management/src/views/DoctorManagementView.vue`

**Critical issue:** 表单缺少 API 保存所需的 `username`、`password`、`roleId`、`roleName`、`linkedDoctorId` 字段

- [ ] **Step 1: 替换医生创建表单中缺失的必填字段**

  在表单中添加 `username`（账号）、`roleId`/`roleName`（角色选择，从 RBAC 角色 API 获取）等字段。

- [ ] **Step 2: 修复视图访问的字段名**

  将 `row.specialty` 替换为对应的 API 字段或移除该列。
  确保 `form.departmentName` 正在使用 API 返回的字段名。

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.4: 修复 DepartmentManagementView 字段引用

**Files:**
- Modify: `frontend/admin-management/src/views/DepartmentManagementView.vue`

**Issues:** `description` 列重复显示两次；`form.parent` 不在 API 中

- [ ] **Step 1: 移除重复的 `description` 列和 `parent` 字段**

  删除重复的 `description` 列（保留一个）。移除 `form.parent` 相关代码（包括选择器）。

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.5: 修复 DrugManagementView 字段引用

**Files:**
- Modify: `frontend/admin-management/src/views/DrugManagementView.vue`

**Critical issue:** `if (!form.value.name) return` — 应为 `form.value.drugName`

- [ ] **Step 1: 修复 `saveDrug` 中的字段名错误**

  ```typescript
  // 第 124 行附近
  if (!form.value.drugName) return
  ```

- [ ] **Step 2: 更新表单和表格中的字段引用**

  将 `form.name` 改为 `form.drugName`，`form.spec` 改为 `form.specification`，`form.stock` 改为 `form.stockQuantity`。
  移除 `category`、`manufacturer`、`price` 等非 API 字段。

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.6: 修复 ExamItemsView 和 LabItemsView 字段引用

**Files:**
- Modify: `frontend/admin-management/src/views/ExamItemsView.vue`
- Modify: `frontend/admin-management/src/views/LabItemsView.vue`

**Changes:** 将 `row.id` → `row.itemId`、`row.name` → `row.itemName`、`row.status` → `row.enabled`

- [ ] **Step 1: 修复 ExamItemsView 中的字段名**

  搜索并替换 `prop="id"` → `prop="itemId"`、`prop="name"` → `prop="itemName"`、`row.status` → `row.enabled`

- [ ] **Step 2: 修复 LabItemsView 中的字段名**

  同理修复。

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.7: 修复 ScheduleManagementView 字段引用（严重）

**Files:**
- Modify: `frontend/admin-management/src/views/ScheduleManagementView.vue`

**Critical issues:**
- 视图使用 `s.id`、`s.doctor`、`s.date`、`s.dept`、`s.maxCount`、`s.booked`、`s.status`
- API 返回 `scheduleId`、`doctorName`、`scheduleDate`、`departmentName`、`totalQuota`、`leftQuota`、`enabled`
- **所有字段都不匹配，导致排班页面完全空显示**
- `onCardDelete` 引用未导入的 `mockSchedules`，触发 ReferenceError

- [ ] **Step 1: 修复 ScheduleCard 子组件的 props 名**

  查看子组件 `props` 定义，确保它们与 API 返回字段匹配。

- [ ] **Step 2: 修复 `filteredForWeek` 过滤逻辑**

  将 `s.date` 改为 `s.scheduleDate`，`s.doctor` 改为 `s.doctorName` 等。

- [ ] **Step 3: 修复 `onCardDelete` 中的 `mockSchedules` 引用**

  删除或替换为正确的本地数组操作：`scheduleList.value.splice(idx, 1)`。

- [ ] **Step 4: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.8: 修复 AiLogsView 字段引用

**Files:**
- Modify: `frontend/admin-management/src/views/AiLogsView.vue`

**Issues:** 视图访问 `row.summary` 和 `row.error`，但 API 响应和 Mock 都不返回这些字段

- [ ] **Step 1: 修复搜索和列显示**

  将搜索条件从 `row.summary` 改为 API 中可用的字段（如 `row.scene`、`row.modelName`）。移除 `summary` 列。
  移除 `error` 列或将失败状态的显示改为其他方式。

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.9: 修复 KnowledgeBaseView 字段引用

**Files:**
- Modify: `frontend/admin-management/src/views/KnowledgeBaseView.vue`

**Issues:** 视图渲染 `row.summary`，但 API 响应中没有此字段

- [ ] **Step 1: 移除或替换 `row.summary`**

  将 `row.summary` 改为 API 中存在的字段，如 `row.title` 的截断版本，或移除该列。

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.10: 修复 NotificationTemplatesView 过滤大小写问题

**Files:**
- Modify: `frontend/admin-management/src/views/NotificationTemplatesView.vue`

**Issues:** 过滤器按小写值匹配但 Mock 返回大写值（如 `"registration"` vs `"REGISTRATION"`）

- [ ] **Step 1: 修复 messageType 过滤逻辑**

  ```typescript
  // 将精确匹配改为大小写不敏感匹配
  const matchType = typeFilter.value === 'all' || 
    (row.messageType || '').toLowerCase() === typeFilter.value
  ```

- [ ] **Step 2: 修复 `typeLabels` 映射表**

  确保显示标签使用 API 返回的值格式。

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.11: 修复 DeviceMaintenanceView 字段引用

**Files:**
- Modify: `frontend/admin-management/src/views/DeviceMaintenanceView.vue`

**Issues:** 表格列和表单使用 `recordId`、`type`、`handler`、`happenedAt` 但 API 使用 `maintenanceId`、`maintenanceType`、`operatorName`、`maintenanceTime`

- [ ] **Step 1: 更新所有字段引用**

  将 `prop="recordId"` → `prop="maintenanceId"`、`prop="type"` → `prop="maintenanceType"` 等。
  将表单 `v-model="form.type"` → `v-model="form.maintenanceType"` 等。

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.12: 修复 DeviceUsageView 字段引用

**Files:**
- Modify: `frontend/admin-management/src/views/DeviceUsageView.vue`

**Issues:** `prop="recordId"` 但 API 返回 `usageId`；未显示 `examOrderNo`、`resultStatus`

- [ ] **Step 1: 修复字段名**

  将 `prop="recordId"` → `prop="usageId"`。

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.13: 修复 StatisticsDoctorsView 字段引用

**Files:**
- Modify: `frontend/admin-management/src/views/StatisticsDoctorsView.vue`

**Critical issue:** 视图使用 `consultationCount` 但 API 返回 `visitCount`，导致表格列和排序都收到 `undefined`

- [ ] **Step 1: 将所有 `consultationCount` 替换为 `visitCount`**

  包括表格列、排序逻辑、图表数据提取。

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.14: 修复 StatisticsVisitsView（完全不使用 API）

**Files:**
- Modify: `frontend/admin-management/src/views/StatisticsVisitsView.vue`

**Critical issue:** 视图使用 `Math.random()` 生成假数据，完全不调用任何 API

- [ ] **Step 1: 连接 API 调用**

  引入 `get` 或对应 composable，调用 `GET /api/admin/statistics/visits/trend` 或 `GET /api/admin/statistics/charts/visit-trend`。

- [ ] **Step 2: 转换 API 响应为视图可用的格式**

  API 趋势端点返回 `{ unit, labels: string[], series: [{ name, data: number[] }] }`，需要转换为表格可用的行格式。

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 3.15: 修复 LoginView（完全不使用 API）

**Files:**
- Modify: `frontend/admin-management/src/views/LoginView.vue`

**Critical issue:** 登录完全绕过 API，只是 setTimeout 后硬编码跳转

- [ ] **Step 1: 连接登录 API**

  ```typescript
  import { post } from '@/api/client'
  
  async function handleLogin() {
    loading.value = true
    try {
      const res = await post('/api/admin/login', {
        username: username.value,
        password: password.value,
      })
      localStorage.setItem('adminToken', res.token)
      localStorage.setItem('adminInfo', JSON.stringify(res.admin))
      ElMessage.success('登录成功')
      router.push('/')
    } catch {
      ElMessage.error('用户名或密码错误')
    } finally {
      loading.value = false
    }
  }
  ```

- [ ] **Step 2: 添加错误处理和 loading 状态**

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

---

## Phase 4: 视图接入 API 调用

### Task 4.1: RBAC 视图接入保存/状态切换 API

**Files:**
- Modify: `frontend/admin-management/src/views/RbacRolesView.vue`
- Modify: `frontend/admin-management/src/views/RbacMenusView.vue`
- Modify: `frontend/admin-management/src/views/RbacPermissionsView.vue`

**Problems:** 所有 CRUD 操作目前只在本地修改响应式数据，不调用 API

- [ ] **Step 1: RbacRolesView - `saveItem()` 接入 API**

  ```typescript
  import { useRbacRoles } from '@/composables/useRbac'
  const { save: saveRoleApi, toggleStatus: toggleRoleStatusApi } = useRbacRoles()
  
  async function saveItem() {
    try {
      await saveRoleApi(form.value)
      if (editingItem.value) {
        Object.assign(editingItem.value, form.value)
      } else {
        localRoles.value.push({ ...form.value as RbacRole, roleId: Date.now() })
      }
      ElMessage.success('保存成功')
      modalOpen.value = false
    } catch {
      ElMessage.error('保存失败')
    }
  }
  ```

- [ ] **Step 2: RbacRolesView - `toggleStatus()` 接入 API**

  ```typescript
  async function toggleStatus(item: RbacRole) {
    await toggleRoleStatusApi({ roleId: item.roleId, enabled: !item.enabled })
    item.enabled = !item.enabled
  }
  ```

- [ ] **Step 3: RbacMenusView - `saveItem()` 接入 API**

  使用 `useRbacMenus().save()`。

- [ ] **Step 4: RbacPermissionsView - `saveItem()` 接入 API**

  使用 `useRbacPermissions().save()`。

- [ ] **Step 5: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 4.2: 用户管理视图接入保存/状态 API

**Files:**
- Modify: `frontend/admin-management/src/views/UserManagementView.vue`

- [ ] **Step 1: `saveUser()` 接入 API**

  使用 `useUsers().saveUser()`。

- [ ] **Step 2: `toggleUserStatus()` 接入 API**

  使用 `useUsers().toggleUserStatus()`（需先修复其参数为 `{ patientId, enabled }`）。

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 4.3: 医生管理视图接入保存/状态 API

**Files:**
- Modify: `frontend/admin-management/src/composables/useUsers.ts`
- Modify: `frontend/admin-management/src/views/DoctorManagementView.vue`

- [ ] **Step 1: 在 `useUsers.ts` 中添加 `saveDoctor()` 和 `toggleDoctorStatus()`**

  ```typescript
  // useDoctorAccounts 中补充
  async function saveDoctor(data: any) {
    return post('/api/admin/doctor-account/save', data)
  }
  async function toggleDoctorStatus(data: { doctorAccountId: number; enabled: boolean }) {
    return post('/api/admin/doctor-account/status', data)
  }
  ```

- [ ] **Step 2: 视图中的 `saveDoctor()` 和 `toggleStatus()` 调用 API**

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 4.4: 科室管理视图接入保存/状态 API

**Files:**
- Modify: `frontend/admin-management/src/views/DepartmentManagementView.vue`

- [ ] **Step 1: `saveDept()` 接入 API**

  使用 `useDepartments().save()`。

- [ ] **Step 2: `toggleDeptStatus()` 接入 API**

  使用 `useDepartments().toggleStatus()`。

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 4.5: 药品管理视图接入保存/状态 API

**Files:**
- Modify: `frontend/admin-management/src/views/DrugManagementView.vue`

- [ ] **Step 1: `saveDrug()` 接入 API**

  使用 `useDrugs().save()`。

- [ ] **Step 2: `toggleDrugStatus()` 接入 API**

  在 `useDrugs.ts` 中添加 `toggleStatus` 方法（目前缺失）或直接调用 `post('/api/admin/drug/status', data)`。

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 4.6: 排班管理视图接入 API

**Files:**
- Modify: `frontend/admin-management/src/views/ScheduleManagementView.vue`

- [ ] **Step 1: `saveSchedule()` 接入 API**

  使用 `useSchedules().save()`（需先修复其参数匹配 API 文档）。

- [ ] **Step 2: `toggleStatus()` 接入 API**

  使用 `useSchedules().toggleStatus()`（需先修复其参数签名）。

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 4.7: 系统配置视图接入 AI 配置 API

**Files:**
- Modify: `frontend/admin-management/src/views/SystemConfigView.vue`
- Create: `frontend/admin-management/src/composables/useAiConfig.ts`

**Problem:** 系统配置视图管理的是本地数据，完全不调用 AI 配置 API

- [ ] **Step 1: 创建 `useAiConfig` composable**

  ```typescript
  import { ref } from 'vue'
  import { get, post } from '@/api/client'
  
  export interface AiConfig {
    rag: { enabled: boolean; syncOnStartup: boolean; topK: number }
    llm: { enabled: boolean; baseUrl: string; apiKeyMasked: string; model: string; timeoutSeconds: number }
    embedding: { baseUrl: string; apiKeyMasked: string; model: string; timeoutSeconds: number }
    chroma: { baseUrl: string; collectionName: string }
  }
  
  export function useAiConfig() {
    const config = ref<AiConfig | null>(null)
    
    async function fetch() {
      const res = await get<any>('/api/admin/ai-config')
      config.value = res
    }
    
    async function save(data: any) {
      return post('/api/admin/ai-config/save', data)
    }
    
    return { config, fetch, save }
  }
  ```

- [ ] **Step 2: 重构 SystemConfigView 从 API 加载/保存配置**

  将视图中的本地 `config` 对象改为使用 `useAiConfig()`。

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 4.8: RbacRolesView 接入菜单/权限分配 API

**Files:**
- Modify: `frontend/admin-management/src/views/RbacRolesView.vue`

- [ ] **Step 1: `confirmMenuAssign()` 接入 API**

  调用 `POST /api/admin/rbac/role/assign-menus`。

- [ ] **Step 2: `confirmPermissionAssign()` 接入 API**

  调用 `POST /api/admin/rbac/role/assign-permissions`。

- [ ] **Step 3: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 4.9: DevicesView 修复 changeDeviceStatus 参数

**Files:**
- Modify: `frontend/admin-management/src/views/DevicesView.vue`

- [ ] **Step 1: 修复 `changeDeviceStatus` 参数**

  ```typescript
  function changeDeviceStatus(device: Device, status: DeviceStatus) {
    changeStatus({ deviceId: device.deviceId, status })
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

---

## Phase 5: Composable 函数签名修复

### Task 5.1: 修复 useUsers 中的 toggleUserStatus 参数

**Files:**
- Modify: `frontend/admin-management/src/composables/useUsers.ts`

**Problem:** 发送 `{ id, status }` 但 API 期望 `{ patientId, enabled }`

- [ ] **Step 1: 修复 toggleUserStatus**

  ```typescript
  async function toggleUserStatus(data: { patientId: number; enabled: boolean }) {
    return post('/api/admin/patient/status', data)
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 5.2: 修复 useSchedules 中的 toggleStatus 参数

**Files:**
- Modify: `frontend/admin-management/src/composables/useSchedules.ts`

**Problem:** 发送 `{ id: string; status: string }` 但 API 期望 `{ scheduleId: number; enabled: boolean }`

- [ ] **Step 1: 修复 toggleStatus**

  ```typescript
  async function toggleStatus(data: { scheduleId: number; enabled: boolean }) {
    return post('/api/admin/schedule/status', data)
  }
  ```

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

### Task 5.3: 修复 useDevices 中的 changeStatus 参数

**Files:**
- Modify: `frontend/admin-management/src/composables/useDevices.ts`

**Verify** 当前 `changeStatus` 的签名是否与 API doc `POST /api/admin/devices/status` 的 `{ deviceId, status }` 一致。

- [ ] **Step 1: 检查并修复 changeStatus 签名**

- [ ] **Step 2: Run build check**

  Run: `cd frontend/admin-management && npx vue-tsc --noEmit 2>&1 | head -20`

---

## 优先级总览

| 优先级 | Task | 影响 |
|--------|------|------|
| **P0 紧急** | 3.7 ScheduleManagementView 全部字段不匹配 | 排班页面完全空显示 |
| **P0 紧急** | 3.5 DrugManagementView `form.value.name` 错误 | 无法新增/编辑药品 |
| **P0 紧急** | 3.13 StatisticsDoctorsView `consultationCount` | 医生排行表列为空 |
| **P0 紧急** | 3.14 StatisticsVisitsView 使用随机假数据 | 趋势图完全无数据 |
| **P0 紧急** | 3.9 KnowledgeBaseView `row.summary` 不存在 | 摘要列全部为空 |
| **P1 高** | 3.15 LoginView 跳过 API | 无法真实登录 |
| **P1 高** | All Phase 1 types 修复 | 类型安全底线 |
| **P1 高** | 3.10 NotificationTemplatesView 大小写过滤 | 筛选不生效 |
| **P1 高** | 3.8 AiLogsView `row.summary` 和 `row.error` | 搜索和错误显示失效 |
| **P2 中** | All Phase 4 views 接入 save/status API | 数据不持久化 |
| **P2 中** | 3.11/3.12 DeviceMaintenance/Usage 字段名 | 表格数据显示为空 |
| **P2 中** | 4.9 DevicesView changeDeviceStatus 参数 | 发送冗余数据 |
| **P3 低** | 3.2 UserManagementView 移除无关角色列 | UI 准确性 |
| **P3 低** | 5.x Composable 函数签名修复 | API 兼容性 |

---

## 执行建议

**推荐按 P0 → P1 → P2 → P3 的顺序逐步推进。** 每个 Phase 1 的类型修正是后续所有 Phase 3 视图修复的前提，建议先完成 Phase 1（可并行执行 Task 1.1-1.16 中的类型修改），再进行 Phase 3 的视图模板修复。
