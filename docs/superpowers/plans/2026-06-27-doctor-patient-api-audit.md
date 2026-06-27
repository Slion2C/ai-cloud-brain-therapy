# 医生工作站 & 患者端 API 集成审计计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 审计医生工作站 (`doctor-workstation`) 和患者端 (`ai-cloud-brain-therapy`) 的 mock API 与视图集成完整性，修复字段不匹配和功能缺失。

**Architecture:** 按子系统分两个独立阶段推进：医生站（问题严重，大部分视图绕过 API）→ 患者端（基础较好，少量字段不匹配）。每个阶段先修复类型/Mock/Composable 基础设施，再修复视图。

**Tech Stack:** Vue 3 + TypeScript + Element Plus + Vite

## Global Constraints

1. 删除所有与 `.ts` 版本并存的遗留 `.js` 文件（如 `router/index.js`、`main.js`、composables 的 `.js` 副本）
2. 视图应通过 composable 调用 API，不直接导入 `mockData.js`
3. mock 数据源统一：`mockHandlers.ts` 是唯一 mock 数据源，`mockData.js` 逐步废弃
4. 构建验证：`npm run build` 必须通过；`vue-tsc --noEmit` 零新错误
5. 路径格式遵循 `docs/api/{doctor|patient}/`（若无独立 API 文档，需创建）

---

## Phase 0: 先行清理（两个子系统共用）

### Task 0.1: 删除遗留 .js 文件（医生端）

**Files:**
- Delete: `frontend/doctor-workstation/src/router/index.js`
- Delete: `frontend/doctor-workstation/src/composables/useRole.js`
- Delete: `frontend/doctor-workstation/src/api/client.d.ts` (已过时，签名不符)

**Verify:** `cd frontend/doctor-workstation && npm run build`

- [ ] **Step 1: 删除上述 3 个文件**

```bash
rm frontend/doctor-workstation/src/router/index.js
rm frontend/doctor-workstation/src/composables/useRole.js
rm frontend/doctor-workstation/src/api/client.d.ts
```

- [ ] **Step 2: 验证构建**

Run: `cd frontend/doctor-workstation && npm run build 2>&1 | tail -5`

### Task 0.2: 删除遗留 .js 文件（患者端）

**Files:**
- Delete: `frontend/ai-cloud-brain-therapy/src/router/index.js`
- Delete: `frontend/ai-cloud-brain-therapy/src/main.js`
- Delete: `frontend/ai-cloud-brain-therapy/src/composables/useAuth.js`
- Delete: `frontend/ai-cloud-brain-therapy/src/composables/useTriage.js`
- Delete: `frontend/ai-cloud-brain-therapy/src/composables/useAppointment.js`

- [ ] **Step 1: 删除文件**

```bash
rm frontend/ai-cloud-brain-therapy/src/router/index.js
rm frontend/ai-cloud-brain-therapy/src/main.js
rm frontend/ai-cloud-brain-therapy/src/composables/useAuth.js
rm frontend/ai-cloud-brain-therapy/src/composables/useTriage.js
rm frontend/ai-cloud-brain-therapy/src/composables/useAppointment.js
```

- [ ] **Step 2: 验证构建**

Run: `cd frontend/ai-cloud-brain-therapy && npm run build 2>&1 | tail -5`

### Task 0.3: 清理 useAppointment.ts（患者端，死代码）

**Files:**
- Delete: `frontend/ai-cloud-brain-therapy/src/composables/useAppointment.ts`

**Reason:** 此 composable 路径不匹配（调用 `/api/departments/categories` 而非 `/api/department/list`），且无任何视图导入它。`RegistrationView.vue` 使用正确的 `useRegistration.ts`。

- [ ] **Step 1: 删除文件**

```bash
rm frontend/ai-cloud-brain-therapy/src/composables/useAppointment.ts
```

- [ ] **Step 2: 验证无导入断裂**

Run: `grep -r "useAppointment" frontend/ai-cloud-brain-therapy/src/ --include="*.ts" --include="*.vue"` → 无结果

---

## Phase 1: 医生工作站集成审计

### 当前状态总结

| 维度 | 状态 |
|------|------|
| Composables → client.ts → mockHandlers | ✅ 9 个 composable，33+ 端点覆盖 |
| 视图接入 API | ❌ 大部分视图绕过 composable，直接使用 `mockData.js` |
| 类型定义 | ✅ 新旧类型并存，部分视图使用旧类型 |
| Mock 数据一致性 | ❌ `mockHandlers.ts` 和 `mockData.js` 数据不同源 |
| 路径格式对齐 | ⚠️ 无独立 docs/api/doctor/ 文档目录 |

### 视图接入优先级

**P0（核心流程，需立即修复）：**
- `OutpatientWorkbench.vue` — 门诊工作台，核心业务
- `PrescriptionView.vue` — 处方开立
- `MedicalHistoryView.vue` — 病历查看

**P1（辅助流程）：**
- `ConsultationRecordView.vue` — 会诊记录
- `OrderCreateView.vue` / `ExamOrderCreateView.vue` / `LabOrderCreateView.vue` — 开单
- `OutpatientConfirmView.vue` — 就诊确认

**P2（药房流程）：**
- `PharmacyDispenseView.vue` — 发药
- `PharmacyReturnView.vue` — 退药
- `PharmacyInventoryView.vue` — 库存

**P3（检查/检验医生流程）：**
- `ExamDoctorOrdersView.vue` / `ExamDetailView.vue` / `LabDoctorOrdersView.vue` 等

### Task 1.1: 修复 OutpatientWorkbench.vue（P0）

**Files:**
- Modify: `frontend/doctor-workstation/src/views/OutpatientWorkbench.vue`

**Problem:** 视图直接导入并使用 `mockPatients`、`mockOrders`、`EXAM_CATEGORIES`、`LAB_CATEGORIES` 全部来自 `mockData.js`，完全不调用 API。

**Required changes:**
- 移除 `import { mockPatients, mockOrders, EXAM_CATEGORIES, LAB_CATEGORIES } from '@/data/mockData'`
- 引入 `useDoctorPatient().fetchDoctorPatientQueue()` 获取患者列表
- 引入 `useDoctorOrder().fetchExamItems()`、`fetchLabItems()` 获取项目列表
- 引入 `useDoctorConsultation().saveConsultation()` 保存会诊
- 修改本地数据操作改为 API 调用

- [ ] **Step 1: 移除 mockData 导入，接入患者队列 API**

  用 `useDoctorPatient().fetchDoctorPatientQueue()` 替换 `mockPatients`

- [ ] **Step 2: 接入检查/检验项目 API**

  用 `useDoctorOrder().fetchExamItems()` / `fetchLabItems()` 替换 `EXAM_CATEGORIES` / `LAB_CATEGORIES`

- [ ] **Step 3: 接入会诊保存 API**

  用 `useDoctorConsultation().saveConsultation()` 替换本地数据操作

- [ ] **Step 4: 验证构建**

  Run: `cd frontend/doctor-workstation && npm run build 2>&1 | tail -10`

### Task 1.2: 修复 PrescriptionView.vue（P0）

**Files:**
- Modify: `frontend/doctor-workstation/src/views/PrescriptionView.vue`

**Problem:** 使用 `mockPatients` 本地数据，不调用 `checkPrescription()` 和 `createPrescription()` API。

- [ ] **Step 1: 接入处方审核和创建 API**

  - 移除 `import { mockPatients } from '@/data/mockData'`
  - 引入 `useDoctorPrescription().checkPrescription()` 替代本地 AI 检查逻辑
  - 引入 `useDoctorPrescription().createPrescription()` 替代本地 `push` 操作

- [ ] **Step 2: 验证构建**

  Run: `cd frontend/doctor-workstation && npm run build 2>&1 | tail -10`

### Task 1.3: 修复 MedicalHistoryView.vue（P0）

**Files:**
- Modify: `frontend/doctor-workstation/src/views/MedicalHistoryView.vue`

**Problem:** 使用 `mockPatients` 本地数据，`onMounted` 不调用 `fetchDoctorMedicalRecords()`。

- [ ] **Step 1: 接入病历列表 API**

  - 移除 `import { mockPatients } from '@/data/mockData'`
  - 在 `onMounted` 中调用 `useDoctorConsultation().fetchDoctorMedicalRecords(patientId)`
  - 替换本地缓存操作为 API 驱动

- [ ] **Step 2: 验证构建**

  Run: `cd frontend/doctor-workstation && npm run build 2>&1 | tail -10`

### Task 1.4: 修复 ConsultationRecordView.vue（P1）

**Files:**
- Modify: `frontend/doctor-workstation/src/views/ConsultationRecordView.vue`

**Problem:** 使用 `mockPatients`，虚假 setTimeout API 调用。

- [ ] **Step 1: 接入会诊记录 API**

  - 移除 `mockPatients` 导入
  - 使用 `fetchDoctorPatientQueue()` 获取患者
  - 使用 `saveConsultation()` 和 `generateMedicalRecord()` 替代本地定时器

- [ ] **Step 2: 验证构建**

  Run: `cd frontend/doctor-workstation && npm run build 2>&1 | tail -10`

### Task 1.5:修复开单视图（P1）

**Files:**
- Modify: `frontend/doctor-workstation/src/views/OrderCreateView.vue`
- Modify: `frontend/doctor-workstation/src/views/ExamOrderCreateView.vue`
- Modify: `frontend/doctor-workstation/src/views/LabOrderCreateView.vue`

**Problem:** 使用 `EXAM_CATEGORIES` / `LAB_CATEGORIES` 本地 mock 数据。

- [ ] **Step 1: 接入项目和下单 API**

  替换 `EXAM_CATEGORIES` / `LAB_CATEGORIES` 为 `useDoctorOrder().fetchExamItems()` / `fetchLabItems()`
  替换本地 push 为 `useDoctorOrder().createExamOrder()` / `createLabOrder()`

- [ ] **Step 2: 验证构建**

  Run: `cd frontend/doctor-workstation && npm run build 2>&1 | tail -10`

### Task 1.6: 修复药房视图（P2）

**Files:**
- Modify: `frontend/doctor-workstation/src/views/PharmacyDispenseView.vue`
- Modify: `frontend/doctor-workstation/src/views/PharmacyReturnView.vue`
- Modify: `frontend/doctor-workstation/src/views/PharmacyInventoryView.vue`

**Problem:** 使用 `mockPrescriptions`、`mockInventory` 本地数据。

- [ ] **Step 1: 接入药房 API**

  替换本地数据为 `useDoctorPharmacy().fetchDispenseList()` / `confirmDispense()` / `fetchReturnList()` / `confirmReturn()` / `fetchInventory()` / `updateInventory()`

- [ ] **Step 2: 验证构建**

  Run: `cd frontend/doctor-workstation && npm run build 2>&1 | tail -10`

### Task 1.7: 修复检查/检验医生视图（P3）

**Files:**
- Modify: `frontend/doctor-workstation/src/views/ExamDoctorOrdersView.vue`
- Modify: `frontend/doctor-workstation/src/views/ExamDetailView.vue`
- Modify: `frontend/doctor-workstation/src/views/LabDoctorOrdersView.vue`
- (plus 7 other exam/lab views)

**Problem:** 使用 `mockOrders`、`mockPatients` 本地数据。

- [ ] **Step 1: 接入检查/检验 API**

  替换为 `useDoctorOrder().fetchExamDoctorOrders()` / `startExamOrder()` / `completeExamOrder()` 等

- [ ] **Step 2: 验证构建**

  Run: `cd frontend/doctor-workstation && npm run build 2>&1 | tail -10`

### Task 1.8: 创建医生端 API 文档索引

**Files:**
- Create: `docs/api/doctor/README.md`

**Reason:** 当前无独立 API 文档。`mockHandlers.ts` 是唯一参考源。

- [ ] **Step 1: 从 mockHandlers.ts 提取端点清单**

  扫描 `mockHandlers.ts` 中所有注册的端点，按领域归类

- [ ] **Step 2: 写 README.md**

  包含端点路径、方法、简要用途、请求/响应结构索引

---

## Phase 2: 患者端 API 集成审计

### 当前状态总结

| 维度 | 状态 |
|------|------|
| 视图接入 composable | ✅ 16/17 视图已接入，仅有 1 个视图硬编码 |
| 类型与 API 对齐 | ✅ 类型定义完整 |
| Mock handler 覆盖 | ✅ 全部端点有 mock |
| 视图字段不匹配 | ⚠️ 少量字段名不符（如 `statusLabel` vs `statusText`） |
| 路径格式对齐 | ⚠️ 无独立 docs/api/patient/ 文档目录 |
| 队列估计功能 | ⚠️ GET `queue-estimate` 的 query 参数在 mock 模式下无法正确传递 |

### Task 2.1: 修复 RecommendationsView.vue（唯一硬编码视图）

**Files:**
- Modify: `frontend/ai-cloud-brain-therapy/src/views/records/RecommendationsView.vue`

**Problem:** 三个数据对象（`visit`、`medItems`、`followup`）全部硬编码，使用 `setTimeout` 模拟加载。

- [ ] **Step 1: 接入健康建议 API**

  引入 `useHealth().getLatestAdvice()` 替代硬编码的 `visit`/`medItems`/`followup` 对象
  ```typescript
  import { useHealth } from '@/composables/useHealth'
  const { getLatestAdvice } = useHealth()
  const advice = ref<any>(null)
  onMounted(async () => {
    advice.value = await getLatestAdvice()
  })
  ```

- [ ] **Step 2: 更新模板绑定**

  将模板中的硬编码数据改为绑定 `advice` 对象字段

- [ ] **Step 3: 验证构建**

  Run: `cd frontend/ai-cloud-brain-therapy && npm run build 2>&1 | tail -10`

### Task 2.2: 修复视图中的字段名不匹配

**Files:**
- Modify: `frontend/ai-cloud-brain-therapy/src/views/records/MedicalRecordsView.vue`
- Modify: `frontend/ai-cloud-brain-therapy/src/views/records/PrescriptionsView.vue`
- Modify: `frontend/ai-cloud-brain-therapy/src/views/registration/RegistrationView.vue`
- Modify: `frontend/ai-cloud-brain-therapy/src/views/registration/RegistrationDetailView.vue`

**Known mismatches:**

| 视图 | 使用的字段 | API/类型中的字段 |
|------|-----------|----------------|
| MedicalRecordsView | `item.doctorTitle` | `MedicalRecordSummary` 无此字段 |
| PrescriptionsView | `reviewRiskLevel`、`reviewResult`、`reviewSuggestion` | `PrescriptionDetail` 无此字段 |
| RegistrationView | `queueEstimate.queueAheadCount`、`queueEstimate.estimatedStartTime` | `QueueEstimate` 有 `queueCount`、`estimatedWaitMinutes` |
| RegistrationDetailView | `detail.statusLabel` | `RegistrationDetail` 有 `statusText`（非 `statusLabel`） |

- [ ] **Step 1: 修复 MedicalRecordsView 中的 `doctorTitle`**

  替换为 API 中可用的字段（如 `doctorName`）或移除该列。

- [ ] **Step 2: 修复 PrescriptionsView 中的 `review*` 字段**

  检查 `PrescriptionDetail` 类型中可用的字段，更新模板绑定。

- [ ] **Step 3: 修复 RegistrationView 中的 `queueEstimate` 字段**

  将 `queueAheadCount` → `queueCount`，`estimatedStartTime` → `estimatedWaitMinutes`。

- [ ] **Step 4: 修复 RegistrationDetailView 中的 `statusLabel`**

  将 `statusLabel` → `statusText`（API 类型中的字段名）。

- [ ] **Step 5: 验证构建**

  Run: `cd frontend/ai-cloud-brain-therapy && npm run build 2>&1 | tail -10`

### Task 2.3: 修复 GET queue-estimate 的 query 参数传递

**Files:**
- Modify: `frontend/ai-cloud-brain-therapy/src/api/client.ts`
- And/or: `frontend/ai-cloud-brain-therapy/src/api/mockHandlers.ts`

**Problem:** `GET /api/registration/queue-estimate?doctorId=1&visitDate=...` 的 query 参数在 mock 模式下被丢弃。`apiRequest` 将 `options.body`（GET 请求为 `undefined`）传递给 handler，而非 URL query 参数。

- [ ] **Step 1: 修复 apiRequest 传递 query 参数给 mock handler**

  在 `apiRequest` 中，当 `useMock === true` 且为 GET 请求时，从 URL 提取 query 参数并以对象形式传递给 handler：
  ```typescript
  if (useMock) {
    const queryParams: Record<string, string> = {}
    const qIdx = path.indexOf('?')
    if (qIdx >= 0) {
      new URLSearchParams(path.slice(qIdx)).forEach((v, k) => { queryParams[k] = v })
      path = path.slice(0, qIdx)  // 去掉 query 再查找 handler
    }
    const handler = getMockHandler(method, path)
    const result = handler(body || queryParams)
    ...
  }
  ```

- [ ] **Step 2: 验证构建**

  Run: `cd frontend/ai-cloud-brain-therapy && npm run build 2>&1 | tail -10`

### Task 2.4: 创建患者端 API 文档索引

**Files:**
- Create: `docs/api/patient/README.md`

**Reason:** `mockHandlers.ts` 头部注释引用了 `docs/api/patient-api.md`，但该文件不存在。需要创建 API 文档索引。

- [ ] **Step 1: 从 mockHandlers.ts 和 types/index.ts 中提取端点清单**

  扫描端点路径、方法、请求/响应类型

- [ ] **Step 2: 写 README.md**

  包含：端点总览表、认证方式、通用响应格式

---

## 优先级总览

| 优先级 | Task | 影响 | 预计工时 |
|--------|------|------|---------|
| **P0** | 0.1-0.3 清理遗留 .js 文件 | 消除构建歧义和死代码 | 15min |
| **P0** | 1.1 OutpatientWorkbench 接入 API | **核心业务流程**当前完全绕过 API | 2h |
| **P0** | 1.2 PrescriptionView 接入 API | **处方开立**当前使用本地 mock | 1h |
| **P0** | 1.3 MedicalHistoryView 接入 API | **病历查看**不调用 API | 30min |
| **P1** | 1.4-1.5 会诊/开单视图接入 API | 辅助流程 | 1.5h |
| **P1** | 2.1 RecommendationsView 接入 API | 患者端唯一硬编码视图 | 30min |
| **P1** | 2.2 患者端字段名不匹配修复 | 4 个视图的显示错误 | 30min |
| **P1** | 2.3 queue-estimate query 参数修复 | Mock 模式下功能断裂 | 20min |
| **P2** | 1.6-1.7 药房/检查医生视图接入 API | 非核心流程 | 2h |
| **P3** | 1.8/2.4 创建 API 文档索引 | 文档完善 | 30min |
