# AI 智慧云脑诊疗平台 — 前端测试用例文档

> **版本**：v2.0 · 2026-07-01  
> **覆盖范围**：前端 4 个子项目，50 个测试文件，353 个测试方法  
> **测试框架**：Vitest + Vue Test Utils + happy-dom + @vitest/coverage-v8  

---

## 1. 测试策略

| 层级 | 框架 | 覆盖内容 |
|------|------|---------|
| 单元测试 | Vitest | Composables、工具函数、API client、Mock Handlers |
| 组件测试 | Vue Test Utils + happy-dom | Vue 组件渲染、Props、事件 |
| 覆盖率 | @vitest/coverage-v8 | V8 引擎原生覆盖率采集 |

### 测试场景定义

| 场景 | 定义 | 示例 |
|------|------|------|
| ✅ 正常 | 输入合法参数，验证正确行为 | 登录 API 调用、角色切换、组件渲染 |
| ❌ 异常 | 非法参数或系统异常，验证正确处理 | 无效角色 ID、fetch 失败、404 响应 |
| 🔷 边界 | 临界值输入，验证边界行为 | 空字符串、空数组、null token、空查询结果 |

---

## 2. 患者端（ai-cloud-brain-therapy）

**测试文件**：18 个 | **测试方法**：87 个 | **全部通过** ✅

### 覆盖率

| 模块 | 分类 | 行覆盖率 | 目标 | 状态 |
|:-----|:----:|:-------:|:---:|:----:|
| composables | ⭐ 核心 | **100%** | 100% | ✅ |
| mock | ⭐ 核心 | **100%** | 100% | ✅ |
| config | 🔧 工具 | **100%** | ≥80% | ✅ |
| api/client.ts | ⭐ 核心 | 52% | 100% | 部分覆盖 |
| directives | 🔧 工具 | 70% | ≥80% | 部分覆盖 |

### 代表性用例

| 用例ID | 场景 | 测试文件 | 测试方法 | 预期结果 |
|--------|------|---------|---------|---------|
| TC-FE-001 | ✅ 正常 | `useAuth.test.ts` | sendCaptcha | postJson 传入正确手机号 |
| TC-FE-002 | ✅ 正常 | `useAuth.test.ts` | login | 调用 postJson + savePatientSession |
| TC-FE-003 | ✅ 正常 | `useTriage.test.ts` | consultChat | 发送消息、返回 AI 回复、更新状态 |
| TC-FE-004 | ❌ 异常 | `useTriage.test.ts` | consultChat failure | AI 接口失败→error 状态 |
| TC-FE-005 | ✅ 正常 | `useRegistration.test.ts` | getSchedules | 携带 departmentId+visitDate |
| TC-FE-006 | ✅ 正常 | `useRegistration.test.ts` | createRegistration | 正确调用 postJson |
| TC-FE-007 | ✅ 正常 | `useHealth.test.ts` | getLatestAdvice | 返回健康建议 |
| TC-FE-008 | ✅ 正常 | `useRecords.test.ts` | getMedicalRecordList | 返回病历列表 |
| TC-FE-009 | ✅ 正常 | `mockHandlers.test.ts` | 精确匹配路径 | POST /api/patient/login → 有 handler |
| TC-FE-010 | ✅ 正常 | `mockHandlers.test.ts` | 通配符匹配路径 | GET /api/doctor/5 → 有 handler |
| TC-FE-011 | 🔷 边界 | `api-client.test.ts` | getPatientToken | 无 token 返回 null |
| TC-FE-012 | ✅ 正常 | `api-client.test.ts` | savePatientSession | 持久化 token 和 patientInfo |
| TC-FE-013 | ✅ 正常 | `notificationSocket.test.ts` | 连接/断开 | 创建 WebSocket、安全断开 |
| TC-FE-014 | ✅ 正常 | `directives/animate.test.ts` | mounted | 设置 opacity/transform 样式 |
| TC-FE-015 | 🔷 边界 | `router.test.ts` | 路由解析 | /login 指向 Login 路由 |

---

## 3. 医生端（doctor-workstation）

**测试文件**：10 个 | **测试方法**：122 个 | **全部通过** ✅

### 覆盖率

| 模块 | 行覆盖率 | 函数覆盖率 | 状态 |
|:-----|:-------:|:---------:|:----:|
| composables | **96.66%** | **100%** | ✅ |

### 代表性用例

| 用例ID | 场景 | 测试文件 | 测试方法 | 预期结果 |
|--------|------|---------|---------|---------|
| TC-DOC-001 | ✅ 正常 | `useRole.test.ts` | 默认角色 | currentRole="doctor" |
| TC-DOC-002 | ✅ 正常 | `useRole.test.ts` | setRole 各角色 | 4 种角色 label 正确 |
| TC-DOC-003 | ❌ 异常 | `useRole.test.ts` | 无效角色 ID | 不改变当前角色 |
| TC-DOC-004 | ✅ 正常 | `useDoctorAuth.test.ts` | 委托登录 | 正确调用 doctorLogin |
| TC-DOC-005 | ✅ 正常 | `useDoctorConsultation.test.ts` | 保存问诊 | 调用 saveConsultation |
| TC-DOC-006 | ✅ 正常 | `useDoctorPatient.test.ts` | 患者列表 | 调用正确 API |
| TC-DOC-007 | ✅ 正常 | `useDoctorOrder.test.ts` | 检查单创建 | 调用正确 API |
| TC-DOC-008 | ✅ 正常 | `useDoctorPrescription.test.ts` | 处方管理 | 调用正确 API |
| TC-DOC-009 | ✅ 正常 | `useDoctorPharmacy.test.ts` | 药房操作 | 调用正确 API |
| TC-DOC-010 | ✅ 正常 | `useMedicalRecord.test.ts` | 病历缓存 | 去重、排序、多患者隔离 |
| TC-DOC-011 | ✅ 正常 | `useAiRecord.test.ts` | AI 病历提取 | 关键词抽取、回退文本 |

---

## 4. 管理端（admin-management）

**测试文件**：15 个 | **测试方法**：130 个 | **全部通过** ✅

### 覆盖率

| 模块 | 行覆盖率 | 函数覆盖率 | 状态 |
|:-----|:-------:|:---------:|:----:|
| composables | **100%** | **100%** | ✅ |
| config | **100%** | **100%** | ✅ |

### 代表性用例

| 用例ID | 场景 | 测试文件 | 测试方法 | 预期结果 |
|--------|------|---------|---------|---------|
| TC-ADMIN-001 | ✅ 正常 | `useDepartments.test.ts` | fetch | 调用 GET /api/admin/departments |
| TC-ADMIN-002 | ✅ 正常 | `useDepartments.test.ts` | save | 调用 POST 保存科室 |
| TC-ADMIN-003 | ✅ 正常 | `useDoctors.test.ts` | 医生列表 | 调用正确 API |
| TC-ADMIN-004 | ✅ 正常 | `useUsers.test.ts` | 用户管理 | 增删改查 API 调用正确 |
| TC-ADMIN-005 | ✅ 正常 | `useRbac.test.ts` | 角色权限 | RBAC API 调用正确 |
| TC-ADMIN-006 | ✅ 正常 | `useSchedules.test.ts` | 排班管理 | 排班 API 调用正确 |
| TC-ADMIN-007 | ✅ 正常 | `useDrugs.test.ts` | 药品管理 | 药品 API 调用正确 |
| TC-ADMIN-008 | ✅ 正常 | `useStatistics.test.ts` | 统计查询 | 统计 API 调用正确 |
| TC-ADMIN-009 | ✅ 正常 | `useDevices.test.ts` | 设备管理 | 设备 API + 查询参数构建 |
| TC-ADMIN-010 | ✅ 正常 | `useAiConfig.test.ts` | AI 配置 | AI 配置 API 调用正确 |
| TC-ADMIN-011 | ✅ 正常 | `useAiLogs.test.ts` | AI 日志 | AI 日志 API 调用正确 |
| TC-ADMIN-012 | ✅ 正常 | `useExamLab.test.ts` | 检查检验 | 检查检验 API 调用正确 |
| TC-ADMIN-013 | ✅ 正常 | `useNotification.test.ts` | 通知模板 | 通知 API 调用正确 |
| TC-ADMIN-014 | ✅ 正常 | `useKnowledgeBase.test.ts` | 知识库 | 知识库 API 调用正确 |
| TC-ADMIN-015 | ✅ 正常 | `useSystem.test.ts` | 系统配置 | 系统 API 调用正确 |

---

## 5. 落地页（landing-page）

**测试文件**：7 个 | **测试方法**：14 个 | **全部通过** ✅

| 用例ID | 场景 | 测试文件 | 测试方法 | 预期结果 |
|--------|------|---------|---------|---------|
| TC-LP-001 | ✅ 正常 | `HeroSection.test.ts` | 渲染 | 组件存在且有文本内容 |
| TC-LP-002 | ✅ 正常 | `CapabilitiesSection.test.ts` | 渲染 | 组件存在且有文本内容 |
| TC-LP-003 | ✅ 正常 | `CtaSection.test.ts` | 渲染 | 组件存在且有文本内容 |
| TC-LP-004 | ✅ 正常 | `JourneySection.test.ts` | 渲染 | 组件存在且有文本内容 |
| TC-LP-005 | ✅ 正常 | `TheNav.test.ts` | 渲染 | 导航栏存在 |
| TC-LP-006 | ✅ 正常 | `TheFooter.test.ts` | 渲染 | 页脚存在 |
| TC-LP-007 | ✅ 正常 | `useReveal.test.ts` | 导出验证 | useReveal 函数可导入 |

---

## 6. 测试结果汇总

### 数据总览

| 指标 | 数值 |
|------|:----:|
| 前端项目数 | 4 |
| 测试文件总数 | **50** |
| 测试方法总数 | **353** |
| 全部通过率 | **100%** |
| 测试框架 | Vitest + Vue Test Utils + happy-dom |
| 覆盖率工具 | @vitest/coverage-v8 |

### 各项目核心业务覆盖率

| 项目 | 核心模块 | 行覆盖率 | 判定 |
|------|---------|:-------:|:----:|
| 患者端 | composables | **100%** | ✅ |
| 医生端 | composables | **96.66%** | ✅ |
| 管理端 | composables | **100%** | ✅ |

### 运行方式

```bash
# 患者端
cd frontend/ai-cloud-brain-therapy
npm test                    # 运行测试
npx vitest run --coverage   # 运行测试+覆盖率

# 医生端
cd frontend/doctor-workstation
npm test
npx vitest run --coverage

# 管理端
cd frontend/admin-management
npm test
npx vitest run --coverage

# 落地页
cd frontend/landing-page
npm test
npx vitest run --coverage
```

---

## 7. 注意事项

1. **Composables 测试**：通过 `vi.mock` 模拟 `@/api/client` 和 `vi.resetModules()` + 动态 `import()` 重置模块状态
2. **组件测试**：使用 `shallowMount` 替代 `mount` 避免 `<slot />` 在 happy-dom 中的兼容问题
3. **覆盖率限制**：部分模块（views、App.vue）需要浏览器完整运行环境，在 happy-dom 中覆盖率较低
4. **原生绑定**：rolldown 和 rollup 需要平台特定原生绑定（win32-x64-msvc / linux-x64-gnu），需按运行平台安装
