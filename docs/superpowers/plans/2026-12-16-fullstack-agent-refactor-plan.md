# AI 智慧云脑诊疗平台：全栈渐进式重构与统一 Agent 平台实施计划

- **制定日期**：2026-12-16
- **规划分支**：`refactor/agent-platform-v2`
- **关联 Issue 拆解**：[2026-12-16-fullstack-agent-refactor-issues.md](./2026-12-16-fullstack-agent-refactor-issues.md)
- **临床合规基线**：`UNSCORABLE`（不删除评测分母、CPU 演示强制 `DEMO_ONLY`、远程检索关闭时强制 `REMOTE_RETRIEVAL_DISABLED` 且不降级回演示索引）

---

## 1. 目标概述

本计划面向 `ai-cloud-brain-therapy` 仓库现状（11 个活跃 Spring Cloud 微服务 + 1 个遗留单体 `business-service`、4 个独立 Vue 3 前端、Python 胸部 CT 肺结节服务 `services/lesion-imaging`、JBHI 研究代码与 AIC P0/P1/P2 评测门禁），以**渐进式、保持外部 `/api/**` 与 `/ws/**` 契约零破坏、严守临床与 AIC 合规红线**为原则，分 **6 个阶段（Phase 0–Phase 5）** 完成全栈重构，核心达成四大目标：

1. **以「个人 Agent 记忆系统 + LangChain/LangGraph 编排 + 升级版工具调用」整合割裂子系统**：新建独立 Python `services/agent-service`，通过三层严格用户隔离的个人记忆、多步结构化工具调用（含 MCP 扩展适配）与统一混合 RAG，将患者分诊/健康伴侣、医生问诊 Copilot/病历/处方/检查检验、实训助教、管理端助手及受控的 `lesion-imaging` 影像服务统一为有机整体。
2. **安全与证据权威下沉且全覆盖**：Java `ai-service` 收敛为统一的身份鉴权、红旗规则、药物/危急值规则、**声明级 `EvidenceGateService`** 与去敏审计门控层，消除当前 3 套手写 `RestClient` LLM 客户端、4 套重复 RAG 管道、伪流式 SSE 以及证据门控覆盖缺口。
3. **两阶段架构减负与工程提质**：
   - 后端先去重回 `common-service-lib`、退役 `business-service`、下线未使用的 Eureka (`registry-service`) 与 `config-service`，待稳定后再按高内聚领域将 11 个 JVM 收敛为 **5 个核心服务**（预计节省 2.5–3.5 GB 内存）。
   - 前端升级为 **Workspace Monorepo**，抽离 `@cloud-brain/tokens`、`@cloud-brain/http-core`、`@cloud-brain/ai-ui` 三个共享包，并在患者/医生/管理三端落地一致的个人 Agent 工作台、记忆管理面板、工具调用轨迹与统一证据门控组件。
   - 无损迁出 JBHI/LUNA25 研究代码至顶层 `research/jbhi-scale-gate/`，立即恢复 `lesion-imaging` 轻量镜像与 AIC P0 Checksum 校验全绿。
4. **部署轻量化与仓库治理**：修复 4 个业务服务缺少 `admin-service` (Flyway) 健康依赖导致的启动竞态、补齐容器健康检查与内存上限、锁定 `chroma`/`minio` 镜像版本、清理根目录 25 MB+ 残留并完善 CI/基线脚本。

---

## 2. 目标总体架构

```mermaid
flowchart TB
    subgraph FE["前端 Workspace Monorepo (frontend/)"]
        PKG["共享包: @cloud-brain/tokens · http-core · ai-ui"]
        LP["landing-page (/)"]
        PT["患者端 (/patient/)"]
        DR["医生/实训端 (/doctor/)"]
        AD["管理端 (/admin/)"]
        PKG --> LP & PT & DR & AD
    end

    NGX["Nginx 统一入口 (admin-web)"]
    GW["gateway-service (8080)<br/>统一路由 · JWT轮换 · 统一HMAC签名"]

    FE --> NGX --> GW

    subgraph JAVA["收敛后的核心 Java 服务 (Phase 1 去重 → Phase 5 合并为 5 JVM)"]
        CORE["clinical-core-service<br/>认证/RBAC · 挂号 · 门诊/Copilot · 处方 · 管理/Flyway"]
        DIAG["inspection-training-service<br/>检查/检验/MinIO · 3D病灶编排 · 医学实训"]
        AIGW["ai-gateway-service (原 ai-service)<br/>鉴权 · 红旗/药品/危急值规则 · EvidenceGate · 审计"]
        NOTIF["notification-service<br/>WebSocket/STOMP · Redis Pub/Sub"]
    end

    GW --> CORE & DIAG & AIGW & NOTIF

    subgraph PY["解耦的 Python 服务层"]
        AGENT["services/agent-service (8095)<br/>LangChain + LangGraph · 真实SSE流<br/>三层个人记忆 · 多步工具调用 · 统一RAG"]
        LESION["services/lesion-imaging (8096)<br/>DICOM / 本地CPU演示 / 远程GPU隧道<br/>(严格保持 DEMO_ONLY / UNSCORABLE)"]
    end

    AIGW -->|"内部签名 HTTP / SSE"| AGENT
    AGENT -->|"带调用方RBAC上下文的<br/>受控内部工具调用"| CORE & DIAG
    DIAG -->|"ExamLesionWorkflow<br/>(pixelsReviewed + 人工确认门控)"| LESION

    subgraph DATA["统一数据与向量设施"]
        MYSQL[("MySQL 8.0<br/>业务表 + V82 Agent记忆/检查点")]
        REDIS[("Redis 7<br/>通知 · Agent短期热缓存")]
        CHROMA[("Chroma<br/>临床知识库集合 + 用户隔离情景记忆集合")]
        MINIO[("MinIO<br/>影像/附件")]
    end

    CORE & DIAG & AIGW --> MYSQL
    AGENT --> MYSQL & REDIS & CHROMA
    NOTIF --> REDIS
    DIAG --> MINIO

    RESEARCH["research/jbhi-scale-gate/<br/>独立 JBHI/LUNA25 研究包与测试 (不进入生产镜像)"]
```

---

## 3. 临床安全、记忆边界与 AIC 合规红线

1. **防记忆投毒硬约束**：任何带有 `demoOnly=true`、`clinicalStatus="UNSCORABLE"`、`sourceType="AI_SIMULATED"` 或未经人工确认的 AI 诊断草稿，**严禁写入长期个人记忆**（无论是 MySQL `agent_memory_item` 还是 Chroma 情景记忆集合）。
2. **个人记忆透明与隔离**：所有记忆记录必须绑定 `(owner_role, owner_id, patient_scope)` 作用域，Chroma 检索强制携带元数据过滤，前端提供透明查看、编辑与删除能力。
3. **影像服务权限与防降级不变**：`services/agent-service` 不得直接调用 `lesion-imaging` 的 `/gpu/*`；病灶工具必须经 `inspection-service`（`ExamLesionWorkflow`）且仅对医生角色开放，患者端零权限；遇到 `REMOTE_GPU_UNAVAILABLE` 或 `REMOTE_RETRIEVAL_DISABLED` 时返回 `doNotFallback=true`，严禁回退至本地演示索引；`demoOnly` 与 `clinicalStatus="UNSCORABLE"` 通过 LangGraph 状态带外透传，防止模型提示词篡改。
4. **AIC Checksum 协同机制**：凡改动 `scripts/create-aic-checksums.mjs` 跟踪目录（如退役 `backend/business-service`、调整 `ai-service` 或 `doctor-workstation`）的阶段，均须同步更新清单并通过 `bash scripts/ci/aic-p0.sh`。
5. **特性开关灰度**：Phase 2–3 引入 `AGENT_RUNTIME_ENABLED`、`AGENT_MEMORY_ENABLED`、`AGENT_TOOLS_V2_ENABLED`，支持按场景渐进切流与一键回滚。

---

## 4. 分阶段详细变更方案

### Phase 0：基线修复、JBHI 研究代码隔离与仓库治理

- **P0-A（研究代码无损迁出）**：
  - 新建顶层 `research/jbhi-scale-gate/`（含 `requirements-jbhi.txt`、`jbhi/`、`scripts/`、`tests/test_jbhi_scale_gate.py`、`EXPERIMENTS_SUMMARY.md`），迁出 `services/lesion-imaging/` 内混入的 33 个 JBHI/LUNA25 文件并清理嵌套残留目录 `services/lesion-imaging/services/`。
  - 更新 JBHI 脚本导入为 `from jbhi...` 并修正两处 `visual_only_v3.py` 哈希路径，通过 `PYTHONPATH=research/jbhi-scale-gate:services/lesion-imaging` 保持对 `lesion.{algorithms,dicom,models,detection_filter}` 的单向复用。
  - 立即恢复 `artifacts/aic-evaluation/checksums.json` 一致性、消除 CI `imaging` 缺 `scipy` 报错并缩减 `Dockerfile.gateway` 镜像。
- **P0-B（前端基线、仓库治理与部署加固）**：
  - 从 Git 恢复被误删的 `frontend/landing-page/src/assets/hero-bg*.png`，清理 `vite.config.js.timestamp-*.mjs`；升级 `init.sh` 与 `frontend/package.json` 覆盖 4 个应用的 `type-check` / `test` / `build`。
  - 清理根目录 7 个旧归档（~25.1 MB）、`CURDATE()-INTERVAL` / `NOW()-INTERVAL`、空目录 `.private-aic-p1-handoff/` 与过时 `docs/migration-reference/V33__exam_lesion_visualization.sql`；将 `.gitignore` 全局 `*.png` 收窄至截图/产物目录并补齐忽略项。
  - 修复 `deploy/docker-compose.yml` 中 `inspection`/`outpatient`/`ai`/`notification` 缺失 `admin-service: service_healthy` 的启动竞态；为全部 Java 容器补充健康检查与 `mem_limit`；锁定 `chroma`/`minio` 版本；`deploy/Dockerfile` 仅在 `config-service` 阶段拷贝 `config-repo`；CI `.github/workflows/aic-p0.yml` 新增 `deploy-validation` 与 `research-jbhi` 任务并清理失效 `.workflow/*Pipeline.yml`。

### Phase 1：后端基础去重、遗留清理与冗余基建下线

- **P1-A（`common-service-lib` 去重与统一鉴权/证据门控）**：
  - 将 8 个模块重复拷贝的 `Result`、`BusinessException`、`GlobalExceptionHandler`、`AuthProperties`、`JwtTokenService`、`JwtAuthenticationFilter`、`OpenApiConfig`、`AesCryptoService` 统一收敛至 `common-service-lib` 并删除各服务重复副本。
  - 废弃复制 7 份且未做常量时间比对的 `InternalGatewayAuthenticationFilter`，统一由 `common-service-lib` 的 `InternalSignatureService`（密钥轮换 + 时间窗 + 常量时间比较）承载网关与内部调用签名。
  - 将 `EvidenceGateService` 核心逻辑提升至 `com.cloudbrain.common.ai`，供全部业务与 AI 流程统一复用。
- **P1-B（退役遗留单体与未用基建）**：
  - 删除脱离 `pom.xml` 的 `backend/business-service/` 与 `config-repo/business-service.yml`；同步更新 `scripts/create-aic-checksums.mjs`（移除已退役 `business-service` 的两行路径）并刷新 `artifacts/aic-evaluation/checksums.json`。
  - 下线路由中实际未使用的 `registry-service` (Eureka) 与 `config-service`（改为统一挂载/打包 `config-repo` + 环境变量配置），清理 `ai-service/pom.xml` 无用依赖，直接减少 2 个 JVM。

### Phase 2：构建统一 Python Agent 运行时（`services/agent-service`）

- **P2-A（V82 数据库迁移 + Agent 骨架 + 三层个人记忆 + 防投毒守卫）**：
  - 在 `backend/admin-service/src/main/resources/db/migration/V82__agent_memory_and_sessions.sql` 新增 4 张表：`agent_thread`、`agent_checkpoint`、`agent_memory_item`、`agent_tool_audit`。
  - 新建独立 Python 服务 `services/agent-service/`（FastAPI + LangChain >=0.3 + LangGraph >=0.2 + Pydantic v2，内网端口 `8095`，HMAC 内部签名鉴权）。
  - 实现三层个人记忆：
    1. **短期工作记忆（`checkpointer.py`）**：Redis 热缓存 + MySQL `agent_checkpoint`，完整保存 `System/Human/AI/ToolMessage` 角色结构。
    2. **结构化长期个人记忆（`profile_store.py`）**：操作 `agent_memory_item`，按 `(owner_role, owner_id, patient_scope)` 强隔离，提供 CRUD API。
    3. **语义情景记忆（`episodic_store.py`）**：独立 Chroma 集合（`agent_memory_patient`/`doctor`/`admin`），强制元数据过滤，与临床知识库集合物理隔离。
    4. **防记忆投毒守卫（`write_guard.py`）**：阻断 `DEMO_ONLY` / `UNSCORABLE` / `AI_SIMULATED` / 未确认草稿进入长期记忆。
- **P2-B（升级版多步工具调用 + 受控 Lesion 工具 + 统一混合 RAG）**：
  - 实现 LangGraph 多步 Tool-Calling 循环（步数/超时预算 + HITL 写操作中断恢复 + MCP 适配接口 `mcp_adapter.py`），按调用方 RBAC 动态挂载 11 个类型化工具：
    `rag_knowledge_search`、`department_doctor_query`、`registration_queue_query`、`drug_safety_query`、`patient_clinical_context_query`、`consultation_copilot_context`、`exam_lab_results_summary`、`lesion_imaging_status`（仅医生）、`lesion_imaging_action`（仅医生 + HITL + `doNotFallback`）、`training_case_context`（脱敏/阶段锁控）、`admin_operations_metrics`。
  - 实现统一场景化混合 RAG 检索器（`unified_retriever.py`），取代原 `ai-service` 内 4 套重复的 Chroma+RRF 管道，所有检索结果标准化为 `AiEvidenceClaim`。

```mermaid
stateDiagram-v2
    [*] --> LoadContextAndMemory: 校验HMAC与作用域(owner/patientScope)
    LoadContextAndMemory --> PreSafetyGuard: 加载短期检查点+结构化记忆+情景记忆
    PreSafetyGuard --> EmergencyShortCircuit: 命中红旗/危急信号
    PreSafetyGuard --> PlannerLLM: 安全放行 (LangChain ChatOpenAI + 绑定工具)
    PlannerLLM --> ToolRouter: 生成结构化 ToolCall
    PlannerLLM --> PostEvidenceEnvelope: 直接生成回复
    ToolRouter --> HitlInterrupt: 命中写操作/高风险临床动作
    ToolRouter --> ExecuteTools: 只读安全工具 (步数/超时预算)
    HitlInterrupt --> ExecuteTools: 人工确认后恢复检查点
    ExecuteTools --> PlannerLLM: 带结构化结果与带外 provenance 返回
    PostEvidenceEnvelope --> MemoryConsolidator: 经防投毒守卫写入安全记忆
    MemoryConsolidator --> [*]
    EmergencyShortCircuit --> [*]
```

### Phase 3：Java `ai-service` 安全门控收敛与跨子系统打通

- **P3-A（统一 Agent 网关、记忆管理 API 与安全前后双闸）**：
  - 在 `backend/ai-service/.../agent/` 新增 `AgentRuntimeClient`、`AgentGatewayController`（`POST /api/ai/agent/chat/stream` 真实 SSE、`POST /api/ai/agent/threads/{id}/resume`、`GET/DELETE /api/ai/agent/threads`）、`AgentMemoryController`（`/api/ai/agent/memories` CRUD）与 `AgentSafetyPipeline`（前置红旗/规则 → `agent-service` → 后置 `EvidenceGateService` + `Lesion` evidenceId 校验 + `AiCallLogService` 元数据审计）。
  - 重构 `gateway-service` RBAC 规则表，注册 `/api/ai/agent/**`，并在 `deploy/docker-compose.yml` 正式编排 `agent-service`（限额 768m）。
- **P3-B（渐进迁移割裂 AI 链路并淘汰旧样板）**：
  - 在特性开关控制下，依次将 `AiConsultChatService`（替换 `Thread.sleep(70L)` 伪流式）、`AiFunctionCallingService`（补齐 `EvidenceGateService`）、`HealthCompanionService`、`CopilotService`、`LesionReportService`、`TrainingTutorService`、`AdminIntelligenceController` 接入统一 Agent 安全底座。
  - 待全量契约与回放测试通过后，下线重复的手写 LLM 客户端样板与 4 套重复 RAG 代码。

### Phase 4：前端 Workspace Monorepo 与统一个人 Agent 工作台

- **P4-A（Monorepo 底座与共享包 + 债务清理）**：
  - 升级 `frontend/package.json` 为 Workspace Monorepo，统一 `three`/`@types/three`/`@vitest/coverage-v8`/`@vue/test-utils` 版本与根目录全量 `type-check`/`test`/`build`。
  - 抽离 `@cloud-brain/tokens`（统一 OKLCH 令牌与命名规范，修复 `--warning-soft` 与 `--surface-muted` 失效变量，统一 `element-overrides.scss`）与 `@cloud-brain/http-core`（统一 API client/重试/超时/真实 SSE/Mock/Session Handoff/bfcache STOMP `notificationSocket.ts` 及共享领域类型）。
  - 清理确认死代码（`AiRecordDrawer.vue`、`ChatPanel.vue`、`useAiRecord.ts`）、修复患者端硬编码 `<a href>` 改 `<router-link>`、消除 9 处 `@ts-nocheck`、格式化超长单行压缩文件，并明确 `BodyMarkerWorkspace.vue` 去留。
- **P4-B（`@cloud-brain/ai-ui` 与三端 Agent 工作台落地）**：
  - 构建统一 `@cloud-brain/ai-ui`：`EvidenceGateBadge`、`AiNotice`、`KnowledgeRefs`、`AgentWorkbenchDrawer`、`AgentChatStream`（实时 SSE + 工具调用折叠时间线 + HITL 审批卡片 + 红旗横幅）、`AgentMemoryPanel`（透明增删改查个人记忆）、`AiAsyncTaskShell`。
  - 接入患者端（分诊/健康伴侣）、医生端（`OutpatientWorkbench` Copilot 补齐证据门控与工具轨迹）、管理端（`ManagementAssistant` 抽屉 + 视图直连 API 收敛至 composables + 补齐组件挂载单测）。

### Phase 5：后端微服务第二阶段领域收敛（11 JVM → 5 核心服务）

- **P5-A（核心临床与管理服务收敛）**：
  - 将共享同一 MySQL 的 `auth`、`registration`、`outpatient`、`prescription`、`admin` 收敛为模块化 `clinical-core-service`（保留内部清晰子模块边界与单一 JPA 实体真源及 Flyway V1–V82+ 宿主），`gateway-service.yml` 保持全部外部 `/api/**` 零变更。
- **P5-B（`inspection-service` 深化与全栈终验）**：
  - 厘清 `inspection-service` 内 `exam`/`lab`/`lesion`/`training` 边界，新增 `V83` 将 `ExamLesionWorkflow` 内存单线程队列替换为数据库持久化任务表（消除重启丢任务）。
  - 完成全栈 5-JVM + 2-Python 容器冷启动与内存基准测试、更新 `CLAUDE.md` 与文档、刷新并冻结最终 AIC P0 Checksum。

---

## 5. 全阶段验证矩阵

| 阶段 | 自动化验证命令 |
|---|---|
| 通用门禁 | `bash scripts/ci/aic-p0.sh` |
| Phase 0 | `pytest services/lesion-imaging/tests -q`; `PYTHONPATH=research/jbhi-scale-gate:services/lesion-imaging pytest research/jbhi-scale-gate/tests -q`; `pytest deploy/tests/test_release.py -q`; `docker compose --env-file deploy/.env.example -f deploy/docker-compose.yml -f deploy/docker-compose.lesion-vm.yml config --quiet`; `bash init.sh` |
| Phase 1 | `cd backend && mvn -B test`; MySQL 8.0 `mvn -B -pl admin-service flyway:migrate` |
| Phase 2 | `pytest services/agent-service/tests -q`（记忆隔离、防投毒、多步工具+HITL、Lesion 四态防降级、统一 RAG） |
| Phase 3 | `cd backend && mvn -B -pl ai-service,outpatient-service,inspection-service,gateway-service -am test` |
| Phase 4 | `cd frontend && npm run type-check && npm run test && npm run build` |
| Phase 5 | `cd backend && mvn -B test`; 全栈 `docker compose` 端到端健康与 `docker stats` 内存验证 |
