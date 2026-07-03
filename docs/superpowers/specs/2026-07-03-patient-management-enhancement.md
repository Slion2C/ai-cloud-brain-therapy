# 管理端患者管理功能增强设计

> **版本**: v1.0 · 2026-07-03  
> **状态**: 已批准  
> **关联需求**: 管理员端需要丰富管理患者功能，支持患者基本档案、挂号信息、就诊记录以及历史诊疗信息管理，支持多条件查询和数据统计

---

## 1. 目标

将现有的 **用户管理**（`/users`）页面从简单的 CRUD 表格升级为功能完整的**患者管理**模块，提供：

- 患者详细档案管理（含过敏史、既往史等完整字段）
- 挂号信息查询（关联挂号记录）
- 就诊记录查询（关联病历记录）
- 历史诊疗信息概览
- 多条件组合搜索
- 患者数据统计看板

---

## 2. 设计思路

### 2.1 页面结构

采用 **主列表页 + 右侧抽屉详情页** 方案：

```
患者管理页（/users）
├── 统计卡片行（4 个 KPI 卡片）
├── 多条件搜索栏
├── 患者数据表格
└── 右侧抽屉（点击 "查看" 或患者行打开）
    ├── Tab 1: 基本档案（查看 + 编辑）
    ├── Tab 2: 挂号信息（只读表格）
    ├── Tab 3: 就诊记录（只读表格）
    └── Tab 4: 历史诊疗（处方+检查检验概览）
```

### 2.2 统计卡片行

| 指标 | 数据来源 | 说明 |
|------|----------|------|
| 总患者数 | `patient` 表 | 全部注册患者总数 |
| 本月新增 | `patient` 表 | 本月注册患者数 |
| 本月就诊人次 | `registration` 表 | 本月挂号且已就诊数 |
| 男女比例 | `patient` 表 | 男/女/未知 占比 |

### 2.3 搜索条件

| 条件 | 组件 | 说明 |
|------|------|------|
| 姓名/手机号 | `el-input` | 模糊搜索 |
| 性别 | `el-select` | 全部/男/女 |
| 年龄范围 | `el-input-number` 范围 | 最小值-最大值 |
| 状态 | `el-select` | 全部/启用/禁用 |
| 注册日期范围 | `el-date-picker`（范围模式） | |

### 2.4 表格列

| 列 | 含义 | 备注 |
|----|------|------|
| patientId | 患者 ID | |
| name | 姓名 | 加粗显示 |
| gender | 性别 | |
| age | 年龄 | |
| phone | 手机号 | |
| lastRegistration | 最近挂号时间 | 无则显示 "-" |
| lastVisit | 最近就诊时间 | 无则显示 "-" |
| regCount | 挂号总次数 | |
| enabled | 状态 | 启用/禁用标签 |
| 操作 | 查看 / 编辑 / 状态切换 | 查看打开抽屉 |

### 2.5 抽屉详情页（四个 Tab）

#### Tab 1: 基本档案

展示+编辑患者完整资料：

| 字段 | 类型 | 编辑支持 |
|------|------|----------|
| 用户名 | 只读 | 否（不可改） |
| 姓名 | 文本 | 是 |
| 手机号 | 文本 | 是 |
| 性别 | 选择（男/女） | 是 |
| 年龄 | 数字 | 是 |
| 过敏史 | 文本域 | 是 |
| 既往史 | 文本域 | 是 |
| 当前用药 | 文本域 | 是 |
| 注册时间 | 只读 | 否 |
| 状态 | 开关 | 是 |

#### Tab 2: 挂号信息

患者所有挂号记录表格：

| 列 | 说明 |
|----|------|
| 挂号编号 | registrationNo |
| 科室 | departmentName |
| 医生 | doctorName |
| 就诊日期 | visitDate |
| 时段 | timeSlot |
| 状态 | PENDING / IN_PROGRESS / COMPLETED / CANCELLED |
| 费用 | feeAmount |
| 支付方式 | paymentMethod |

#### Tab 3: 就诊记录

患者所有病历记录表格：

| 列 | 说明 |
|----|------|
| 就诊时间 | visitTime |
| 科室 | departmentName |
| 医生 | doctorName |
| 主诉 | chiefComplaint（截断显示） |
| 诊断 | diagnosis（截断显示） |
| AI 辅助 | aiGenerated 标签 |
| 操作 | "查看详情" 按钮 |

#### Tab 4: 历史诊疗

展示历史处方、检查检验结果概览（按时间倒序），作为未来扩展的容器。

---

## 3. 后端 API 设计

通过 admin-service facade 新增以下端点：

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/admin/patients` | 多条件分页查询患者列表 |
| GET | `/api/admin/patients/statistics` | 患者统计数据 |
| GET | `/api/admin/patients/{patientId}` | 患者详情（含完整档案） |
| GET | `/api/admin/patients/{patientId}/registrations` | 患者的挂号记录 |
| GET | `/api/admin/patients/{patientId}/medical-records` | 患者的就诊/病历记录 |
| PUT | `/api/admin/patients/{patientId}` | 更新患者档案 |

所有端点返回标准 `ApiResponse<T>` 格式：`{ code, message, data }`

---

## 4. 前端实现方案

### 4.1 类型扩展（`types/index.ts`）

新增接口：
- `PatientDetail` — 患者完整档案
- `PatientRegistration` — 挂号记录
- `PatientMedicalRecord` — 病历记录
- `PatientStatistics` — 统计数据

扩展现有 `AdminUser` 接口，增加 `gender`, `lastRegistration`, `lastVisit`, `regCount` 字段。

### 4.2 Composable（`composables/useUsers.ts`）

新增 `usePatientManagement()` composable，包含：
- `patients` / `loading` — 响应式数据
- `fetchPatients(params)` — 多条件查询
- `fetchPatientDetail(id)` — 获取患者详情
- `fetchPatientRegistrations(id)` — 挂号记录
- `fetchPatientMedicalRecords(id)` — 病历记录
- `fetchPatientStatistics()` — 统计数据
- `updatePatient(id, data)` — 更新档案
- `togglePatientStatus(id, enabled)` — 切换状态

### 4.3 Mock 数据（`mock/patients.ts`）

新增 12 条患者 mock 数据，包含完整的档案、挂号、病历、处方等关联数据。

### 4.4 Mock Handlers（`api/mockHandlers.ts`）

新增 6 个 handler，支持分页和过滤参数。

### 4.5 视图（`views/PatientManagementView.vue`）

完全重写现有 `UserManagementView.vue`，替换原有的 100 行简单模板为全面功能页面。

### 4.6 路由与导航

- 路由路径维持 `/users`（兼容现有链接）
- 导航名从 "用户管理" 改为 "患者管理"
- 更新 `AdminShell.vue` 侧边栏标签

---

## 5. 实施步骤

1. 更新类型定义（`types/index.ts`）— 添加所有新的患者相关接口
2. 创建 mock 数据文件（`mock/patients.ts`）— 丰富患者数据及关联数据
3. 更新 composable（`composables/useUsers.ts`）— 添加 `usePatientManagement()`
4. 添加 mock handlers（`api/mockHandlers.ts`）— 注册 6 个新端点 handler
5. 重写视图（`views/PatientManagementView.vue`）— 完整患者管理页面
6. 更新导航（`components/AdminShell.vue`）— 侧边栏标签改为"患者管理"

---

## 6. 非功能性约束

- 保持与现有 CRUD 页面的视觉一致性（content-header / section-card / filter-bar / table-wrapper）
- 所有 mock 数据可替换为真实 API
- 分页参数预留（当前 mock 层暂不实现，但接口签名预留 page/size）
- 不修改与本次功能无关的文件
