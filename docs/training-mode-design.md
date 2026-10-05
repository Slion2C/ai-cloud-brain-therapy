# 实训模式设计：数据结构与改动清单

> 对应 [任务.md](../任务.md) D2。本文件确定案例、作答、事件三类数据，并记录 D4（后端）、D5（前端）的实现与接口约束。

## 1. 现状（已核对代码）

| 项 | 位置 | 对实训的影响 |
|---|---|---|
| AI 所见结构 `Finding(structure, status, description, measurement, origin, sourceRefs, limitation[, lesion3d])` | `backend/common-service-lib/.../examai/ExamAiContracts.java` | 案例直接存这个结构，不另造格式 |
| 来源 `Source(ref="附件id:页", attachmentId, page, purpose, view, organ)` | 同上 | 学生看原图时按 ref 查附件 |
| 医生确认 `confirm` / `editReview` / `validateReview` | [ExamWorkflowService.java:90](../backend/inspection-service/src/main/java/com/cloudbrain/examai/ExamWorkflowService.java#L90)、L119、L332 | 教师确认版来自这里；发布案例时要求任务已确认 |
| 来源展示：origin 下拉、sourceRefs 多选、`previewRef()` 查看原图 | [ExamAiWorkspace.vue:44](../frontend/doctor-workstation/src/components/exam/ExamAiWorkspace.vue#L44)、L178 | 学生页照这个展示，但只读 |
| 原图预览 `GET /api/exam-order/exam-doctor/ai/{orderId}/attachments/{id}/preview?page=` | `ExamWorkflowController.java`，`ExamWorkflowService.preview` L151 | 要求 exam 医生并绑定订单，学生不能直接调；复用底层 [ExamMediaService.preview](../backend/inspection-service/src/main/java/com/cloudbrain/examai/ExamMediaService.java#L22) |
| 网关按路径放行 `isPathAllowed`，`hasDoctorRole` 要求 token=doctor 且 roleId 相等 | [GatewayJwtAuthenticationFilter.java:109](../backend/gateway-service/src/main/java/com/cloudbrain/gateway/security/GatewayJwtAuthenticationFilter.java#L109)、L238 | 新路径必须加规则，否则默认拒绝 |
| 医生账号 role_id 实际只有 doctor / exam / lab / pharmacy；前端 `RoleId` 同 | [types/index.ts:3](../frontend/doctor-workstation/src/types/index.ts#L3)、[roleRouting.ts](../frontend/doctor-workstation/src/router/roleRouting.ts) | 没有学生、教师概念，需新增 student |
| 账号种子在 `deploy/seed-data.sql:133`，不在 Flyway；患者自助注册在 `PatientAuthController`，路径已在 `GatewayAuthProperties.publicPaths` | — | 学生注册照患者注册的写法，公开路径同样加在 publicPaths |
| CSV 导出：BOM + `csv()` 引号转义 | [AdminManagementController.java:378](../backend/admin-service/src/main/java/com/cloudbrain/admin/controller/AdminManagementController.java#L378)、L406 | 照搬，但它没防公式注入，实训导出要补 |
| 审计表范例 `body_marker_audit` | `V33__body_markers.sql` | 事件表照这个写法 |
| 最新迁移 V46 | admin-service `db/migration` | 实训建表用 V47 |

## 2. 设计决定

1. **案例是快照，不关联活订单。** 教师（exam 角色）先用现有流程做一份教学订单：上传、AI 识别、逐条确认。然后"发布为实训案例"，把 sources、AI 原始所见、教师确认版复制进案例表。
   - 学生不会碰到订单锁、确认接口和 PROCESSING 状态。
   - 试点现场不实时调模型（D6 要求预生成）。
   - 之后教学订单再改也不影响已发布案例；要更新就重新发布新版本。
2. **答案键逐条对应 AI 所见。** 教师确认版是改写后的列表，和 AI 条目没法一一对应，所以单独存 `answer_key_json`：按 AI 条目下标记录应采纳还是应拒绝、关键理由、一句说明。评分和分歧说明都基于它。
3. **学生身份用 `doctor_account`，role_id = `student`，由学生自己注册。** 复用现有登录、token 和网关，不新建账号体系。教师沿用 exam 角色。
   - 注册接口是公开的，而它创建的是 doctor 类 token 的账号，所以必须加三道限制：
     - role_id 由服务端写死为 `student`，请求里不接收角色字段。
     - 需要填**班级邀请码**：教师在试点前生成，可设有效期并随时停用，不对外公开。创建成功后可把 `/doctor/student-register?invite=...` 注册链接发给本场学生；学生打开后自动填入邀请码，再自行设置匿名登录账号和密码。
     - 按 IP 限流。
   - 注册时填写匿名登录账号，不强制使用参与者编号；使用 2 到 32 位、以英文字母开头的字母、数字、下划线或连字符。`name` 初始使用该账号，登录后可另设排行榜展示名（展示名可使用中文），不收集真实姓名和手机号。
   - 医生工作站登录页继续提供"学生注册"入口；教师或管理员创建场次后也可以把带 `?invite=` 的专用注册链接发给学生。两种入口都只进入学生注册流程，不开放任意角色注册。
6. **必须点开原图才能作答。** 每条 AI 所见引用的来源里，至少预览过一张，才能保存这条的答案。
   - 由服务端判断：保存答案时检查本次作答是否有对应 ref 的 SOURCE_PREVIEWED 事件。
   - 这个事件由服务端在预览接口里写入，不靠前端上报，否则可以伪造。
   - 所见没有任何来源（sourceRefs 为空）时不作要求，这类条目本身就是"无来源依据"的考点。
4. **宿主应用是医生工作站。** 预览弹窗和所见展示组件都在这里。
5. **每名学生每个案例只作答一次。** 提交后锁定，接口才返回教师版和答案键；提交前的详情接口不含这两项，不能只靠前端隐藏。

## 3. 数据结构（V47）

### training_case 案例

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT PK | |
| case_code | VARCHAR(32) UNIQUE | 如 `TC-CHEST-01` |
| title | VARCHAR(128) | |
| profile | VARCHAR(32) | HEAD_CT / CHEST_CT / ECG_12LEAD / ABDOMINAL_US |
| category | VARCHAR(16) | NORMAL / ABNORMAL / LOW_QUALITY / INCOMPLETE / SOURCE_CONFLICT |
| scenario_id | VARCHAR(32) NULL | 对应 [exam-ai-cases.json](evaluation/exam-ai-cases.json)，如 `CHEST_ABNORMAL` |
| source_order_id / source_task_id / source_version | BIGINT / BIGINT / INT | 追溯到哪次确认 |
| sources_json | JSON | `Source[]` |
| ai_findings_json | JSON | AI 原始 `Finding[]`，学生作答对象 |
| ai_quality_json | JSON | 质量问题与待补信息 |
| teacher_findings_json | JSON | 教师确认版 `Finding[]`，提交后才返回 |
| answer_key_json | JSON | `[{findingIndex, expected: ACCEPT/REJECT, keyReasons[], note}]`，提交后才返回 |
| disagreement_note | TEXT | 双人核对的分歧与结论 |
| provenance | VARCHAR(500) | 来源、许可证、原始编号 |
| derivation_note | VARCHAR(500) NULL | 派生图说明，如"派生自 #1，压缩降质" |
| status | VARCHAR(16) | DRAFT / PUBLISHED / RETIRED |
| sort_order | INT | |
| published_by / published_at | BIGINT / DATETIME(6) | |
| created_at / updated_at | DATETIME(6) | |

### training_attempt 作答

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT PK | |
| case_id | BIGINT | |
| student_id | BIGINT | doctor_account.id |
| status | VARCHAR(16) | IN_PROGRESS / SUBMITTED |
| started_at / submitted_at | DATETIME(6) | 用时 = 两者之差 |
| | | UNIQUE(case_id, student_id) |

### training_answer 逐条答案

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT PK | |
| attempt_id | BIGINT | |
| finding_index | INT | ai_findings_json 下标 |
| decision | VARCHAR(8) | ACCEPT / REJECT |
| reasons_json | JSON | 理由编码数组，见下 |
| note | VARCHAR(200) | 一句话说明 |
| answered_at | DATETIME(6) | |
| | | UNIQUE(attempt_id, finding_index) |

理由编码固定，便于统计：`NO_SOURCE` 无来源依据、`WRONG_SIDE_OR_ORGAN` 侧别或器官错误、`FABRICATED_VALUE` 编造数值、`BEYOND_PROVIDED_SCOPE` 超出所给资料范围、`POOR_QUALITY` 资料质量不足、`SOURCE_CONFLICT` 来源冲突、`OTHER` 其他。前五项对应 exam-ai-cases.json 的评估指标。提交时校验：每条 AI 所见都要有答案；选 REJECT 时至少一个理由。

### training_event 事件

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT PK | |
| attempt_id | BIGINT NULL | 打开案例时可能还没作答记录 |
| case_id / student_id | BIGINT | |
| event_type | VARCHAR(24) | CASE_OPENED / FINDING_VIEWED / SOURCE_PREVIEWED / ANSWER_SAVED / SUBMITTED / KEY_VIEWED |
| finding_index | INT NULL | |
| payload_json | JSON NULL | 如预览的 ref、答案快照 |
| client_time | DATETIME(6) NULL | 前端时间，仅参考 |
| created_at | DATETIME(6) | 服务端时间，以此为准 |
| | | INDEX(case_id, created_at)、INDEX(student_id, created_at) |

SOURCE_PREVIEWED、ANSWER_SAVED、SUBMITTED 由服务端写，不信任前端上报。SOURCE_PREVIEWED 的 payload 记录 ref，是"先看原图再作答"的判断依据。其余事件由前端上报，服务端校验案例和学生是否对应。

### training_invite 班级邀请码

| 字段 | 类型 | 说明 |
|---|---|---|
| id | BIGINT PK | |
| code_hash | VARCHAR(64) UNIQUE | 邀请码去掉空格和连字符、转大写后的 SHA-256 十六进制，不存明文 |
| label | VARCHAR(64) | 如"2026 秋 试点第 1 场" |
| max_uses / used_count | INT | 名额上限与已用数 |
| expires_at | DATETIME(6) | |
| enabled | TINYINT | 教师可随时停用 |
| created_by / created_at | BIGINT / DATETIME(6) | |

doctor_account 已加一列 `training_invite_id BIGINT NULL`，注册时写入，导出 CSV 按它关联场次。

### training_invite_case 场次与案例分配

案例与场次通过 `training_invite_case(invite_id, case_id)` 建立显式多对多关系。学生只能看到自己注册场次已经分配的 `PUBLISHED` 案例，详情、开始作答、媒体预览、分阶段作答、AI 助教和排行榜都复用同一关系校验。`V62__training_invite_case_assignment.sql` 会为迁移前已有场次分配已发布的基础题库；新建场次也会自动获得基础题库。教师案例必须由案例作者在发布前选择至少一个场次，空分配的草稿不能发布。

## 4. 改动清单

### D4 后端

- **inspection-service 新包 `com.cloudbrain.training`**：实体、仓库、`TrainingService`、`TrainingController`。
  - 学生（role_id=student）：
    - `GET /api/training/cases`：已发布案例列表和本人状态。
    - `GET /api/training/cases/{id}`：sources、AI 所见、质量问题、本人答案。仅在本人已提交时附带教师版、答案键和分歧说明。
    - `POST /api/training/cases/{id}/attempt`：开始作答，幂等。
    - `PUT /api/training/cases/{id}/answers/{index}`：保存单条。已提交则拒绝；这条所见有来源、但本次作答还没预览过其中任何一张时，也拒绝（提示"请先查看原图"）。
    - `POST /api/training/cases/{id}/submit`：校验完整后锁定。
    - `POST /api/training/cases/{id}/events`：上报前端事件。
    - `GET /api/training/cases/{id}/sources/{ref}/preview`：ref 必须在该案例 sources_json 内，再调 `ExamMediaService.preview(attachment, page)`。成功后由服务端写 SOURCE_PREVIEWED 事件。
  - 教师（role_id=exam）：
    - `POST /api/training/teacher/cases`：传 orderId、taskId、分类和来源说明。要求任务已确认且附件指纹未变，复制快照为 DRAFT。
    - `PUT /api/training/teacher/cases/{id}`：编辑答案键、分歧说明，发布或下线。
    - `GET /api/training/teacher/export.csv`：每条答案一行，含场次（邀请码标签）、案例、学生编号、条目下标、决定、理由、说明、是否与答案键一致、预览过的来源数、用时。
    - `POST /api/training/teacher/invites`、`PUT /api/training/teacher/invites/{id}`：生成邀请码（明文只在创建时返回一次），修改名额和有效期，停用。
    - `GET /api/training/teacher/case-assignments`：列出本人创建案例的场次关系。
    - `PUT /api/training/teacher/cases/{id}/assignments`：由案例作者替换可见场次，服务端校验场次存在；空数组清除分配，发布时至少需要一个场次。
- **auth-service 学生注册**：
  - 接口：`POST /api/doctor/student-register`，与 `/api/doctor/login` 放在同一个 `DoctorController`。
  - 请求字段：username（匿名登录账号）、password（6–64 位，与患者注册一致）、inviteCode。
  - 服务端校验：
    - 邀请码按哈希匹配，且处于启用状态、未过期、未超名额。
    - 用户名不重复。
  - 写入规则：role_id 写死为 student，密码用现有 `PasswordEncoder` 加密，邀请码已用数加 1，这几步放在同一事务里。
  - 注册成功后不自动登录，走现有的 `/api/doctor/login`。
  - 限流：同一 IP 每分钟 5 次。
  - 错误提示统一为"邀请码无效或已用完"，不区分具体原因，避免被试探出哪些邀请码存在。
- **网关**：
  - 在 `GatewayAuthProperties.publicPaths` 里加 `/api/doctor/student-register`。
  - **安全关键：必须先给 student 单独收紧。** 已核对现有规则，下面这些路径只认 tokenRole=doctor，不看 roleId。student 账号的 token 同样是 doctor 类，不改的话，自助注册的学生就能读到真实患者数据：

    | 路径 | 现有判断 | 暴露内容 |
    |---|---|---|
    | `isSharedClinicalReadPath`：病历、处方、检查结果、检验结果的 list/detail，检查附件 | 任意已登录角色 | 患者病历和检查附件 |
    | `isDoctorAccountPath`：`/api/doctor/**`，含 workbench、today-statistics、copilot 会话 | tokenRole=doctor | 门诊工作台、问诊会话 |
    | `isDoctorDictionaryPath`：`/api/exam-item/**`、`/api/lab-item/**` | tokenRole=doctor | 字典，风险低 |
    | `/api/ai/function-call` | tokenRole=doctor | 可调用 AI 工具 |
    | `isNotificationPath` | 任意已登录角色 | 本人通知，风险低 |

  - 做法：在 `isPathAllowed` 开头加一条提前返回。roleId 为 student 时，只放行以下路径，其余一律拒绝，并且写在所有现有规则之前：
    - `/api/training/**`（`/api/training/teacher/**` 除外）
    - `/api/notifications/**`
    - 个人资料页只读 token 里的信息，不再调 `/api/doctor/**`，所以不放行个人资料接口。
  - D4 必须带网关测试：用 student token 逐条请求上表的路径，都应返回 403。
- **CSV**：照搬 BOM 和 `csv()` 转义；另外以 `= + - @` 开头的单元格前加 `'`，防止 Excel 执行公式。
- **网关** `isPathAllowed` 实际顺序：① roleId=student 时只放行 `/api/training/**`（不含 teacher）和通知，直接返回；② `/api/training/teacher/**` 要求 `hasDoctorRole(..., "exam")`；③ 其余 `/api/training/**` 一律拒绝。
- **迁移 V47**：建五张表（案例、作答、逐条答案、事件、邀请码），doctor_account 加 `training_invite_id`。
- **迁移 V62**：建立 `training_invite_case` 关系表，并为已有场次补齐已发布基础题库案例。
- **演示数据**：`deploy/seed-data.sql` 加 1 个演示邀请码（仅本地），学生账号不预置，由学生自己注册。
- **测试**：
  - 提交前详情不含答案键和教师版。
  - 重复提交、提交后改答案被拒绝。
  - 预览不在 sources 内的 ref 被拒绝。
  - 答案不全或 REJECT 无理由时不能提交。
  - 未预览来源就保存答案被拒绝；前端伪造 SOURCE_PREVIEWED 事件无效。
  - 注册：请求里带 role 字段被忽略；邀请码停用、过期或满额时拒绝，提示统一；用户名重复被拒绝。
  - 网关：student token 访问上面那张表里的每条路径都返回 403。
  - CSV 转义和公式防护。
  - 学生 token 访问 teacher 路径被网关拒绝。

### D5 前端（doctor-workstation）

- 登录页加"学生注册"入口，新增 `views/StudentRegisterView.vue`：匿名登录账号、密码、确认密码、邀请码。注册成功后回到登录页。
- `types/index.ts`：`RoleId` 加 `'student'`。`roleRouting.ts`：`ROLE_HOME.student = '/training'`。
- 新增 `types/training.ts`、`composables/useTraining.ts`，按 FRONTEND-ARCHITECTURE 约定不直接调 `api/client`，同步加 mock handler。
- 新增 `views/TrainingListView.vue`：案例列表，显示检查类型、分类、未开始、进行中或已提交。
- 新增 `views/TrainingCaseView.vue`：
  - 左侧原图，复用现有预览弹窗。
  - 右侧逐条显示 AI 所见，带 origin 标签和来源链接，只读。
  - 每条作答：采纳或拒绝、理由多选、一句话说明。
  - 提交后显示教师确认版、答案键对照和分歧说明。
- 导航：student 角色只看到"实训案例"，隐藏临床工作台菜单。
- 作答控件：这条所见的来源还没打开过时，禁用作答区并提示"请先查看原图"；以服务端返回的已预览 ref 为准。
- 教师端（exam 角色）：`views/TrainingManageView.vue`（`/training-manage`，导航"实训管理"）：生成和停用邀请码（明文只显示一次）、从已确认任务创建草稿、逐条填写答案键和分歧说明、发布和下线、导出 CSV。
- 测试：提交前页面不出现教师版；提交后出现；REJECT 未选理由时禁止提交；未看原图时作答区禁用。

### 文档

- `docs/api/doctor/` 新增 `training.md`，`roles.md` 补 student。
- `feature_list.json` 新增实训模式条目。

## 5. 不做

- 前测、后测、SUS 量表和信任校准自评继续用问卷星，不进系统。
- 学生端不调用模型，不显示模型原始输出以外的推理过程。

## 6. 已定与未决

- 已定（2026-09-28）：
  - 学生凭教师发放的邀请码自行注册。
  - 必须看过原图才能作答。
  - 邀请码按场次发放：每场试点单独生成一个码，`label` 填场次名，名额设为该场人数，有效期到当天结束；场次结束后停用。导出 CSV 按 `training_invite_id` 区分场次。
- 暂无未决项。


## 7. 实现状态（2026-09-28）

- D4 后端、D5 前端已按本文实现，接口说明见 [docs/api/doctor/training.md](api/doctor/training.md)。
- 验证：inspection-service TrainingServiceTest 11 项、auth-service 71 项、gateway-service 92 项通过；doctor-workstation vitest 206 项、vue-tsc、build 通过；容器内 V47 已应用，经网关冒烟测试注册、登录、学生越权 403、教师建码和导出 CSV。
- 尚未做：用真实已确认的检查任务发布案例（依赖 D3 影像到位）；D5 的批量预生成 AI 输出。

## 8. 分阶段虚拟病人（V48，2026-09-28）

- 目的：学生按接诊顺序作答。先读问诊记录写初步判断，再选要开的检查检验，然后判断检查所见和检验结果，最后与教师答案对照。诊断和开药阶段留到下个版本。
- 每个阶段提交后锁定，并立即显示该阶段的教师答案。第 3 阶段统一使用教师的开单结果，保证所有学生看到的材料相同，研究指标可以比较。
- 病例来源：doctor、exam 或 lab 任一教师填写一次挂号编号，服务端把问诊、开单、已确认的检查所见和已完成的检验结果冻结为三个阶段（表 `training_case_stage`），作答写入 `training_stage_answer`，`training_attempt.current_stage` 记录进度。
- 隐私：
  - 只允许虚构患者、公开数据集或已授权脱敏病例，`provenance_type` 必填。
  - 快照不存患者、挂号和单号。
  - 用该患者的姓名、电话、用户名和挂号号做加盐哈希扫描，命中字段时不能确认。
  - 教师须勾选「已核对」才能发布，任何修改都会清除确认。
  - 原图复制到 MinIO `training/` 前缀。
- 评分：
  - 开单：必开命中数、漏开项、多开的不必要项，可选项不计分。
  - 结果：所见与答案键一致数、检验指标判断正确数。
  - 问诊：不评分。
- 验证：
  - StagedTrainingTest 5 项、TrainingServiceTest 11 项、gateway-service 测试通过。
  - doctor-workstation vitest 214 项、vue-tsc、build 通过。
  - 容器内 V48 已应用。经网关用虚构挂号完成了创建、隐私命中拦截、未确认不能发布、确认后发布、学生四阶段作答、越阶段 403 和 CSV 导出，冒烟数据已清理。
- 未做：教师开单有检查项时的端到端冒烟。当前库里没有已确认 AI 所见的检查单，冒烟只覆盖了检验；检查所见的路径由单元测试覆盖。
