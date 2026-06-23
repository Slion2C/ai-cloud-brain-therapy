# 患者端前端对齐 API 文档 — 变更记录与差异说明

> 更新时间：2026-06-23  
> 依据：`docs/api/patient-api.md`（患者端 API 文档）

## 变更摘要

### 1. TypeScript 类型 (`src/types/index.ts`)
- **新增** 完整 API 响应类型：`CaptchaSendResponse`, `LoginResponse`, `HomeSummary`, `HealthTrendItem`, `ConsultChatResponse`, `TriageConsultResponse`, `TriageResult`, `Department`, `Doctor`, `QueueEstimate`, `RegistrationInfo`, `RegistrationDetail`, `CancelRegistrationResponse`, `MedicalRecordSummary`, `MedicalRecordDetail`, `PrescriptionSummary`, `PrescriptionDetail`, `ExamResultSummary`, `ExamResultDetail`, `LabResultSummary`, `LabResultDetail`, `HealthAdvice`, `NotificationListResponse`, `MarkNotificationReadResponse`
- **移除** 不再使用的 `PatientInfo` 字段（`idCard`, `avatar`）— API 返回的患者信息使用 `id`, `username`, `name`, `gender`, `age`, `phone`, `allergyHistory`, `pastHistory`, `currentMedication`

### 2. API Client (`src/api/client.ts`)
- 保留原架构，无需变更

### 3. Mock Handlers (`src/api/mockHandlers.ts`)
- **移除** 不存在的端点：`GET /api/patient/remember-password`, `POST /api/triage/submit`, `GET /api/triage/steps`, `GET /api/depts`, `GET /api/departments/categories`, `GET /api/doctors`, `POST /api/registration`, `POST /api/health-advice/generate`
- **新增** 端点：`POST /api/auth/captcha/verify`, `POST /api/patient/register`, `GET /api/patient/info`, `PUT /api/patient/info`, `GET /api/patient/home/summary`, `GET /api/patient/health-trend`, `POST /api/ai/consult/chat`, `POST /api/triage/consult`, `POST /api/ai/health-advice/generate`
- **修正** 所有端点的响应数据结构对齐 API 文档字段名和类型

### 4. Composables

| Composable | 变更 |
|---|---|
| `useAuth.ts` | 移除 `getRememberedPassword()`；新增 `register()`, `getPatientInfo()`, `updatePatientInfo()` |
| `useTriage.ts` | 完全重写：移除 step-by-step 分诊流程，简化为 `consultChat()`, `confirmTriage()`, `getTriageResult()` |
| `useRegistration.ts` | 修复 `getQueueEstimate(doctorId, visitDate, timeSlot)` 签名；重命名 `getDoctorListByDept` → `getDoctorList`；新增 `getRegistrationList()`, `cancelRegistration()` |
| `useHealth.ts` | 修复 `generateAdvice(focus?)` 路径为 `/api/ai/health-advice/generate`；新增 `getHealthTrend()`, `getHomeSummary()` |
| `useRecords.ts` | 路径全部验证通过，仅微调参数命名规范 |

### 5. Views

| View | 变更 |
|---|---|
| `LoginView.vue` | 移除"记住密码"功能（后端无此接口）；移除 `loadRememberedPassword` 及相关函数 |
| `RegisterView.vue` | 完全重写：加入全部注册字段（用户名、姓名、手机、密码、性别、年龄、过敏史、既往史、当前用药），接入 `POST /api/patient/register` |
| `HomeView.vue` | 接入 `GET /api/patient/home/summary` 动态数据替代硬编码 Mock |
| `TriageView.vue` | 完全重写：移除 step-by-step 多轮对话，替换为自由输入症状 → AI 返回推荐科室和医生的简化流程 |
| `TriageResultView.vue` | 字段映射对齐 `TriageResult` 类型（`recommendedDepartment`, `recommendedDoctor`, `riskLevel`, `basis`, `attention`） |
| `RegistrationView.vue` | 修复 `getQueueEstimate` 调用签名；修正 `createRegistration` 请求字段（`visitTime` 替代 `timeSlot`） |
| `RegistrationDetailView.vue` | 字段映射对齐 `RegistrationDetail` 类型（`queueNo`, `clinicRoom`, `registrationNo`, `statusText` 替代旧的非标准字段） |
| `RecordsView.vue` | 改用 `useRegistration` composable；字段映射对齐 `RegistrationInfo` |
| `TestResultsView.vue` | 修复字段映射（`resultId`, `itemName`, `createdAt`, `resultSummary` 对齐 API 响应） |
| `ProfileView.vue` | 接入 `GET /api/patient/info` 获取患者真实资料 |
| `HealthTrendsView.vue` | 完全重写：接入 `GET /api/patient/health-trend` API |
| `LifestyleView.vue` | 修复 `HealthAdvice` 类型映射（字符串字段而非数组） |

---

## ⚠️ 原型设计与 API 不一致的记录

以下是在对齐过程中发现的**原型设计与 API 文档不匹配**的问题，需要决策是否修改原型或提出后端需求：

### 1. AI 分诊流程 — 重大差异

| 原型设计 | API 文档 | 影响 |
|---|---|---|
| 多轮步骤式分诊（9 个预定义问题，阶段侧边栏） | `POST /api/ai/consult/chat` 单次对话接口，一次输入症状即返回推荐科室 | **原型已简化**：改为自由输入文本框，AI 单次响应 |
| `GET /api/triage/steps` 获取分诊步骤 | 后端无此接口 | 已移除依赖 |
| `GET /api/depts` 获取科室列表 | 后端仅提供 `GET /api/department/list` | 已使用正确接口 |
| 分诊阶段指示器（症状描述→病史采集→程度评估） | API 不返回阶段信息 | 已移除阶段指示器 |
| 疼痛选择器（0-10 数字选择） | API 不支持结构化选项选择 | 已移除疼痛选择器 |

### 2. 登录/注册

| 原型设计 | API 文档 | 影响 |
|---|---|---|
| "记住密码"功能 + `POST /api/patient/remember-password` | 后端无此接口，API 文档未定义 | **已移除记住密码功能** |
| 注册页收集身份证号（`idCard`） | 注册接口不需要身份证号 | **已移除身份证号字段**，改为 API 注册字段（username, password, name, phone, gender, age, allergyHistory, pastHistory, currentMedication） |

### 3. 挂号

| 原型设计 | API 文档 | 影响 |
|---|---|---|
| `GET /api/departments/categories` 分类科室 | `GET /api/department/list` 返回平铺科室列表 | 已使用正确接口；取消按分类展示 |
| `GET /api/doctors` 带 `dept` 参数 | `GET /api/doctor/list` 带 `departmentId` 参数 | 已修正 |
| `GET /api/registration/queue-estimate?departmentId=X` | `GET /api/registration/queue-estimate?doctorId=X&visitDate=Y&timeSlot=Z` | 已修正（需要医生 ID，不能只按科室估算） |
| `POST /api/registration` 创建挂号 | `POST /api/registration/create` | 已修正 |
| 创建挂号请求包含 `timeSlot` | 使用 `visitTime` | 已修正 |
| 创建挂请求包含 `symptomDescription` | 无此字段 | 已移除 |
| 挂号详情 `floor`, `room`, `estimatedWaitMinutes`, `timeSlot` | `clinicRoom`（合并楼层+诊室）、`visitTime`、`queueNo` | 已修正字段映射 |
| `deptCategories` mock 数据展示分类 | API 平铺返回，不再向下钻取子类型 | 已简化科室选择界面 |

### 4. 首页

| 原型设计 | API 文档 | 影响 |
|---|---|---|
| 健康概览硬编码（症状改善 30%、4 个指标） | `GET /api/patient/home/summary` 返回 patientName, pendingRegistrationCount, latestRegistration, latestMedicalRecord, latestPrescription | 已使用真实 API 数据，但概览指标比原型少 |
| 英雄区排队显示器显示"当前排队 A023" | API 返回 `queueNo` 字段 | 已适配 |
| 就诊动态硬编码三条记录 | API 提供 latestMedicalRecord, latestPrescription | 已适配 |

### 5. 检查/检验结果

| 原型设计 | API 文档 | 影响 |
|---|---|---|
| `filter(isRealClinicalResult)` 过滤模拟数据 | API 返回的结果可能不包含 `source` 字段 | **已移除过滤逻辑**，直接展示数据 |
| 字段 `examItem`, `examTime`, `labItemName`, `labTime` | `itemName`, `createdAt` | 已修正 |

### 6. 健康建议

| 原型设计 | API 文档 | 影响 |
|---|---|---|
| `POST /api/health-advice/generate` | `POST /api/ai/health-advice/generate` | 已修正 |
| `health-advice/latest` 返回 `advice` 字符串字段 | 返回 `dietAdvice`, `exerciseAdvice`, `lifestyleAdvice`, `followUpReminder` 四个独立字符串 | 已修正 |
| 不可用的原型页面 `RecommendationsView.vue` | 无对应 API | 保留原型页面，未在路由中使用 |

### 7. 通知

| 原型设计 | API 文档 | 影响 |
|---|---|---|
| `GET /api/notifications` 返回 `{ messages: [], unreadCount: 0 }` | 返回 `{ unreadCount: 2, items: [...] }` | 已修正 |
| `POST /api/notifications/*` | `POST /api/notifications/{id}/read` | 已修正 |

---

## 未来需要跟进

1. **SSE 流式接口尚未实现**：`POST /api/ai/consult/chat/stream` 和 `POST /api/ai/health-advice/generate/stream` 需要在前端实现 SSE 客户端解析
2. **WebSocket 通知客户端**：`notificationSocket.ts` 已实现 STOMP 协议，但视图层还未完全接入
3. **`RecommendationsView.vue`**：未在路由中使用，如需要应根据产品需求决定开发或移除
