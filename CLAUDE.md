# AI 智慧云脑诊疗平台 — CLAUDE.md

> 本文件是开发 Agent 的入口指令。在开始写代码之前，必须完整阅读。

## 项目结构

```
d:/project/ai-cloud-brain-therapy/
├── docs/
│   ├── PRODUCT.md                      # 产品定义、品牌调性（**每次必读**）
│   ├── FRONTEND-ARCHITECTURE.md        # 前端代码组织与架构规范（**每次必读**）
│   ├── api/                            # API 接口文档（按领域拆分）
│   │   ├── admin-api.md               # → 管理端 API 索引
│   │   ├── doctor-api.md              # → 医生端 API 索引
│   │   ├── patient-api.md             # → 患者端 API 索引
│   │   ├── common-guide.md            # 通用联调说明
│   │   ├── admin/ doctor/ patient/    # 领域文件（详见各 README.md）
│   │   └── backup/                    # 原始完整备份
│   ├── AI智慧云脑诊疗平台原型设计需求清单.md  # 原型设计需求
│   ├── AI智慧云脑诊疗平台需求分析说明书.md    # 需求分析说明书
│   └── superpowers/
│       ├── specs/                      # 设计规格文档
│       │   ├── 2026-06-19-landing-page-design.md
│       │   └── 2026-06-20-service-layer-design.md
│       ├── plans/                      # 实施计划
│       └── sdd/                        # Subagent-Driven 执行记录
├── backend/                   # Spring Cloud 微服务后端（Java 17 + Maven）
│   ├── registry-service/     # Eureka 注册中心
│   ├── config-service/       # 配置中心
│   ├── gateway-service/      # API 网关
│   ├── auth-service/         # 认证授权
│   ├── ai-service/           # AI 服务（分诊/RAG）
│   ├── notification-service/ # 通知推送
│   ├── registration-service/ # 挂号
│   ├── outpatient-service/   # 门诊/病历
│   ├── prescription-service/ # 处方/药房
│   ├── inspection-service/   # 检查检验
│   ├── admin-service/        # 后台管理服务
│   ├── common-service-lib/   # 共享库
│   └── config-repo/          # 配置仓库
├── deploy/                   # Docker 部署（**后端**，完整微服务编排）
│   ├── .env                  # 环境变量
│   ├── Dockerfile            # 多阶段构建
│   ├── docker-compose.yml    # 16 容器编排（11 微服务 + admin-web + MySQL/Redis/Chroma/MinIO）
│   ├── docker-entrypoint.sh  # 容器入口
│   └── README.md             # 部署说明
├── frontend/
│   ├── doctor-workstation/    # 医生工作站（Vue 3 + Vite + TS + EP）
│   ├── admin-management/      # 后台管理（Vue 3 + Vite + TS + EP）
│   ├── landing-page/          # 落地页（Vue 3 + Vite + JS，暂不迁移）
│   └── ai-cloud-brain-therapy/ # 患者端（Vue 3 + Vite + TS + EP）
├── CLAUDE.md                # ← 本文件
├── feature_list.json        # 功能状态跟踪
├── progress.md              # 会话进度日志
└── init.sh                  # 前端环境验证

**当前分支**: `master`  
**主分支**: `master`  
**当前焦点**: Docker 后端部署已完成，前端全端联调进行中

---

## Startup Workflow（启动工作流）

Before writing code / 每次开始写代码前：

1. **确认工作目录** — `pwd` 确保在项目根目录
2. **读取本文件** — 完全读完
3. **读取产品文档** — `docs/PRODUCT.md`（必须阅读，获取品牌/设计/业务约束）
4. **运行 `./init.sh`** — 验证环境健康
5. **读取 `feature_list.json`** — 查看当前功能状态，确认当前活跃功能
6. **查看最近提交** — `git log --oneline -5`
7. **检查现有类型/库状态** — 确认当前 TypeScript 和 Element Plus 迁移进度

如果基线验证失败，必须先修复再添加新范围。

---

## 技术栈

### 通用
- **语言**: TypeScript（admin-management、ai-cloud-brain-therapy、doctor-workstation）
- **运行时**: Node.js 18+
- **包管理**: npm

### 前端（每个子应用独立）
- **框架**: Vue 3 (`<script setup>` + Composition API)
- **构建工具**: Vite 5
- **路由**: Vue Router 4
- **UI 库**: Element Plus（admin-management、ai-cloud-brain-therapy、doctor-workstation）
- **样式**: 自定义 OKLCH 设计令牌系统（design-tokens.css）

### 后端（Spring Cloud 微服务）
- **语言**: Java 17
- **构建工具**: Maven
- **框架**: Spring Boot 3.3.6 / Spring Cloud 2023.0.4
- **数据库**: MySQL 8.0（+ Flyway 迁移）
- **缓存**: Redis 7（通知 Pub/Sub）
- **向量数据库**: Chroma（RAG 知识库）
- **AI**: SiliconFlow API（LLM + Embedding）

### Docker 部署
- **编排**: Docker Compose v2（`deploy/docker-compose.yml`）
- **构建**: 多阶段 Dockerfile（Maven 编译 → JRE 17 镜像）
- **服务数**: 16 容器（11 微服务 + admin-web 管理端前端 + MySQL + Redis + Chroma + MinIO）

---

## 工作规则

- **One feature at a time**: 从 `feature_list.json` 选择恰好一个未完成的功能
- **验证前置**: 不运行验证命令就不能声称完成
- **更新产物**: 会话结束前更新 `progress.md` 和 `feature_list.json`
- **Stay in scope**: 不修改与当前功能无关的文件（scope boundary）
- **干净退出 (clean restart)**: 下一个会话必须能立即运行 `./init.sh`
- **产品文档优先**: 任何视觉/文案决策必须先查 `docs/PRODUCT.md`

---

## Definition of Done

A feature is **done only when** ALL conditions are met:

- [ ] 目标行为已实现（Target behavior is implemented）
- [ ] 验证命令实际运行（lint / type-check / dev build）
- [ ] 证据记录在 `feature_list.json` 或 `progress.md`
- [ ] 仓库可重新从标准启动路径恢复（restartable）

---

## End of Session（Before ending — 会话结束前）

1. 更新 `progress.md` 记录当前状态
2. 更新 `feature_list.json` 标记功能状态
3. 记录未解决的阻塞项或风险
4. 当工作状态安全时提交（按规范提交）
5. 确保下一个会话能立即运行 `./init.sh`（clean restart）

## 验证命令

```bash
# 前端完整验证
./init.sh

# 各子应用独立验证（从根目录执行）
cd frontend/doctor-workstation && npm run build
cd frontend/admin-management && npm run build

# 类型检查
cd frontend/doctor-workstation && npx vue-tsc --noEmit
cd frontend/admin-management && npx vue-tsc --noEmit

# Docker 后端部署（从 deploy 目录执行）
cd deploy && docker compose --env-file .env build
cd deploy && docker compose --env-file .env up -d
cd deploy && docker compose ps  # 确认 16 容器全部 Up
curl http://localhost:8761       # Eureka 注册中心
curl http://localhost:8080/api/department/list  # 网关路由
```

## 升级路径

如果遇到：
- **架构决策** → 查阅 `docs/FRONTEND-ARCHITECTURE.md` 和 `docs/PRODUCT.md`，如有疑问询问用户
- **代码组织** → 遵循 `docs/FRONTEND-ARCHITECTURE.md` 的目录结构和单向依赖原则
- **API 调用** → 通过 composable 封装，不直接调用 `api/client`；新增端点时同步注册 mock handler
- **API 文档** → 按领域拆分在 `docs/api/{admin|doctor|patient}/`，新增 API 时更新对应领域文件
- **需求不清** → 首先检查 `docs/PRODUCT.md` 和 `feature_list.json` 完成定义
- **构建失败** → 更新 `progress.md`，标记阻塞项，提请人工审查
- **范围模糊** → 重新阅读 `feature_list.json` 完成定义，避免过度设计
- **Docker 部署** → 后端部署在 `deploy/` 目录，修改 Dockerfile 后需重新 `docker compose build`
- **新增后端服务** → 在 `deploy/Dockerfile` 添加 COPY JAR 步骤，在 `docker-compose.yml` 添加 service 定义
