# 全栈渐进式重构与统一 Agent 平台：13 个 Issue 串并行拆解（6 波次 DAG）

- **制定日期**：2026-12-16
- **对应主计划**：[2026-12-16-fullstack-agent-refactor-plan.md](./2026-12-16-fullstack-agent-refactor-plan.md)
- **目标仓库**：`https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy`
- **规划分支**：`refactor/agent-platform-v2`

---

## 1. 串并行依赖拓扑（6 波次 DAG）

同波次并行 Issue 严格按**无文件冲突目录边界**拆分，可同时开分支并行开发；跨波次连线为强前置依赖（必须合并前置 PR 且验证通过后再开始）。

```mermaid
flowchart TB
    EPIC["EPIC: 全栈渐进式重构与统一 Personal Agent 平台"]

    subgraph W1["Wave 1 · 双线并行 (基线抢修与研究隔离)"]
        P0A["P0-A: 迁出 JBHI 研究代码<br/>恢复 AIC Checksum 与 CI"]
        P0B["P0-B: 修复前端构建基线、清理根目录<br/>加固 Docker Compose 与 CI"]
    end

    subgraph W2["Wave 2 · 三线并行 (后端去重 / Agent记忆底座 / 前端Monorepo)"]
        P1A["P1-A: common-service-lib 去重<br/>统一 HMAC 与提升 EvidenceGate"]
        P2A["P2-A: V82 记忆表 + agent-service 骨架<br/>LangGraph + 三层个人记忆 + 防投毒"]
        P4A["P4-A: 前端 Workspace Monorepo<br/>抽离 tokens / http-core + 债务清理"]
    end

    subgraph W3["Wave 3 · 双线并行 (后端减负 / Agent工具与统一RAG)"]
        P1B["P1-B: 退役 business-service<br/>下线未用 Eureka 与 Config"]
        P2B["P2-B: 升级多步工具调用(含受控Lesion/MCP)<br/>与统一混合 RAG 检索器"]
    end

    subgraph W4["Wave 4 · 串行汇聚点 (冻结 Agent 网关与记忆 API 契约)"]
        P3A["P3-A: Java ai-service 构建 Agent 安全门控<br/>真实 SSE + 记忆 API + 前后双闸"]
    end

    subgraph W5["Wave 5 · 双线并行 (后端旧链路迁移 / 前端 Agent 工作台)"]
        P3B["P3-B: 渐进迁移割裂 AI 链路至统一 Agent<br/>淘汰 3 套 LLM 与 4 套 RAG 样板"]
        P4B["P4-B: 构建 @cloud-brain/ai-ui<br/>三端落地 Agent 工作台、记忆面板与证据门控"]
    end

    subgraph W6["Wave 6 · 串行收敛 (11→5 JVM 与最终验收冻结)"]
        P5A["P5-A: 收敛 auth/reg/outpatient/rx/admin<br/>为模块化 clinical-core-service"]
        P5B["P5-B: 重构 inspection-service 边界与持久化队列<br/>5-JVM 全栈验收与最终 Checksum 冻结"]
    end

    EPIC -.总览跟踪.-> W1
    P0A & P0B --> P1A & P2A
    P0B --> P4A
    P1A --> P1B
    P2A --> P2B
    P1B & P2B --> P3A
    P3A --> P3B
    P3A & P4A --> P4B
    P3B --> P5A
    P5A & P4B --> P5B
```

---

## 2. 调度总表（含串并行关系与 Gitee 追踪号）

| Key | Wave | 串/并行 | 前置依赖 (`Depends On`) | 同波次并行 (`Parallel With`) | 阻塞下游 (`Blocks`) | Labels | Gitee Issue |
|---|---|---|---|---|---|---|---|
| `EPIC` | 全部 | 总控看板 | 无 | — | — | `epic`, `refactor` | [#IL3KR5](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KR5) |
| `P0-A` | Wave 1 | 并行 | 无 | `P0-B` | `P1-A`, `P2-A` | `refactor`, `phase-0`, `wave-1`, `research`, `aic-gate` | [#IL3KQT](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KQT) |
| `P0-B` | Wave 1 | 并行 | 无 | `P0-A` | `P1-A`, `P2-A`, `P4-A` | `refactor`, `phase-0`, `wave-1`, `infra` | [#IL3KQU](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KQU) |
| `P1-A` | Wave 2 | 三线并行 | `P0-A`, `P0-B` | `P2-A`, `P4-A` | `P1-B` | `refactor`, `phase-1`, `wave-2`, `backend` | [#IL3KQV](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KQV) |
| `P2-A` | Wave 2 | 三线并行 | `P0-A`, `P0-B` | `P1-A`, `P4-A` | `P2-B` | `refactor`, `phase-2`, `wave-2`, `python-agent`, `memory` | [#IL3KQW](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KQW) |
| `P4-A` | Wave 2 | 三线并行 | `P0-B` | `P1-A`, `P2-A` | `P4-B` | `refactor`, `phase-4`, `wave-2`, `frontend` | [#IL3KQX](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KQX) |
| `P1-B` | Wave 3 | 双线并行 | `P1-A` | `P2-B` | `P3-A` | `refactor`, `phase-1`, `wave-3`, `backend`, `infra` | [#IL3KQY](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KQY) |
| `P2-B` | Wave 3 | 双线并行 | `P2-A` | `P1-B` | `P3-A` | `refactor`, `phase-2`, `wave-3`, `python-agent`, `tools` | [#IL3KQZ](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KQZ) |
| `P3-A` | Wave 4 | **串行汇聚** | `P1-B`, `P2-B` | 无 | `P3-B`, `P4-B` | `refactor`, `phase-3`, `wave-4`, `backend`, `python-agent` | [#IL3KR0](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KR0) |
| `P3-B` | Wave 5 | 双线并行 | `P3-A` | `P4-B` | `P5-A` | `refactor`, `phase-3`, `wave-5`, `backend` | [#IL3KR1](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KR1) |
| `P4-B` | Wave 5 | 双线并行 | `P4-A`, `P3-A` | `P3-B` | `P5-B` | `refactor`, `phase-4`, `wave-5`, `frontend`, `ai-ui` | [#IL3KR2](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KR2) |
| `P5-A` | Wave 6a | **串行收敛** | `P3-B` | 无 | `P5-B` | `refactor`, `phase-5`, `wave-6`, `backend`, `infra` | [#IL3KR3](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KR3) |
| `P5-B` | Wave 6b | **串行收官** | `P5-A`, `P4-B` | 无 | 无 | `refactor`, `phase-5`, `wave-6`, `backend`, `aic-gate` | [#IL3KR4](https://gitee.com/shen-liangcheng/ai-cloud-brain-therapy/issues/IL3KR4) |

---

## 3. 各 Issue 详细规格

### [Refactor][EPIC] 全栈渐进式重构与统一 Personal Agent 平台（LangChain + 三层记忆 + 升级工具调用）

- **目标**：以渐进式、零破坏外部 API 契约、严守 `UNSCORABLE` / `DEMO_ONLY` / `REMOTE_RETRIEVAL_DISABLED` 与 AIC P0/P1/P2 门禁为前提，分 6 波次推进全栈重构，引入统一 Python `services/agent-service` 打通全部割裂业务链路，前端升级为 Workspace Monorepo + 统一 Agent 工作台，后端两阶段将 11 个 JVM 收敛为 5 个核心服务。
- **主计划文档**：`docs/superpowers/plans/2026-12-16-fullstack-agent-refactor-plan.md`
- **子任务追踪**：
  - **Wave 1（并行）**：`P0-A`、`P0-B`
  - **Wave 2（三线并行）**：`P1-A`、`P2-A`、`P4-A`
  - **Wave 3（双线并行）**：`P1-B`、`P2-B`
  - **Wave 4（串行汇聚）**：`P3-A`
  - **Wave 5（双线并行）**：`P3-B`、`P4-B`
  - **Wave 6（串行收官）**：`P5-A` → `P5-B`

---

### [Refactor][P0-A] Wave 1 · 无损迁出 JBHI/LUNA25 研究代码至 research/jbhi-scale-gate 并恢复 AIC P0 Checksum

- **执行模式**：Wave 1 并行（与 `P0-B` 无文件交集）
- **前置依赖**：无
- **阻塞下游**：`P1-A`、`P2-A`
- **背景**：提交 `398064a` 将 33 个 JBHI/LUNA25 研究文件放入 `services/lesion-imaging/lesion/jbhi/` 与 `scripts/`，已导致 `artifacts/aic-evaluation/checksums.json` 校验漂移、CI `imaging` 缺 `scipy` 报错以及 `Dockerfile.gateway` 镜像膨胀。
- **改动范围**：
  - 新增 `research/jbhi-scale-gate/{README.md,requirements-jbhi.txt,EXPERIMENTS_SUMMARY.md,jbhi/,scripts/,tests/test_jbhi_scale_gate.py}`
  - 将迁出脚本中的 `from lesion.jbhi...` 调整为 `from jbhi...`，修正 `run_luna25_v3e_benign_mass.py` 与 `run_luna25_v3e_grad_scale_match.py` 的哈希路径
  - 删除 `services/lesion-imaging/` 内对应 33 个研究文件及嵌套残留目录 `services/lesion-imaging/services/`
- **验收标准**：
  - `services/lesion-imaging/tests` 在无 `scipy` 环境下全绿
  - `research/jbhi-scale-gate/tests/test_jbhi_scale_gate.py` 配合 `requirements-jbhi.txt` 全绿
  - `bash scripts/ci/aic-p0.sh` 的 checksum 校验恢复全绿
- **验证命令**：
  - `pytest services/lesion-imaging/tests -q`
  - `PYTHONPATH=research/jbhi-scale-gate:services/lesion-imaging pytest research/jbhi-scale-gate/tests -q`
  - `bash scripts/ci/aic-p0.sh`

---

### [Refactor][P0-B] Wave 1 · 修复前端构建基线、清理仓库根目录残留与加固 Docker Compose / CI

- **执行模式**：Wave 1 并行（与 `P0-A` 无文件交集）
- **前置依赖**：无
- **阻塞下游**：`P1-A`、`P2-A`、`P4-A`
- **改动范围**：
  - 恢复 `frontend/landing-page/src/assets/hero-bg.png` 与 `hero-bg-warm.png`，清理 `frontend/ai-cloud-brain-therapy/vite.config.js.timestamp-*.mjs`
  - 完善 `init.sh` 与 `frontend/package.json` 覆盖全部 4 个前端应用的 `type-check`/`test`/`build`
  - 删除根目录 7 个旧打包归档（~25.1 MB）、`CURDATE()-INTERVAL`、`NOW()-INTERVAL`、空目录 `.private-aic-p1-handoff/` 与过期 `docs/migration-reference/V33__exam_lesion_visualization.sql`
  - 收窄 `.gitignore` 全局 `*.png` 规则至截图/产物目录，补齐 `.private-aic-p1-handoff/`、`.pytest_cache/`、`*.tar.gz`
  - 加固 `deploy/docker-compose.yml`（4 个业务服务补齐 `admin-service: service_healthy`、全部 Java 服务补齐健康检查与 `mem_limit`、锁定 `chroma`/`minio` 镜像标签、统一 `VISION_MODEL` 默认值）、优化 `deploy/Dockerfile` 仅在 `config-service` 阶段拷贝 `config-repo`、修正 `deploy/README.md` 端口笔误
  - `.github/workflows/aic-p0.yml` 新增 `deploy-validation` 与 `research-jbhi` 任务，清理失效 `.workflow/{Master,PR}Pipeline.yml`
- **验收标准**：
  - 4 个前端应用 `type-check`、`test`、`build` 全绿；`docker compose config --quiet` 与 `deploy/tests/test_release.py` 全绿
- **验证命令**：
  - `bash init.sh`
  - `pytest deploy/tests/test_release.py -q`
  - `docker compose --env-file deploy/.env.example -f deploy/docker-compose.yml -f deploy/docker-compose.lesion-vm.yml config --quiet`

---

### [Refactor][P1-A] Wave 2 · 后端公共契约去重回 common-service-lib、统一内部 HMAC 签名与提升 EvidenceGateService

- **执行模式**：Wave 2 三线并行（与 `P2-A`、`P4-A` 无文件交集）
- **前置依赖**：`P0-A`、`P0-B`
- **阻塞下游**：`P1-B`
- **改动范围**：
  - 收敛 8 个业务服务重复拷贝的 `Result`、`BusinessException`、`GlobalExceptionHandler`、`AuthProperties`、`JwtTokenService`、`JwtAuthenticationFilter`、`OpenApiConfig`、`AesCryptoService` 回 `backend/common-service-lib/`
  - 废弃复制 7 份的 `InternalGatewayAuthenticationFilter`，统一由 `InternalSignatureService`（密钥轮换 + 时间窗 + 常量时间比较）承担网关与服务间验签，对齐 `gateway-service`
  - 将 `EvidenceGateService` 公共核心提升至 `com.cloudbrain.common.ai`
  - 清理各服务无用的 `AiRagProperties`/`CaptchaService` 冗余副本
- **验收标准**：
  - 跨模块重复基础类归零；网关与 `/internal/**` 统一走一套密钥轮换验签；后端全量单测全绿
- **验证命令**：
  - `cd backend && mvn -B test`
  - 若触发受控路径变更，刷新 `artifacts/aic-evaluation/checksums.json` 并运行 `bash scripts/ci/aic-p0.sh`

---

### [Refactor][P2-A] Wave 2 · 新增 V82 Agent 记忆表与独立 Python services/agent-service 骨架（LangGraph + 三层个人记忆 + 防投毒守卫）

- **执行模式**：Wave 2 三线并行（与 `P1-A`、`P4-A` 无文件交集）
- **前置依赖**：`P0-A`、`P0-B`
- **阻塞下游**：`P2-B`
- **改动范围**：
  - 新增 `backend/admin-service/src/main/resources/db/migration/V82__agent_memory_and_sessions.sql`（`agent_thread`、`agent_checkpoint`、`agent_memory_item`、`agent_tool_audit`）
  - 新建独立服务 `services/agent-service/`（`pyproject.toml`、`Dockerfile`、FastAPI + HMAC 验签、LangGraph `StateGraph` 骨架与真实 SSE 事件协议）
  - 实现三层个人记忆：`checkpointer.py`（Redis+MySQL 短期检查点）、`profile_store.py`（MySQL 结构化长期个人记忆 CRUD）、`episodic_store.py`（Chroma 用户隔离情景记忆，与临床知识库物理隔离）、`write_guard.py`（强制禁止 `DEMO_ONLY`/`UNSCORABLE`/`AI_SIMULATED`/未确认草稿写入长期记忆）
- **验收标准**：
  - MySQL 8.0 真实 Flyway 迁移通过 V1–V82
  - 记忆隔离单测（跨患者/跨角色零串号）与防投毒单测全绿
  - 与 `services/lesion-imaging` 依赖完全解耦，不破坏 AIC P0 Checksum
- **验证命令**：
  - `pytest services/agent-service/tests -q`
  - `cd backend && mvn -B -pl admin-service flyway:migrate`

---

### [Refactor][P4-A] Wave 2 · 前端升级 Workspace Monorepo 并抽离 @cloud-brain/tokens 与 @cloud-brain/http-core（含死代码与 @ts-nocheck 清理）

- **执行模式**：Wave 2 三线并行（与 `P1-A`、`P2-A` 无文件交集）
- **前置依赖**：`P0-B`
- **阻塞下游**：`P4-B`
- **改动范围**：
  - `frontend/package.json` 启用 npm Workspaces，统一 `three`/`@types/three`/`@vitest/coverage-v8`/`@vue/test-utils` 版本
  - 新建 `frontend/packages/tokens/`（统一 OKLCH 令牌、语义变量名、修复 `--warning-soft` 与 `--surface-muted` 失效变量、统一 `element-overrides.scss`）
  - 新建 `frontend/packages/http-core/`（统一 `createApiClient`、GET 重试、`AbortController` 超时、Mock 注册器、真实 SSE 解析、`sessionHandoff.ts`、bfcache 强类型 `notificationSocket.ts`、共享领域类型）
  - 清理确认死代码（`AiRecordDrawer.vue`、`ChatPanel.vue`、`useAiRecord.ts`）、修复患者端硬编码 `<a href>` 改 `<router-link>`、清除 9 处 `@ts-nocheck`、格式化 63 个单行压缩文件，并按确认意见处理 `BodyMarkerWorkspace.vue`
- **验收标准**：
  - 4 个前端应用全部接入共享包，119+ 现有 Vitest 单测 + 共享包单测 + `vue-tsc` + `build` 全绿
- **验证命令**：
  - `cd frontend && npm run type-check && npm run test && npm run build`

---

### [Refactor][P1-B] Wave 3 · 退役遗留 business-service 并下线冗余 Eureka (registry-service) 与 config-service

- **执行模式**：Wave 3 双线并行（与 `P2-B` 无文件交集）
- **前置依赖**：`P1-A`
- **阻塞下游**：`P3-A`
- **改动范围**：
  - 删除脱离 `pom.xml` 的 `backend/business-service/` 与 `backend/config-repo/business-service.yml`
  - 下线未在路由与服务调用中使用的 `backend/registry-service/` 与 `backend/config-service/`，各服务统一读取 `config-repo/*.yml` + 环境变量
  - 更新 `backend/pom.xml`、`deploy/Dockerfile`、`deploy/docker-compose.yml`、清理 `ai-service/pom.xml` 无用依赖
  - 更新 `scripts/create-aic-checksums.mjs` 移除已退役 `business-service` 两行路径，刷新 `artifacts/aic-evaluation/checksums.json`
- **验收标准**：
  - 后端活跃 JVM 数从 11 降至 9；全量 `mvn -B test`、`docker compose config`、`bash scripts/ci/aic-p0.sh` 全绿
- **验证命令**：
  - `cd backend && mvn -B test`
  - `bash scripts/ci/aic-p0.sh`
  - `pytest deploy/tests/test_release.py -q`

---

### [Refactor][P2-B] Wave 3 · 实现升级版多步工具调用体系（含受控 Lesion 工具 & MCP 适配）与统一混合 RAG 检索器

- **执行模式**：Wave 3 双线并行（与 `P1-B` 无文件交集）
- **前置依赖**：`P2-A`
- **阻塞下游**：`P3-A`
- **改动范围**：
  - 在 `services/agent-service/agent/tools/` 实现基于 LangChain `StructuredTool` + Pydantic v2 的 11 个角色鉴权工具与步数/超时/HITL 中断机制，并预留 `mcp_adapter.py`
  - 特别加固 `lesion_imaging_status` 与 `lesion_imaging_action`：严格经 `inspection-service`（`ExamLesionWorkflow`）调用，仅医生角色可见，带外透传 `executionMode`/`demoOnly`/`clinicalStatus="UNSCORABLE"`，遇到 `REMOTE_GPU_UNAVAILABLE` 或 `REMOTE_RETRIEVAL_DISABLED` 返回 `doNotFallback=True`
  - 在 `services/agent-service/agent/rag/unified_retriever.py` 统一原 4 套 Chroma+RRF 检索管道（按 `scene` 与 `organ` 路由，返回标准 `AiEvidenceClaim`）
- **验收标准**：
  - 11 个工具单测、HITL 中断/恢复测试、Lesion 四态防降级测试、统一 RAG 场景路由测试全绿
- **验证命令**：
  - `pytest services/agent-service/tests -q`

---

### [Refactor][P3-A] Wave 4 · 在 Java ai-service 构建统一 Agent 安全门控管道（AgentRuntimeClient + 真实 SSE + 记忆管理 API + 前后双闸）

- **执行模式**：Wave 4 **串行汇聚点**（冻结全栈 `/api/ai/agent/**` 实时流与记忆契约）
- **前置依赖**：`P1-B`、`P2-B`
- **阻塞下游**：`P3-B`、`P4-B`
- **改动范围**：
  - 新增 `backend/ai-service/.../agent/`：`AgentRuntimeClient`、`AgentGatewayController`（`/api/ai/agent/chat/stream`、`/threads/{id}/resume`、`/threads`）、`AgentMemoryController`（`/api/ai/agent/memories` CRUD）、`AgentSafetyPipeline`（前置 `TriageRedFlags`/规则 → `agent-service` → 后置 `EvidenceGateService` + `Lesion` evidenceId 校验 + `AiCallLogService` 元数据审计）
  - 重构 `gateway-service` RBAC 路由表放行 `/api/ai/agent/**` 并强制校验患者作用域防越权
  - 在 `deploy/docker-compose.yml` 与 `deploy/.env.example` 正式编排 `agent-service`（端口 `8095` 内网，限额 768m，配特性开关 `AGENT_RUNTIME_ENABLED`/`AGENT_MEMORY_ENABLED`/`AGENT_TOOLS_V2_ENABLED`）
  - 同步补充 `docs/api/` 文档
- **验收标准**：
  - `AgentGatewayControllerTest`、`AgentMemoryControllerTest`、`AgentSafetyPipelineTest`、`TriageRedFlagsTest` 全绿
  - 红旗语句毫秒级前置短路，绕不过 `EvidenceGateService`
- **验证命令**：
  - `cd backend && mvn -B -pl ai-service,gateway-service -am test`
  - `docker compose --env-file deploy/.env.example -f deploy/docker-compose.yml config --quiet`

---

### [Refactor][P3-B] Wave 5 · 渐进迁移割裂 AI 链路至统一 Agent 底座（分诊/健康伴侣/工具调用/Copilot/病灶/实训/管理助手）

- **执行模式**：Wave 5 双线并行（与 `P4-B` 无文件交集）
- **前置依赖**：`P3-A`
- **阻塞下游**：`P5-A`
- **改动范围**：
  - 迁移 `AiConsultChatService`（真实 SSE 替换 `Thread.sleep(70L)` 伪流式）、`AiFunctionCallingService`（接入多步工具与 `EvidenceGateService`）、`HealthCompanionService`、`HealthAdviceService`、`CopilotService`、`LesionReportService`、`TrainingTutorService`、`AdminIntelligenceController`
  - 在全量契约与回放验证通过后，收敛 3 套手写 LLM 客户端样板并委托 4 套重复 RAG 至统一检索器（保留可控降级开关）
- **验收标准**：
  - 外部既有 `/api/triage/**`、`/api/ai/function-call`、`/api/doctor/copilot/**` 等契约 100% 向后兼容
  - 所有 AI 业务路径均覆盖 `EvidenceGateService` 与 `AiCallLogService`
- **验证命令**：
  - `cd backend && mvn -B test`
  - 刷新 `artifacts/aic-evaluation/checksums.json` 并运行 `bash scripts/ci/aic-p0.sh`

---

### [Refactor][P4-B] Wave 5 · 构建 @cloud-brain/ai-ui 并在患者/医生/管理端落地统一个人 Agent 工作台、记忆管理面板与全覆盖证据门控

- **执行模式**：Wave 5 双线并行（与 `P3-B` 无文件交集，基于 `P3-A` 冻结契约与 Mock 联调）
- **前置依赖**：`P4-A`、`P3-A`
- **阻塞下游**：`P5-B`
- **改动范围**：
  - 新建 `frontend/packages/ai-ui/`：`EvidenceGateBadge`、`AiNotice`、`KnowledgeRefs`、`AgentWorkbenchDrawer`、`AgentChatStream`（实时 SSE + 工具调用折叠时间线 + HITL 审批卡片 + 红旗横幅）、`AgentMemoryPanel`、`AiAsyncTaskShell`
  - 患者端：升级 `TriageView`/`CompanionView` 接入 Agent 流与个人记忆面板
  - 医生端：升级 `OutpatientWorkbench` 右侧 Copilot 补齐 `EvidenceGateBadge`、工具调用可视态与记忆面板，并将 15 处视图直连 `api/*` 收敛至 `composables/`
  - 管理端：升级 `ManagementAssistant` 抽屉，将 19 处视图直连 `@/api/intelligence` 封装至 `useAdminIntelligence.ts`，补齐核心组件挂载单测
  - 同步更新各端 `mockHandlers.ts` 覆盖 `/api/ai/agent/**`
- **验收标准**：
  - 三端 AI 入口统一展示证据门控徽章与可点击来源，个人记忆增删改查在真实接口与 Mock 模式下均可闭环
- **验证命令**：
  - `cd frontend && npm run type-check && npm run test && npm run build`
  - 刷新 `artifacts/aic-evaluation/checksums.json` 并运行 `bash scripts/ci/aic-p0.sh`

---

### [Refactor][P5-A] Wave 6a · 领域收敛：将 auth/registration/outpatient/prescription/admin 合并为模块化 clinical-core-service（外部 API 零变更）

- **执行模式**：Wave 6a **串行收敛**
- **前置依赖**：`P3-B`
- **阻塞下游**：`P5-B`
- **改动范围**：
  - 新建模块化 `backend/clinical-core-service/`，保留 `auth`/`registration`/`outpatient`/`prescription`/`admin` 清晰包与子模块边界、单一 JPA 实体真源（消除 6 份重复实体）与 Flyway V1–V82+ 迁移归属
  - 更新 `backend/pom.xml`、`backend/config-repo/gateway-service.yml`（外部 `/api/**` 路由路径零变更，仅将原 5 条下游 URI 指向 `clinical-core-service`）、`deploy/Dockerfile`、`deploy/docker-compose.yml`
- **验收标准**：
  - Java JVM 从 9 降至 5；所有外部 API 路径与响应契约零回归；`mvn -B test` 与 MySQL Flyway 迁移全绿
- **验证命令**：
  - `cd backend && mvn -B test`
  - `cd backend && mvn -B -pl clinical-core-service flyway:migrate`
  - `pytest deploy/tests/test_release.py -q`

---

### [Refactor][P5-B] Wave 6b · 重构 inspection-service 内部边界与持久化病灶队列，完成 5-JVM 全栈验收与最终 AIC Checksum 冻结

- **执行模式**：Wave 6b **串行收官**
- **前置依赖**：`P5-A`、`P4-B`
- **阻塞下游**：无（完成后关闭 `EPIC`）
- **改动范围**：
  - 厘清 `backend/inspection-service` 内 `exam`/`lab`/`lesion`/`training` 内部模块边界
  - 新增 `V83__lesion_async_job_queue.sql`，将 `ExamLesionWorkflow` 进程内单线程 `ThreadPoolExecutor` 替换为数据库持久化租约队列（消除服务重启丢任务）
  - 更新 `CLAUDE.md`、`docs/project-overview-*.md` 与 `deploy/README.md`；记录全栈 5-JVM + 2-Python 容器冷启动耗时与 `docker stats` 内存对比
  - 刷新并冻结最终 `artifacts/aic-evaluation/checksums.json`
- **验收标准**：
  - 全栈自动测试、人工 E2E（记忆隔离、防投毒、红旗短路、跨模块多步工具调用、Lesion 禁降级）与 `bash scripts/ci/aic-p0.sh` 100% 通过
- **验证命令**：
  - `bash scripts/ci/aic-p0.sh`
  - `cd backend && mvn -B test`
  - `pytest services/agent-service/tests services/lesion-imaging/tests deploy/tests -q`
  - `cd frontend && npm run type-check && npm run test && npm run build`
