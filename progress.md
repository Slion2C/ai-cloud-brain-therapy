# AI 智慧云脑诊疗平台 · 迁移进度

**最后更新**: 2026-06-22
**当前分支**: `prototype-doctor-admin-optimization`
**活跃功能**: feat-admin-schedule-week-view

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
- [x] **feat-env-config**: .env + VITE_USE_MOCK + config 模块
- [x] **feat-workbench-redesign**: 医生工作台聊天化重构 + 渐进披露 + 内嵌病历表单
- [x] **feat-admin-schedule-week-view**: 排班管理扁平表格 → 周视图改造
- [x] 浏览器测试通过：患者端/医生站/admin 排班页

### What's In Progress
—（等待下一个任务）

### What's Next
1. **feat-cleanup**: 统一清理、更新 README、全面验证

## 本次会话完成的修改

- 排班管理周视图改造：
  - 扁平 el-table → 7 列 × 2 时段行的网格周视图
  - 周视图子组件 WeekScheduleGrid.vue（仅 props/emits，无业务）
  - 卡片子组件 ScheduleCard.vue（含进度条/状态色/删除二次确认）
  - 顶部 sticky 工具栏（周次切换 + 筛选 + 复制周 + 新增）
  - 右侧 el-drawer 替代 el-dialog 编辑表单（保留上下文）
  - mockSchedules 扩充至 26 条覆盖完整一周，补 booked 字段
  - 删除卡片点击冒泡修复（stopPropagation）
  - 去 mockData.ts 顶部 // @ts-nocheck 让 vue-tsc 严格推断
- 全部 vue-tsc + build + 浏览器自验通过

## 完成证据

- [x] vue-tsc --noEmit 通过（admin-management 零错误）
- [x] npm run build 通过（admin-management 7.86s）
- [x] 浏览器自验（Playwright）：
  - 周视图布局渲染 25 张卡片、1 满员、1 停诊
  - 今日（06-22 周一）列高亮 ✓
  - 周次切换（上/下/今天）正确
  - 点击空白格 → "新增排班" 抽屉
  - 点击卡片 → "编辑排班" 抽屉（医生姓名预填）
  - "复制本周到下周" → popconfirm 确认后复制 25 条并跳转下周
  - 删除卡片 → popconfirm 弹出正确文案

## 下次会话建议

从 feat-cleanup 开始：清理 @ts-expect-error 遗留、更新 README、全面构建验证。
