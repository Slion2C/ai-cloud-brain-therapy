# 医生工作站 — API 文档对齐记录

> 创建时间：2026-06-23
> 依据：`docs/api/doctor-api.md`

## 已完成对齐

| 层面 | 变更内容 |
|------|---------|
| **类型系统** | `types/index.ts` 完全重写，新增 50+ API 类型（DoctorInfo、WorkbenchResponse、QueuePatient、PatientDetailResponse、SaveConsultationRequest/Response、GenerateMedicalRecord、PrescriptionCheck/Create、ExamItem/LabItem、ExamOrder/LabOrder、ExamDoctor/LabDoctor 系列、Pharmacy 系列、FunctionCall 等） |
| **Mock 处理器** | `mockHandlers.ts` 完全重写，从 5 个处理器扩展到 **30+ 端点**全覆盖，支持通配符路径匹配（`/**`/`/*/`），添加 `console.group` 调试日志 |
| **API 客户端** | `client.ts` 移除 `// @ts-nocheck`，全部函数添加泛型类型标注，新增 `fetchDoctorTodayStatistics`、`functionCall`、`fetchExamDoctorOrders`/`fetchLabDoctorOrders` 等缺失端点，修复药房查询参数（`keyword` → `outpatientNo`/`prescriptionNo`/`patientName`）、交易类型参数（`type` → `transactionType`）、病历生成参数（补充 `registrationId`/`patientId`） |
| **Composable** | `useDoctorAuth` 新增 `fetchDoctorTodayStatistics`，`useDoctorConsultation` 新增，`useMedicalRecord` 重写为 API 驱动 |
| **视图** | `DashboardView.vue` API 驱动统计/最近患者/通知，`PatientListView.vue` API 驱动队列、添加 `lang="ts"`，`AppShell.vue` 动态医生信息、`lang="ts"` |

## 原型与 API 差异

### 字段名不一致

| 原型（旧） | API 文档（新） | 影响范围 |
|---|---|---|
| `Patient.id` | `QueuePatient.patientId` / `QueuePatient.registrationId` | PatientListView 模板字段全部更新 |
| `Patient.name` | `QueuePatient.patientName` | 同上 |
| `Patient.complaint` | `QueuePatient.chiefComplaint` | 同上 |
| `Patient.queNo` | `QueuePatient.queueNo` | 同上 |
| `Patient.risk` (high/mid/low) | `QueuePatient.riskLevel` (高风险/中风险/低风险) | 筛选与 CSS 类映射 |
| `Patient.status` (wait/treating/done) | `QueuePatient.status` (PENDING/IN_PROGRESS/COMPLETED) | 同上 |
| `Patient.allergy` | 可从 `PatientDetailResponse.patient.allergyHistory` 获取 | 需要进入详情页 |
| `ExamItem.id` | `ExamItem.itemId` | 检查项目选择 |
| `LabItem.id` | `LabItem.itemId` | 检验项目选择 |

### 药房参数变更

| 端点 | 原型 | API 文档 |
|---|---|---|
| `GET /api/pharmacy/dispense/list` | `?keyword=xxx` | `?outpatientNo=xxx&prescriptionNo=xxx&patientName=xxx` |
| `GET /api/pharmacy/return/list` | `?keyword=xxx` | `?outpatientNo=xxx&prescriptionNo=xxx&patientName=xxx` |
| `GET /api/pharmacy/transaction/list` | `?type=xxx` | `?transactionType=xxx` |

### 病历生成参数

| 接口 | 原型 | API 文档要求 |
|---|---|---|
| `POST /api/medical-record/generate` | 仅 `{ consultationId }` | `{ consultationId, registrationId, patientId }` |

### 未流式化的端点（流式 SSE 暂存为后续）

API 文档定义了下列 SSE 端点，当前 Mock 仅实现了同步版本，流式待后续：

- `POST /api/medical-record/generate/stream`
- `POST /api/prescription/check/stream`
- `POST /api/exam-order/exam-doctor/ai-interpret/stream`
- `POST /api/lab-order/lab-doctor/ai-interpret/stream`

### 视图层待迁移

以下视图仍使用 `@/data/mockData` 硬编码数据，后续可逐步迁移：

| 视图 | 当前状态 |
|---|---|
| `OutpatientWorkbench.vue` | 完全使用 mockPatients/mockOrders，需大量重构 |
| `PatientDetailView.vue` | 完全硬编码患者信息 |
| `PrescriptionView.vue` | 使用 mockPatients + mock AI 生成 |
| `ExamOrderCreateView.vue` | 使用 mockPatients |
| `ExamDoctorOrdersView.vue` | 使用 mockOrders/mockPatients |
| `PharmacyDispenseView.vue` | 使用 mockPrescriptions |
| `DispenseView.vue` | 同上 |
| `LabDoctorOrdersView.vue` | 使用 mockOrders/mockPatients |
| `ConsultationRecordView.vue` | 可能使用 mock 数据 |
| `MedicalHistoryView.vue` | 可能使用 mock 数据 |

## 后续任务

- [ ] OutpatientWorkbench.vue 迁移 — 最复杂的视图，需重构为 composable + API 调用
- [ ] 添加流式 SSE 端点支持（medical-record/generate/stream、prescription/check/stream 等）
- [ ] PatientDetailView.vue 迁移 — 使用 `fetchDoctorPatientDetail`
- [ ] PrescriptionView.vue 迁移 — 使用 `checkPrescription`/`createPrescription`
- [ ] 移除 `@/data/mockData.js` 的依赖（视图层迁移完成后）
