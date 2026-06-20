# AI 智慧云脑诊疗平台 · 迁移进度

**最后更新**: 2026-06-20
**当前分支**: `prototype-doctor-admin-optimization`
**活跃功能**: —（初始化）

## 项目状态概览

| 子项目 | 当前语言 | 当前 UI | TypeScript | Element Plus |
|--------|---------|---------|------------|-------------|
| doctor-workstation | JS | 自定义 CSS | ✅ 基础设施就绪 | ❌ 未开始 |
| admin-management | JS | 自定义 CSS | ✅ 基础设施就绪 | ❌ 未开始 |
| landing-page | JS | 自定义 CSS | ⏳ 仅安装依赖 | — 暂不迁移 |
| ai-cloud-brain-therapy | JS | 自定义 CSS | ✅ 基础设施就绪 | — 暂不迁移 |

## 当前状态 (Current State)

### What's Done
- [x] 技术迁移评估报告（TypeScript + Element Plus 分阶段方案）
- [x] Harness 初始化（CLAUDE.md / feature_list.json / progress.md / session-handoff.md / init.sh）
- [x] **feat-ts-setup**: TypeScript 基础设施搭建完成
  - 4 个子应用安装 typescript / vue-tsc / @types/node
  - 3 个主力应用（doctor / admin / ai-cloud）创建 tsconfig.json (strict) + env.d.ts
  - 统一 vite.config.js（修复 admin-management __dirname bug，为 landing-page 添加 @ 别名）
  - vue-tsc --noEmit 全部通过（零错误）
  - 所有子应用构建通过

### What's In Progress
—（等待下一个迁移任务启动）

### What's Next
1. `feat-ts-composables`: Composables 类型化（doctor-workstation 优先）

## 阻塞项 / 风险
—（暂无）

## 决策记录

- **2026-06-19**: 确定迁移策略 — 分 4 阶段: ① TS 基础设施 → ② Element Plus 引入 → ③ 深度迁移 → ④ 推广到 admin
- **2026-06-19**: 保留自定义 AppShell/Sidebar/StatCards 不替换为 Element Plus
- **2026-06-19**: OKLCH 设计令牌通过 SCSS 变量映射到 Element Plus 主题，不丢弃现有设计系统

## 本次会话修改的文件

- `CLAUDE.md` — 初始化项目指令
- `feature_list.json` — 填充迁移功能列表
- `progress.md` — 初始化进度日志
- `session-handoff.md` — 初始化交接文档
- `init.sh` — 初始化验证脚本

## 完成证据

- [x] Harness 文件创建完毕
- [ ] TypeScript 编译通过
- [ ] Element Plus 构建成功
- [ ] vue-tsc 类型检查通过

## 下会话备忘

从 `feat-ts-setup` 开始：安装 TypeScript 依赖、创建 tsconfig.json、配置 vite 路径别名。
