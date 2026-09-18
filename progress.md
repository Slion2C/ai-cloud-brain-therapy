# AI 智慧云脑诊疗平台 · 迁移进度

**最后更新**: 2026-09-14
**当前分支**: `master`
**活跃功能**: 问诊转写实时角色划分（AOSC 思路）— 已完成

## 最新变更 (2026-09-14)

**feat-realtime-role-diarization**: 借鉴 NVIDIA Streaming Sortformer 的 AOSC（到达顺序说话人缓存）设计模式，在门诊工作台的问诊转写面板实现流式角色划分。

- **背景约束**：阿里云百炼 `qwen3-asr-flash-realtime` 只返回文字、不返回声学说话人特征；paraformer-realtime-v2 也不支持原生 diarization。真正的 Sortformer 需要声学 embedding，暂无法直接接入。
- **本次实现**：沿用 SOTA 的 AOSC 概念，把声学分类换成已有 `SpeakerAttributionService`（LLM 文本分类）。ASR 每次 commit 一段就立即触发一次分类，带最近 3 段上下文送 LLM 判断，仅写入新段。医生随时可点击 chip 覆盖。
- **改动**：`views/OutpatientWorkbench.vue`（+40 行）+ `components/consultation/ChatPanel.vue`（+30 行 + CSS）。零后端改动、零新 API。
- **验证**：`npm run build` 通过（OutpatientWorkbench chunk 49.40 kB / gzip 16.85 kB）。既有 `__tests__/` TS 错误与本次无关。

## 项目状态概览

| 子项目 | 语言 | UI 库 | TypeScript | Element Plus | Mock 拦截器 | API 文档对齐 |
|--------|------|-------|-----------|-------------|------------|-------------|
| doctor-workstation | TS | EP + 自定义 | ✅ | ✅ 表格/表单/弹窗 | ✅ | ✅ |
| admin-management | TS | EP + 自定义 | ✅ | ✅ 全域 | ✅ 所有端点 | ✅ 全部 23 域 |
| ai-cloud-brain-therapy | TS | EP + 自定义 | ✅ | ✅ 安装/登录 | ✅ | ✅ |
| landing-page | JS | 自定义 | ⏳ 仅基础 | — 暂不迁移 | — | — |

## 当前状态 (Current State)

### What's Done
- [x] **feat-admin-mock-api-alignment**: 管理端全量 API 对齐（见下方详情）
- [x] **原型分支合并到 master**: 58 个冲突解决，master 已同步远程
- [x] **所有此前完成的功能**（feat-ts-setup 至 feat-admin-system-config-extension）

### Admin Mock API Alignment 详情

| 阶段 | 任务数 | 内容 |
|------|--------|------|
| Phase 1 — 类型定义 | 16 | 全部 30+ 接口字段名对齐 API 文档（RbacRole/Menu/Permission、AdminUser/Account、Doctor、Department、Drug、ExamItem/LabItem、Schedule、AiLog、NotificationTemplate/AuditLog、KnowledgeEntry、StatisticsOverview/DoctorRanking/DepartmentStats） |
| Phase 2 — Mock 处理器 | 2 | 11 个端点输出字段对齐；修复 NaN 回退；添加缺失 maintenance/list 端点 |
| Phase 3 — 视图字段 | 15 | 25+ 视图模板/脚本字段引用修复（含 P0: ScheduleManagementView 全字段错误、DrugManagementView form.name→drugName、LoginView 连接 API 等） |
| Phase 4 — API 集成 | 9 | RBAC 视图/用户/医生/科室/药品/排班/系统配置接入真实 save/status API 调用 |
| Phase 5 — Composable 签名 | 3 | `toggleUserStatus`、`toggleStatus` 参数对齐 API 文档 |

### What's In Progress
—（等待下一个任务）

### What's Next
1. **doctor-workstation 构建修复**: `setRole` 未导出（预存问题）
2. **剩余类型错误**: HomeView（旧 StatisticsOverview 字段）、RbacViews（旧字段引用）、SystemConfigView（`id`→`departmentId`）

### AI 分诊交互优化 + 医生名片（2026-06-27）

- **TriageView.vue**: 内联分诊结果卡片升级，含完整医生名片（头像、姓名、职称、科室标签、星级评分、从业年数、号源余量），确认/挂号按钮均在聊天窗口内完成
- **useTriage.ts**: 传递 `recommendedDoctorTitle/Specialty/Rating/Years/Available` 到 extras
- **mockHandlers.ts**: AI 分诊接口从 `mockDoctors` 中选取真实医生数据返回
- **types/index.ts**: `ConsultChatResponse` 新增可选医生详情字段
- **交互流程**: 3 次页面跳转（聊天→结果→挂号）→ 2 次（聊天内确认→挂号）

### AI 处方审核功能（2026-06-27）

- **PrescriptionView.vue**: 新增"AI 处方审核"按钮 + 异步审核面板（风险等级徽章/药物相互作用/过敏风险/审核建议），审核结果通过 sessionStorage 持久化，医生可离页后回来查看
- **mockHandlers.ts**: `POST /api/prescription/check` 模拟药物相互作用和过敏风险检测
- **流程图**: 填写处方 → AI 处方审核 → 查看审核结果 → 确认提交/返回修改

## 本次会话完成的修改

### Plan E: 管理端 API 对齐（2026-06-27）

**14 个 commits，31 个文件变更**

### 管理端患者管理处方记录修复（2026-07-03）

**问题**: 管理员端查看患者处方记录时，数据不匹配（扁平结构，药物字段与后端不兼容），且无法查看处方包含的药品详情。

**根因**:
- 前端 `PatientPrescription` 类型定义了 `drugName`/`specification`/`dosage`/`quantity` 等药品级字段，但后端 `PatientPrescriptionResponse` 返回的是处方级数据（prescriptionNo/diagnosis/drugSummary/status），字段完全不一致
- 表格将处方编号和单种药品铺平在同一行展示，一片方含多种药时数据重复混乱
- 无"查看详情"入口，无法展开查看处方内的全部药品明细

**修改的文件（15 个，+574 / -46 行）**:

前端（5 个）:
- `types/index.ts`: 新增 `PrescriptionItem` 接口；`PatientPrescription` 改为处方级结构（prescriptionId/prescriptionNo/diagnosis/doctorName/items[]）
- `mock/patients.ts`: 重构 mock 数据为处方级结构（每个处方含多药品明细，含诊断/科室/医生职称信息）
- `api/mockHandlers.ts`: 更新处方列表 mock；新增 `GET /api/admin/prescriptions/{prescriptionId}/detail` mock
- `composables/useUsers.ts`: 新增 `fetchPrescriptionDetail` 方法
- `views/UserManagementView.vue`: 处方 Tab 改为单行每处方（编号/诊断/医生/药品数/状态/操作），新增"查看详情"按钮 + 药品详情弹窗（含用量/频次/用法/备注）

后端（4 个）:
- `InternalPrescriptionSummary.java`: 新增 `doctorName`、`drugSummary`（自动拼接前5种药品名）
- `InternalPrescriptionController.java`: 新增 `GET /internal/prescriptions/{prescriptionId}/detail` 返回带 items 的完整处方详情
- `PrescriptionInternalClient.java`: `PrescriptionSummary` 新增 `doctorName`/`drugSummary`；新增 `PrescriptionDetail/PrescriptionDetailItem` 记录和 `prescriptionDetail()` 方法
- `AdminManagementController.java`: `PatientPrescriptionResponse` 映射 `doctorName`/`drugSummary`；新增 `PrescriptionDetailResponse`/`PrescriptionDetailItemResponse` DTO 和 `GET /api/admin/prescriptions/{prescriptionId}/detail` 接口

- 类型定义层：types/index.ts 全部 30+ 接口字段名重写
- Mock 层：mockHandlers.ts 全部端点输出字段对齐 + 新增 maintenance/list 端点
- 视图层：25+ 视图模板/脚本字段引用修复
- API 连接层：RBAC/用户/医生/科室/药品/排班/系统配置/登录全部接入真实 API 调用
- 工程清理：删除 `router/index.js` 和 `main.js` 旧版残留文件

## 完成证据

- [x] npm run build 通过（admin-management 构建成功）
- [x] 27 条路由全部注册（修复旧版 index.js 导致的 404 问题）
- [x] Playwright 浏览器验证通过（/lab-items 等页面正常加载）
- [x] master 已合并并推送远程

## 下次会话建议

修复 doctor-workstation 的 `setRole` 模块导入错误，然后处理 admin-management 剩余的 15 个 TypeScript 类型错误。

## 维保记录页面 BUG 修复（2026-06-29）

**问题**: 维保记录页面无法显示数据和保存记录

**4 个根因及修复**:

1. **[致命] `useDeviceMaintenance().fetch()` 未正确提取响应数据** (`useDevices.ts:64`)
   - `items.value = res ?? []` → 直接将响应对象赋给 items，表格无数据
   - 修复: `items.value = (Array.isArray(res.data) ? res.data : res.items) ?? []`

2. **[保存] Mock save handler 字段名不匹配** (`mockHandlers.ts:495-505`)
   - 使用旧名 `type`/`handler`/`happenedAt`，前端发送的是 `maintenanceType`/`operatorName`/`maintenanceTime`
   - 修复: 字段名对齐

3. **[保存] Mock save 未持久化到数据数组**
   - 仅返回响应不推入 `mockDeviceMaintenanceRecords`，重新获取列表不显示新记录
   - 修复: `unshift(newRecord)`

4. **[保存] `saveItem()` 未 await + 未刷新列表** (`DeviceMaintenanceView.vue:148`)
   - 缺失 `await` 和保存后的 `fetchRecords()`
   - 修复: 改为 async，保存后刷新列表

5. **[展示] Mock list handler 缺少 `cost`/`createdAt` 字段映射**
   - `cost.toLocaleString()` 因 undefined 抛错
   - 修复: 添加到映射

**验证**: `npm run build` 通过
