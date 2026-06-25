# AI 智慧云脑诊疗平台 · 迁移进度

**最后更新**: 2026-06-25
**当前分支**: `prototype-doctor-admin-optimization`
**活跃功能**: feat-admin-account-management (已完成)

## 项目状态概览

| 子项目 | 语言 | UI 库 | TypeScript | Element Plus | Mock 拦截器 |
|--------|------|-------|-----------|-------------|------------|
| doctor-workstation | TS | EP + 自定义 | ✅ | ✅ 表格/表单/弹窗 | ✅ |
| admin-management | TS | EP + 自定义 | ✅ | ✅ 表格/弹窗/抽屉 | — (无api) |
| ai-cloud-brain-therapy | TS | EP + 自定义 | ✅ | ✅ 安装/登录 | ✅ |
| landing-page | JS | 自定义 | ⏳ 仅基础 | — 暂不迁移 | — |

## 当前状态 (Current State)

### What's Done
- [x] **feat-ts-setup**: TypeScript 基础设施（4 子应用）
- [x] **feat-ts-composables**: composables → .ts
- [x] **feat-ts-mock-data**: mockData 类型声明
- [x] **feat-ts-router**: router → .ts + RouteMeta
- [x] **feat-ep-install**: Element Plus 引入 + OKLCH 主题
- [x] **feat-ep-tables**: 表格替换 ElTable（doctor + admin）
- [x] **feat-ep-forms**: 表单替换（Login/开单/确认等）
- [x] **feat-ep-dialogs**: 弹窗/消息替换 ElDialog/ElMessage
- [x] **feat-ts-views**: 全部视图 lang=ts
- [x] **feat-admin-migration**: admin 全流程迁移
- [x] **feat-js-to-ts**: 全部 .js → .ts 迁移
- [x] **feat-api-service**: API 服务层 + mock 拦截器 + composable 封装
- [x] **feat-patient-api-alignment**: 患者端 API 文档对齐（types + mockHandlers + client + composables + 10 视图）
- [x] **feat-doctor-api-alignment**: 医生工作站 API 文档对齐（types 50+ 类型 + mockHandlers 30+ 端点 + client 全类型 + 关键视图动态化）
- [x] **feat-env-config**: .env + VITE_USE_MOCK + config 模块
- [x] **feat-workbench-redesign**: 医生工作台聊天化重构 + 渐进披露 + 内嵌病历表单
- [x] **feat-admin-schedule-week-view**: 排班管理扁平表格 → 周视图改造
- [x] **feat-patient-header-responsive**: 患者端 header 响应式改造（≤640px 汉堡+抽屉，桌面端不变）
- [x] 浏览器测试通过：患者端/医生站/admin 排班页

### What's In Progress
—（等待下一个任务）

### What's Next
1. **feat-cleanup**: 统一清理、更新 README、全面验证

## 本次会话完成的修改

- **管理员账号管理页面 (Admin Accounts CRUD)**：
  - 新增 `AdminAccount` 接口到 `types/index.ts`（id/name/account/role/phone/email/lastLoginAt/status/createdAt）
  - 新增 `mockAdminAccounts` 数据到 `mockData.ts`（6 条示例数据，覆盖 4 种角色和 active/inactive 状态）
  - 新增类型声明到 `mockData.d.ts`
  - 创建 `AdminAccountsView.vue`：el-table 列表展示 + 过滤（搜索/角色/状态）+ el-dialog 新增/编辑表单 + 启用/禁用切换
  - 注册 `/admin-accounts` 路由（在 system-config 之前）
  - 侧边栏导航新增"管理员账号"项（在用户管理之前，含 SVG 图标）

## 完成证据

- [x] npm run build 通过（admin-management 构建成功）
- [x] `AdminAccountsView-B1xJ6b8_.js` 产物确认
- [x] 1643 modules transformed，零 TypeScript 错误

## 下次会话建议

从 feat-cleanup 开始：清理 @ts-expect-error 遗留、更新 README、全面构建验证。
