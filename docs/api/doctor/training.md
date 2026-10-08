# 实训模式 API

> 服务：inspection-service（`com.cloudbrain.training`），学生注册在 auth-service。设计说明见 [training-mode-design.md](../../training-mode-design.md)。
> 所有响应沿用 `{ code, message, data }`。错误以 `code != 200` 返回，`message` 为可直接展示的中文。

## 权限

| 路径 | 允许 |
|---|---|
| `POST /api/doctor/student-register` | 公开（网关 publicPaths），同一 IP 每分钟 5 次 |
| `/api/training/teacher/**` | roleId=`doctor` / `exam` / `lab`（教师）；真实就诊来源列表和一键采集仅 roleId=`doctor` 且必须关联执业医生档案 |
| `/api/training/**`（其余） | roleId=`student` |
| 学生 token 访问其他任何接口 | 网关 403；只额外放行 `/api/notifications/**` |

网关按上表先拦截，服务层再校验一次账号角色（"需要学生账号" / "需要临床医生（教师）权限"）。IP 取 `X-Forwarded-For` 最后一跳。

## 学生注册

`POST /api/doctor/student-register`

```json
{ "username": "team-blue", "password": "123456", "inviteCode": "ABCDE-FGHJK" }
```

- 邀请码忽略空格、连字符和大小写，按 SHA-256 匹配。请求体里的 `roleId` 等其他字段一律忽略，账号固定为 `student`。
- `username` 是登录用的匿名账号，不要求是数字编号；须为 2 到 32 位、以英文字母开头的字母、数字、下划线或连字符。建议使用不含真实身份信息的代号（如 `lumen2026`、`team-blue`）。中文仅用于登录后的排行榜展示名。
- 返回 `{ "username": "team-blue" }`，不自动登录；之后走 `/api/doctor/login`。登录后可在学生端资料区另设排行榜展示名，展示名可以使用中文。
- 先校验邀请码再查用户名，名额用条件 UPDATE 扣减，与建账号同一事务。

### 学生注册链接

教师创建场次后可使用创建响应中的一次性明文 `code` 生成医生工作站注册链接：

```text
/doctor/student-register?invite={encodeURIComponent(code)}
```

将该链接发给本场学生后，学生点击即可进入注册页，页面会自动填充邀请码。链接不会自动创建账号或登录，学生仍需填写匿名登录账号、密码和确认密码；最终是否可注册由服务端再次检查邀请码状态、有效期和剩余名额。邀请码列表接口只返回哈希对应的场次元数据，不返回明文 `code`，遗失后应停用旧场次并重新创建。

| message | 场景 |
|---|---|
| 邀请码无效或已用完 | 不存在、停用、过期、满额，或并发抢最后一个名额失败（不区分原因） |
| 该匿名登录账号已注册，请直接登录或换一个 | 用户名重复 |
| 匿名登录账号须为 2 到 32 位，并以英文字母开头，可使用字母、数字、下划线或连字符；请勿填写真实姓名 | username 格式 |
| 密码长度应为 6 到 64 个字符 | password 长度 |
| 操作过于频繁，请一分钟后再试 | HTTP 429，限流 |

## 学生端

| Method | Path | 说明 |
|---|---|---|
| GET | `/api/training/cases` | 当前学生注册场次已分配的已发布案例 + 本人状态，`CaseSummary[]` |
| GET | `/api/training/cases/{id}` | 案例详情 `CaseDetail` |
| POST | `/api/training/cases/{id}/attempt` | 开始作答，幂等 |
| PUT | `/api/training/cases/{id}/answers/{index}` | 保存第 index 条（从 0 开始）`{ decision, reasons, note }` |
| POST | `/api/training/cases/{id}/submit` | 校验完整后锁定 |
| POST | `/api/training/cases/{id}/events` | `{ type, findingIndex, payload, clientTime }`，type 仅 `CASE_OPENED` / `FINDING_VIEWED` / `KEY_VIEWED` |
| GET | `/api/training/cases/{id}/sources/{ref}/preview` | 原图，ref 形如 `11:1`（需 URL 编码），返回 `{ pageCount, page, dataUrl, extractedText }` |

`CaseSummary` 除作答状态和得分字段外，还返回 `origin`、nullable `provenanceType` 和 nullable `publishedAt`。学生端的“老师发布 · 真实脱敏病例”栏目只展示 `origin=TEACHER` 且 `provenanceType=AUTHORIZED_DEIDENTIFIED` 的案例；缺少来源类型的历史案例仍可在普通专栏中正常显示。

案例可见范围由学生注册时使用的邀请码（实训场次）决定。学生没有邀请码、场次没有分配案例，或案例没有分配到该场次时，列表不会返回该案例；详情、开始作答、分阶段接口、来源预览和 AI 助教接口也会返回 404/403，不能通过手动构造案例编号绕过列表过滤。排行榜展示学生自行设置的学习昵称，只统计当前场次已分配的案例，以及同一场次注册的学生。

`CaseDetail` 字段：`id, caseCode, title, profile, category, provenanceType, provenance, derivationNote, sources, aiFindings, qualityIssues, missingInformation, attemptStatus, startedAt, submittedAt, answers, previewedRefs, teacherFindings, answerKey, disagreementNote`。学生端只返回来源类型 `provenanceType`，`provenance` 和 `derivationNote` 固定为 `null`（教师填写的来源说明只在教师端显示）。

规则：

- `teacherFindings`、`answerKey`、`disagreementNote` 在本人提交前为 `null`。
- 某条所见有 `sourceRefs` 时，必须先成功预览其中至少一个 ref 才能保存答案。预览记录（`SOURCE_PREVIEWED`）只由服务端在预览成功后写入，前端上报同名事件会被拒绝。`previewedRefs` 以服务端为准。
- `ANSWER_SAVED`、`SUBMITTED` 也由服务端写入。
- 理由编码：`NO_SOURCE`、`WRONG_SIDE_OR_ORGAN`、`FABRICATED_VALUE`、`BEYOND_PROVIDED_SCOPE`、`POOR_QUALITY`、`SOURCE_CONFLICT`、`OTHER`。

| message | 场景 |
|---|---|
| 请先开始作答 | 未调用 attempt |
| 请先查看原图 | 该条来源未预览 |
| 已提交，答案不能再修改 / 已提交，不能重复提交 | 提交后操作 |
| 还有第 N 条所见未作答 | 提交时不完整 |
| 第 N 条选择拒绝时至少选一个理由 | 提交时 REJECT 无理由 |
| 请选择采纳或拒绝 / 理由编码无效 / 说明最多200字 / 所见条目不存在 | 保存校验 |
| 该资料不属于本案例（403） | 预览的 ref 不在案例 sources 内 |
| 案例原图已不可用，请联系教师 | 附件已删除或指纹变化 |

## 分阶段病例（学生端）

`caseType=STAGED` 的案例按 1 问诊 → 2 开单 → 3 结果判断的顺序作答，全部提交后前端显示第 4 步对照。`CaseSummary` 增加 `caseType`、`currentStage`。

| Method | Path | 说明 |
|---|---|---|
| GET | `/api/training/cases/{id}/staged` | `StagedDetail` |
| POST | `/api/training/cases/{id}/staged/attempt` | 开始作答，幂等 |
| PUT | `/api/training/cases/{id}/stages/{no}/answer` | 保存当前阶段草稿 |
| POST | `/api/training/cases/{id}/stages/{no}/submit` | 校验、评分、锁定，返回教师答案并解锁下一阶段 |
| POST | `/api/training/cases/{id}/stages/1/questions/{questionId}` | 主动问诊：问一个问题，响应中只揭示这一题的回答；重复问不重复记录；首次问写入 `QUESTION_ASKED` 事件 |

**主动问诊**：阶段 1 的 `content.questions` 不为空时，案例为主动问诊模式。

- 提交前，`content` 只返回 `age`、`gender`、`allergyHistory`、`chiefComplaint`；`presentIllness`、`pastHistory`、`physicalExam` 为 `null`。
- `questions[]` 为 `{ id, category: 问诊|查体, prompt, answer }`，未问过的 `answer` 为 `null`。提交后返回全文。
- `answer.asked` 按提问顺序记录，只能由提问接口写入；草稿保存时带上的 `asked` 会被忽略。
- 提交时至少要问过一项，否则返回「请先向患者问诊或查体，至少选择一项」。评分为 `{ questionTotal, totalAsked, keyTotal, keyAsked, missedKey }`。
- 没有 questions 的旧案例行为不变：显示全文，问诊不评分。
- `provenanceType=AUTHORIZED_DEIDENTIFIED` 的已授权脱敏病例直接返回完整脱敏问诊内容，学生端按医患对话展示，不要求逐个提问；阶段 1 仍需填写至少 30 字的首要诊断、鉴别方向和下一步计划，问诊部分不单独计分。

阶段答案：1 `{ impression }`（问诊模式下服务端另存 `asked`）；2 `{ picks: [{ code, reason }] }`，code 为 `EXAM:{itemId}` / `LAB:{itemId}`；3 `{ labs: [{ index, flag }] }`，flag 为 `HIGH` / `LOW` / `NORMAL`。第 3 阶段的检查所见仍用 `PUT /cases/{id}/answers/{index}`（全局序号）逐条保存，原图用 `sources/{ref}/preview`，两者都要求已进入第 3 阶段。

`StagedDetail`：`id, caseCode, title, category, provenanceType, provenance（null）, derivationNote（null）, attemptStatus, currentStage, startedAt, submittedAt, stages, findingAnswers, previewedRefs, disagreementNote`。`stages[]` 为 `{ stageNo, stageType, status, content, answer, key, score, submittedAt }`：

- `LOCKED` 时 `content` 为 `null`；`key`、`score` 只在 `SUBMITTED` 后返回。
- 第 3 阶段内容固定按教师的开单生成，与学生第 2 阶段的选择无关。
- 评分：开单 `{ requiredTotal, requiredHit, missedRequired, unnecessaryPicked, optionalPicked }`（可选项目不计分）；结果 `{ findingTotal, findingMatched, labTotal, labMatched }`；问诊只在普通主动问诊模式下统计关键问题，已授权脱敏病例按完整对话后的综合判断进入后续阶段。

| message | 场景 |
|---|---|
| 请先完成上一阶段（403） | 读写或提交未解锁的阶段 |
| 该阶段已提交，不能再修改 | 修改已提交阶段 |
| 请先写下初步判断 | 阶段 1 提交时为空 |
| 真实病例请至少写出首要诊断、一个鉴别方向和下一步计划（30字以上） | 已授权脱敏病例的阶段 1 综合判断过短 |
| 请先向患者问诊或查体，至少选择一项 | 主动问诊模式下一题未问就提交 |
| 问题不存在 | 提问接口的 questionId 不在本案例中 |
| 请至少选择一项检查或检验 / 所选项目不在本案例的开单范围内 | 阶段 2 |
| 还有第 N 条所见未作答 / 还有第 N 项检验指标未判断 | 阶段 3 提交不完整 |
| 分阶段案例请逐阶段提交 | 对 STAGED 案例调用旧的 `/submit` |

## 挑战榜（学生端）

`GET /api/training/leaderboard?track=&group=`：不传参数时返回总榜。传 `track` 时，`ranking` 和 `me` 只统计该专栏；再传 `group` 时只统计该分组。只传 `group` 返回「请先选择专栏」。`tracks` 始终列出全部已发布题目。`LeaderCase` 末尾带 nullable `provenanceType`，学生卡片据此显示数据来源。

专栏 `track` 由题型决定，不能手动设置：

| track | 题型 | 分组 `group` |
|---|---|---|
| `CLINICAL` 临床思维 | 分阶段病例 | 按主诉：`FEVER` 发热、`CHEST` 胸痛与心悸、`ABDOMEN` 腹痛、`FATIGUE` 乏力、`DIZZY` 头晕、`URINE` 排尿与口渴异常、`COUGH` 咳嗽与气促、`HEADACHE` 头痛、`EDEMA` 水肿、`JOINT` 关节与腰背痛 |
| `IMAGING` 影像识别 | 单检查（非心电图） | 按检查：`HEAD_CT` 头颅 CT、`CHEST_CT` 胸部 CT、`ABDOMINAL_US` 腹部超声 |
| `ECG` 心电图判读 | 单检查（`ECG_12LEAD`） | `ECG_12LEAD` 十二导联心电图 |
| `LAB` 检验判读 | 检验判读 `LAB_READING` | 按项目：`CBC` 血常规、`CHEM` 生化、`ENDO` 内分泌、`URINE_STOOL` 尿便、`INFECTION` 感染与炎症、`COAG` 凝血、`CARDIAC` 心肌标志物、`TUMOR` 肿瘤标志物 |

- 每个专栏另有 `OTHER` 其他，用来放未分组的旧题。单检查题未设分组时，按检查 profile 自动归组。
- 临床题按主诉分组，而不是按系统分组：系统专题会透露诊断方向。专题 `topic` 仍保留给教师端和 CSV。学生端所有题目的 `topic` 在本人提交该题前都返回 `null`，涉及 `LeaderCase`、`CaseSummary`、`CaseDetail`、`StagedDetail` 四个结构。
- 专题编码：`RESPIRATORY` 呼吸、`CARDIO` 心血管、`DIGESTIVE` 消化、`ENDOCRINE` 内分泌代谢、`HEMATOLOGY` 血液、`NEURO` 神经、`NEPHRO` 肾脏泌尿、`OBGYN` 妇产、`IMAGING` 影像判读、`GENERAL` 综合。`category`（陷阱类型）会暴露答案，学生端不显示。

```json
{
  "track": null, "group": null,
  "me": { "rank": 2, "points": 40, "solved": 1, "avgRate": 0.5 },
  "tracks": [{ "track": "CLINICAL", "label": "临床思维", "groups": [{ "group": "FATIGUE", "label": "乏力", "cases": [
    { "id": 3, "caseCode": "SC-IDA-01", "title": "…", "caseType": "STAGED", "difficulty": 4, "challengers": 2,
      "avgRate": null, "myStatus": "SUBMITTED", "myRate": 0.2247, "myPoints": 18, "maxPoints": 80,
      "origin": "LIBRARY", "publishedAt": "2026-09-28T14:20:00", "fresh": false, "topic": "HEMATOLOGY" }] }] }],
  "ranking": [{ "rank": 1, "username": "S07", "points": 80, "solved": 1, "avgRate": 1.0, "me": false }]
}
```

- `tracks` 按上表的顺序列出四个专栏，没有题目的专栏也会列出，但 `groups` 为空。分组只列出有已发布题目的，组内按星级升序排列，未定级的排在最后。
- `origin` 为 `LIBRARY`（基础题库）或 `TEACHER`（导师发布）。`fresh` 表示导师发布的题目发布未满 14 天，学生端显示「导师新题」；基础题库的题目始终为 `false`。
- `avgRate` 在该题有 3 人及以上提交后才返回，避免单人成绩被反推。`my*` 在本人提交前为 `null`，`myStatus` 为 `NOT_STARTED` / `IN_PROGRESS` / `SUBMITTED`。
- 本人在统计范围内没有提交时，`me.rank` 为 `null`。
- `ranking` 只统计已定级题目的已提交作答，停用账号不计入。排序依次为：积分高者在前，平均得分率高者在前，最后一次提交早者在前，仍相同则按账号 id。名次连续编号，不设并列。
- 教师 token 调用时网关返回 403。

检验判读题（`LAB_READING`）只有一个 LAB 阶段。学生看到年龄、性别、场景说明和检验报告，逐项判断偏高、偏低或正常，提交后即完成。得分率 = 判断一致的项数 ÷ 检验项总数。

基础题库由 `deploy/training-library/` 的脚本写入并发布（见该目录 README）。全部为虚构病例，`origin=LIBRARY`。

计分（常量在 `TrainingService`）：

- 单检查案例：得分率 = 与答案键一致的所见数 ÷ 所见总数。
- 分阶段案例：问诊占 30%，开单占 30%，结果占 40%。
  - 问诊：问到的关键问题数 ÷ 关键问题数。非主动问诊案例不计问诊，这 30% 按比例分给开单和结果。
  - 开单：max(0, 必开命中数 ÷ 必开数 − 0.1 × 不必要项数)，可选项目不影响得分。
  - 结果：(一致的所见数 + 一致的检验数) ÷ (所见数 + 检验数)。
  - 初步判断为自由文本，不计分。
- 本题积分 = round(得分率 × 星级 × 20)，满分从 1 星的 20 分到 5 星的 100 分。总积分为各题积分之和。
- 得分率在最后一次提交时计算，存入 `training_attempt.score_rate`，保留 4 位小数，之后不会重算。

`CaseSummary`、`CaseDetail`、`StagedDetail` 增加 `topic`、`difficulty`。`CaseDetail`、`StagedDetail` 另加 `scoreRate`、`points`，本人提交前为 `null`；题目未定级时 `points` 也为 `null`。

## 教师端（doctor / exam / lab）

| Method | Path | 说明 |
|---|---|---|
| GET | `/api/training/teacher/cases` | 全部案例（含答案键、已提交人数） |
| POST | `/api/training/teacher/cases` | 从已确认任务复制快照为 DRAFT：`{ orderId, taskId, caseCode, title, category, scenarioId?, provenanceType, provenance, derivationNote?, sortOrder?, topic?, group? }` |
| PUT | `/api/training/teacher/cases/{id}` | 编辑元数据、`answerKey`、`disagreementNote`、`status`（`PUBLISHED` / `RETIRED`），以及挑战设置 `topic`、`difficulty`（1–5）、`difficultyNote`（最多 500 字）、`group`（须属于该题专栏，传空串清除）、`origin`（`LIBRARY` / `TEACHER`） |
| POST | `/api/training/teacher/cases/staged` | 从一次挂号冻结分阶段病例（DRAFT）：`{ registrationId, caseCode, title, category, provenanceType, provenance, derivationNote?, sortOrder?, topic?, group? }` |
| GET | `/api/training/teacher/source-visits` | 仅门诊医生分页查询自己负责且已完成的挂号记录；支持 `keyword`、`from`、`to`、`page`、`size` 和 `completion=ALL\|READY\|MISSING`，返回患者展示信息、流程完成度和缺失阶段；学生、检查/检验医生返回 403 |
| POST | `/api/training/teacher/capture` | `{ registrationId }`。服务端再次校验挂号归属和 `COMPLETED` 状态；满足 AI 分诊、医生问诊、已确认影像和已完成检验后创建异步真实病例采集任务，返回 `captureJobId` |
| GET | `/api/training/teacher/capture/{jobId}` | 查询采集状态、进度、失败原因、生成的案例 ID 和教师可见来源时间线 |
| POST | `/api/training/teacher/capture/{jobId}/retry` | 失败任务重新读取原始就诊记录；运行中的任务不会重复创建。状态依次为 `QUEUED`、`COLLECTING`、`REDACTING`、`AI_PROCESSING`、`READY_FOR_REVIEW`，失败为 `FAILED` |

真实采集的影像先写入 `training-quarantine/` 私有前缀。由于栅格图像不能仅靠 PDF 文本层证明没有烧录身份信息，教师必须在教师端逐页预览并完成媒体复核；复核通过后才复制到学生可见的 `training/` 前缀。失败任务的隔离副本会清理，学生接口不会返回隔离路径或内部来源编号。真实采集案例的医学审核顺序为：隐私扫描与媒体复核 → 患者同意 `TEXT`、`MEDIA`、`AI_PROCESSING` → 其他临床教师审核 → 场次分配 → 发布。
| POST | `/api/training/teacher/cases/lab-reading` | 从一次挂号已完成的检验结果冻结检验判读题（DRAFT，一个 LAB 阶段）：字段同上，`category` 默认 `ABNORMAL`，`group` 须属于 LAB 专栏。阶段 1 的 content 只能改 `{ context }`（最多 500 字），key 为 `{ labs: [{ index, expected, note }], note }` |
| POST | `/api/training/teacher/cases/{id}/difficulty/ai` | AI 初评难度，返回 `TeacherCase`。建议写入 `difficultyAi`、`difficultyAiReasons`、`difficultyAiAt`，不改已确认的 `difficulty` |
| POST | `/api/training/teacher/cases/{id}/ai-draft` | 仅案例作者的分阶段草稿可用。服务端先完成隐私扫描，再把不含患者、挂号、订单和媒体位置的脱敏快照交给 AI，返回模拟医患对话、关键问题、首要判断、难度建议和医生复核清单。AI 结果只是草案。 |
| POST | `/api/training/teacher/cases/{id}/ai-draft/apply` | 提交 `{ draft }` 采纳已复核草案，更新阶段 1 对话和教师判断；清除隐私确认、递增内容版本并使真实病例旧授权失效，不自动确认难度或发布。 |
| PUT | `/api/training/teacher/cases/{id}/stages/{no}` | 仅 DRAFT。`{ content?, key? }`：content 只允许阶段 1；阶段 1 content 可带 `questions: [{ id, category, prompt, answer }]`（id 为 1–32 位字母、数字、`_` 或 `-`，最多 60 题，提问和回答都必填）；key 按阶段为 `{ impression, note, keyQuestions? }`（有 questions 时，发布前至少标记 1 个关键问题，且必须在列表中） / `{ items: [{ code, level, reason }], note }` / `{ labs: [{ index, expected, note }] }` |
| GET | `/api/training/teacher/invites` | 邀请码列表（不含明文） |
| GET | `/api/training/teacher/case-assignments` | 当前教师自己创建的案例与场次关系，返回 `{ caseId, inviteId }[]` |
| POST | `/api/training/teacher/cases/{id}/consent-request` | 仅案例作者可用。对 `DRAFT + AUTHORIZED_DEIDENTIFIED` 案例创建 7 天授权申请：`{ scopes: ["TEXT", "MEDIA", "AI_PROCESSING"] }`。服务端从来源挂号/检查解析患者，不接受 patientId。 |
| GET | `/api/training/teacher/cases/{id}/consent` | 返回当前案例版本的授权状态、范围、版本和有效期，不返回患者身份资料。 |
| POST | `/api/training/teacher/invites` | `{ label, maxUses, expiresAt }`，明文 `code` 只在此响应中返回一次 |
| PUT | `/api/training/teacher/invites/{id}` | 改 label / maxUses / expiresAt / enabled |
| PUT | `/api/training/teacher/cases/{id}/assignments` | 仅案例作者可用，替换案例可见场次：`{ inviteIds: [1, 2] }`。空数组会清空分配；发布前至少需要一个场次。 |
| GET | `/api/training/teacher/export.csv` | 每条答案一行 |

`TeacherCase.assignedInviteIds` 会返回该案例当前已分配的场次 ID。场次名称和邀请码明文仍只来自邀请码管理接口；学生接口永远不返回这组关系。

规则：

- 发布前每条 AI 所见都要有答案键；应拒绝的条目至少一个关键理由。已发布的案例不能改答案键，需下线后新建。
- `AUTHORIZED_DEIDENTIFIED` 案例创建后只能保持草稿；发布还必须有当前 `contentRevision + contentHash` 的患者同意、隐私扫描通过、教师确认和医学审核。患者拒绝、过期、撤回或内容变化都会阻断发布；未获 `MEDIA` 范围时学生端不返回媒体来源。
- 单检查题：
  - 创建时 `provenanceType` 必填。原图复制到 MinIO `training/` 前缀，来源 ref 改为 `M{n}:{page}`（同一附件只复制一次），学生预览只读副本；此前发布、没有副本的旧题仍读原附件。
  - 快照带该检查单患者的隐私令牌，`privacyHits` 扫描标题、来源说明、派生说明、分歧说明、答案键、来源资料、AI 所见、质量信息、教师所见和 PDF 文字层。
  - 与分阶段病例一样，发布前须完成隐私确认。
- 分阶段病例：
  - 创建时读取该挂号的问诊记录（优先病历）、检查检验单、每个检查单最新已确认的所见和已完成的检验结果。任一检查未确认或检验未完成都会拒绝创建。
  - 快照只保留年龄、性别、过敏史和临床文字，不含患者、挂号和单号；检查原图复制到 MinIO `training/` 前缀。
  - `provenanceType` 必填：`FICTIONAL` / `PUBLIC_DATASET` / `AUTHORIZED_DEIDENTIFIED`。
  - `TeacherCase.privacyHits` 列出学生可见文本中出现该患者姓名、电话、用户名或挂号号的字段（按加盐哈希比对，不存原文）。有命中时不能确认。
  - 发布前须 `PUT /teacher/cases/{id}` 传 `{ privacyConfirmed: true }`。之后内容、答案键或来源类型真正改变时清除确认；重复提交相同的值不清除。
  - 发布还要求：阶段 1 有教师初步判断，开单答案键至少一项必开，每项检验指标都有答案；普通主动问诊案例还要至少一个关键问题（「发布前请至少标记一个关键问题」）。已授权脱敏病例直接展示完整对话，不要求配置关键问题。
  - CSV 中主动问诊案例每个已问或关键问题各一行，记录是否问到、第几问、是否关键。
- 挑战设置：
  - 两个创建接口都可带可选的 `topic`。`TeacherCase` 增加 `topic`、`difficulty`、`difficultyNote`、`difficultyAi`、`difficultyAiReasons`、`difficultyAiAt`。
  - 发布前必须设置专题、星级和分组（「发布前请选择分组」；单检查题可按 profile 自动归组）。修改专题、星级、说明、分组或题目来源不会清除隐私确认，已发布的题目也可以修改这几项。
  - 只要有学生提交过，星级就不能再改，这样已给出的积分不会变动。专题和说明仍可修改；提交时传入与当前相同的星级，不算修改。
  - AI 初评由服务端组装题目结构，包括问题数和关键问题数、开单各级别项目数及理由、检验项目和教师备注、所见数、各阶段教师判断。不含患者标识。AI 输出 `{ stars, reasons }`，stars 须为 1–5，reasons 最多 5 条。
- `caseCode` 仅大写字母、数字和连字符，最多 32 位，唯一。
- `maxUses` 为 1–500，修改时不能少于已用数；`expiresAt` 须晚于当前时间。建议每场试点一个码，场次结束后停用。
- 学生注册时邀请码会固化到账号的 `training_invite_id`。案例与场次是显式多对多关系：迁移 `V62__training_invite_case_assignment.sql` 会把已有场次分配到已发布基础题库；之后新建场次自动获得基础题库，教师发布的案例必须在发布前通过场次分配接口选择至少一个场次。修改分配只影响之后的列表、开始作答和排行榜可见范围。
- CSV 为 UTF-8 BOM，列：场次、案例编号、案例分类、专题、难度星级、学生编号、作答状态、本案得分率、阶段、条目序号、AI所见（分阶段病例为条目名称）、决定、理由、说明（开单行为答案键）、与答案键一致、本条已看来源数、本案例预览次数、用时秒。单检查案例的阶段列为「检查所见」；分阶段病例另有问诊、开单（每个所选或漏开的必开项一行）、检验判断行。以 `= + - @` 开头的单元格前加 `'`，防止表格软件执行公式。

| message | 场景 |
|---|---|
| 发布前请选择专题和难度星级 | 发布时未设专题或星级 |
| 已有学生提交，不能再修改难度 | 已有提交后修改星级 |
| 难度星级为1到5 / 专题无效 | 挑战设置校验，排行榜的 topic 参数同样校验 |
| AI 评估结果无效，请手动选择星级 | AI 返回的星级越界或格式不对 |
| AI 评估暂不可用，请手动选择星级 | ai-service 调用失败 |

数据库：挑战字段来自 `V51__training_challenge.sql`。Flyway 只在 admin-service 执行，inspection-service 为 `ddl-auto: validate`。部署新迁移时，要先重建并重启 admin-service，再重启 inspection-service，否则 inspection-service 启动会报缺列。

## 本地演示

`deploy/seed-data.sql` 预置邀请码 `DEMO1-TRAIN`（50 人，2030 年底过期），只用于本地，不预置学生账号。Mock 模式下同一邀请码也可用，另有虚构的分阶段病例 `SC-PNEU-01`（案例 2），教师端「从挂号创建」只接受挂号 9。
