# AI 智慧云脑诊疗平台 · 迁移进度

**最后更新**: 2026-12-18
**当前分支**: `perf/gap-02-performance`
**活跃功能**: GAP-02 排班查询。患者页面路径已在本机 headless Chrome 验收；Issue #3 仍打开、状态 In review

## GAP-02 排班查询（2026-12-18）

- `GET /api/registration/schedules` 按科室一次查排班，并按排班 ID 批量查号段。Redis 读模型 TTL 正好 3 分钟；31 天以后的日期不进缓存。写路径在提交后失效，Redis 失败时继续查库。
- 索引迁移是 `V83__schedule_availability_indexes.sql`，只删除未被执行计划选中的草案索引。`V82` 预留给 Track B #19。捕获到的 Hibernate 计划仍有 filesort。
- 应用侧 SQL 次数：优化前约 62 次；缓存未命中 3 次（科室 + 排班 + 号段）；缓存命中仍查 1 次科室。库内实体近似计时不是 HTTP。
- 同一 MySQL 数据、同一 Node 脚本。优化前 `0708bc7` 在 8086，优化后在 8085。10 并发时 P50 从 291.66 ms 到 39.81 ms，QPS 从 32.18 到 216.57，错误率都是 0。优化后窗口是预热后的缓存命中。原始 JSON 在 `docs/performance/GAP-02-http-before.json` 与 `GAP-02-http-after.json`。
- 验证：registration-service 指定测试 33 项通过。报告见 `docs/performance/GAP-02-performance-report.md`。AI 长任务对本 Issue 为 N/A，不阻塞关闭。患者页面未打开，该项仍未勾选。Issue #3 保持打开。
- 收尾：k6 脚本改为固定 UTC+8 日期，业务失败计入 `business_error_rate`。本机没有 k6，未实跑；Node `--self-test` 再次通过。本机库没有 `flyway_schema_history`。若别处留有草案 V82 记录，Track B 合并前需要清理。2026-12-18 经网关 8080 单请求返回 200、60 条，不是阶梯分位。
- 页面验收：headless Chrome 登录本地合成账号 `patient001`（显示名「性能演练患者」，只补了登录行），经 Vite 5173 代理到网关 8080。选择科室 9101、就诊日 2026-12-19 后，DOM 为 30 名医生、420 个号段；排班响应 `data.length` 为 60。点选 `08:00-08:30`，进入确认页后再返回，页面仍可操作。未提交预约。证据在 `docs/performance/GAP-02-page-validation.json` 与两张 PNG。1367 ms、13 ms 是脚本墙钟，不是新的阶梯分位。auth-service 需给 `EncryptedApiFilter(AuthProperties)` 加 `@Autowired` 才能启动，过滤行为未改。Issue #3 仍打开。

## 全栈重构 Wave 1 · P0-A（2026-12-17）

- 将 33 个 JBHI/LUNA25 研究文件从 `services/lesion-imaging` 无损迁出到 `research/jbhi-scale-gate`，实验脚本使用 `jbhi` 与 `experiments` 导入，通过 `PYTHONPATH=research/jbhi-scale-gate:services/lesion-imaging` 单向复用生产影像脚本。
- 补齐 5 个公开 AIC/P1 聚合回执的跟踪规则，并在 checksum 脚本中规范 `.ps1` 的 LF 哈希，恢复 `artifacts/aic-evaluation/checksums.json` 在干净检出上的 453 文件一致性。
- 验证：干净克隆下 `pytest services/lesion-imaging/tests -q` 197 项通过（无 scipy），`pytest research/jbhi-scale-gate/tests -q` 4 项通过，`bash scripts/ci/aic-p0.sh` 退出码 0；临床门禁继续按要求保持 `UNSCORABLE`。

## AIC P0 两周计划首轮落地（2026-10-09）

### P0 复核与 CI 门禁补强（2026-10-09）

- 证据声明的范围、声明 ID 和追踪 ID 不再携带挂号、患者、问诊或数据库自增 ID；新增稳定 SHA-256 不可逆引用，并保持 `REVIEW_REQUIRED` 附加原因下的声明边。
- 影像工作流合并证据摘要时保留每条声明到来源的映射；回归测试覆盖附加门控原因不会清空证据面板。
- 新增 `.github/workflows/aic-p0.yml`，自动执行静态隐私/患者划分门禁、后端 Maven、四个前端测试/类型检查/构建和影像 Python 测试；真实标签缺失时保持 `UNSCORABLE`。
- 重新生成 146 个文件的 SHA-256 清单。当前临床标签仍为空，不能宣称临床效果或算法提升。
- 验证：common-service-lib 127、ai-service 296、inspection-service 186 项通过；doctor-workstation 324、患者端 276、landing-page 38、admin-management 158 项前端测试通过；四个前端类型检查/构建通过；P0 静态门禁通过。

- 新增声明级证据合同 `AiEvidenceClaim`，统一记录声明、来源、来源版本、审核状态、患者/订单范围、支持状态和冲突类型；影像分析与检查报告均输出声明到来源的映射，旧响应构造保持兼容。
- `EvidenceGateService` 现在按声明门控：来源失效、范围不匹配或非法引用为 `BLOCKED`；来源未审核、声明未支持、冲突或资料不完整为 `REVIEW_REQUIRED`；只有有版本且已审核并支持的来源才进入 `READY_FOR_REVIEW`。该状态仍要求医生确认。
- 医生端证据面板支持展开声明级明细，显示来源 ID、版本、审核/支持状态和冲突；影像、检验、分诊、病历和处方审核入口保留旧字段兼容。
- 临床标签 schema、病例清单、标注协议和评测器升级为患者级 v2：固定分母、重复标注至少间隔 7 天、患者跨 split 或字段不完整时保持 `UNSCORABLE`。当前清单仍为空模板，不能报告临床效果。
- 评测环境示例明确开启 `INTERNAL_AUTH_ENABLED=true` 与 `INTERNAL_SERVICE_AUTH_ENABLED=true`，并提供无密钥静态 P0 校验脚本；真实密钥、原始患者数据、原始影像和完整 Prompt 不进入仓库。
- 真实病例采集安全测试覆盖角色/本人挂号权限、阶段缺失阻断、幂等、隐私字段和媒体路径不外发，inspection capture 专项 5 项通过；AI 门控专项 34 项通过，医生端 Vitest 323 项、生产构建通过。
- 待补：临床/药师/影像专家真实标注、授权记录、许可证与训练重叠证明，以及四组门控消融的真实模型运行结果。

## 阿里云短信认证接入准备（2026-10-08）

- 患者端手机号验证码链路支持阿里云号码认证服务（Dypns）配置，AccessKey、方案编码和模板编码只从服务器环境变量读取，仓库不保存任何密钥。
- 未配置阿里云时保留本地 Mock 验证码，账号密码登录不再向占位手机号发送短信；手机号登录才发送并校验真实验证码。
- 已补充 `deploy/.env.example`、配置中心占位项、手机号与验证码绑定校验，并移除患者端发送成功后自动填入 `123456` 的行为。
- 验证：auth-service 编译通过，CaptchaService 与 PatientAuthController 16 项测试通过；landing-page 与患者端构建通过，患者端 `vue-tsc --noEmit` 通过。待配置新密钥、Dypns `SchemeName` 和模板编码后再部署实发测试。

## AIC 学科交叉项目总纲（2026-10-05）

- 新增 `docs/AIC算法创新赛_学科交叉项目总纲.md`，统一整理项目定位、总体架构、端到端流程、学科交叉矩阵、五类核心创新、AIC 评测设计、五分钟演示主线、实施状态和答辩表述。
- 对外叙事固定为“多源证据绑定—风险门控—人工确认—可追溯评测”，平台功能作为应用载体；影像算法单独强调固定物理视野、多尺度编码、结构化属性、BGE 重排和加权 RRF。
- 文档明确区分已实现工程能力、可演示流程和待临床验证内容，临床标签缺失继续使用 `UNSCORABLE`，不把技术试算写成医学效果。

## AIC 竞赛版 AI 辅助医疗平台补强（2026-10-03）

- 统一引入 `AiEvidenceSummary`、`EvidenceGateService` 和 `AiEvidenceTrace`：分诊、检验、检查影像、处方审核、病历草稿和问诊响应现在携带可选证据门控状态、来源计数、原因码和追踪 ID；无来源、未审核来源、冲突、低支持度结论会进入 `REVIEW_REQUIRED` 或 `BLOCKED`。
- `V63__ai_evidence_trace.sql` 为 `ai_call_log` 增加结构化追踪列；日志只保存来源数量、规则命中、模型版本、耗时和复核状态，不保存患者原文、原始影像、Prompt 或完整模型响应。正式病历保存继续要求医生明确确认。
- 医生端新增统一 `EvidenceGateBadge`，显示 AI/规则来源、证据数量、审核状态和人工复核原因；患者端显示简化的 AI 标识与参考依据，学生端不返回内部证据追踪或患者身份字段。
- 新增 AIC 评测材料：临床标注 schema、单专家标注协议、病例清单、平台评测脚本、影像患者级冻结/泄漏证明、基线与消融评测约束、复现说明、局限性、算法说明、答辩脚本和 SHA-256 清单。临床标签缺失时指标严格输出 `UNSCORABLE`；重复标注时间戳必须带时区且至少间隔 7 天。
- 患者注册增加隐私政策与敏感个人信息处理条款版本、同意时间审计（V65），并更新隐私政策与合规评估材料。
- 验证：后端全模块 `mvn -DskipTests package` 通过；证据/检查/检验/分诊/处方专项测试通过（129 项）；consent 生命周期、inspection-service、auth-service 和 notification-service 受影响测试通过；doctor-workstation Vitest 48 文件/291 项、类型检查和生产构建通过；患者端 Vitest 24 文件/228 项、类型检查和生产构建通过；管理端 Vitest 19 文件/153 项、类型检查和生产构建通过；影像 Python 文件 `py_compile` 和重复标注校验冒烟通过。
- 仍待外部完成：临床标注集和独立测试数据、数据集商业许可确认、模型备案/医疗器械属性判断、隐私影响评估。当前环境没有 pytest 包，影像 Python 单元测试未执行；ai-service 全量测试仍有既有 H2 多列 ALTER 与 Windows 默认编码问题，未将其误记为本次功能通过。

## 医学语料第二批：引用依据、药品知识库、标准编码、评测集、助教教学资料、题库审核、权威来源、合规评估 V57–V60 (2026-10-01)

原则：只建结构和工具，不预置任何剂量、阈值、编码或指南原文，数据由对应专业人员录入并签名。
- AI 引用依据：分诊、健康建议、检验结果解读返回 `references`（标题、出处、版本、审核状态）；患者端「参考依据」折叠区，医生端结果解读标「已经/未经医学审核」；红旗命中引用「紧急警示信号规则（待临床复核）」。
- 药品知识库（V57）：`drug_knowledge`、`drug_interaction`，空表；管理端「药品管理 › 处方审核药品知识」录入，来源必填，标为已审核须填药师。处方审核规则引擎据此查过敏类别、禁忌、单次/日剂量（单位一致才比）和相互作用；建议首句如实写明知识库未配置或哪些药品未收录；提示词禁止模型自行给剂量数字。
- 标准编码（V58）：`diagnosis_code` 字典由管理员在「系统配置」上传国家临床版 ICD-10 CSV（有错误整批不入库）；病历诊断旁可选编码，保存时校验在字典内；`lab_item.loinc_code`、`exam_item.standard_code` 字段已建未填。
- 评测集：`docs/evaluation/ai-safety/cases.json` + `node scripts/eval-ai-safety.mjs`，规则可判的红旗 10 例、处方覆盖说明 1 例；科室推荐和结果解读需医生标注，标为 PENDING。
- 助教：讲解前检索 TEACHING 场景教学资料（上传须填出处和版本），讲解附「讲解参考」；无资料时注明只依据教师答案。
- 题库审核（V59）：`training_case_review`，教师端「题库医学审核」逐题签名（通过/需修改，需修改须写意见，不能审自己出的题）；记录内容指纹，题目内容改动后显示「待复审」；专题覆盖表按方向×专题统计已发布与已审核题量，按方向列出无题专题（目前临床思维、检验判读均缺神经）；不代表已对照考纲。
- 权威来源（V60）：预置国家药监局药品公告、公告通告、国家医保局政策与动态、WHO Fact sheets 四个列表页来源，全部停用，启用前须确认使用条款和审核人；国家卫健委、疾控中心、器审中心对程序访问返回 412/445/202，未预置。
- 验证：新增后端测试 16 项、前端 2 项；ai-service 265、inspection-service 159、admin-service 47、outpatient-service 35 项，仅既有失败；三端 Vitest、vue-tsc、build 通过。已部署，V57–V60 已执行；评测集 11 通过、0 失败、5 待医生标注。
- 合规评估：`docs/compliance-assessment.md`（工程自查，非法律意见），主要缺口：患者端无隐私政策和敏感信息单独同意、AI 辅助判读的器械属性待界定、大模型备案与隐式标识、CQ500 仅限非商业。

- 分诊红旗：`TriageRedFlags` 在调用模型前检查患者原话（胸痛、卒中征象、呼吸困难、意识改变、大出血、剧烈头痛/腹痛、严重过敏、中毒、孕期出血、严重外伤、≥40℃、自伤念头），带否定词处理；命中即高风险、提示 120/急诊，自伤类另给 110 和心理援助热线 12356，不调用模型。关键词清单需临床人员复核。
- 外发脱敏：病历、处方生成、处方审核、结果解释提示词不再带患者姓名；`LlmClientService` 统一经 `PromptRedactor` 屏蔽自由文本中的手机号、座机、身份证号和邮箱；AI 调用日志不再记姓名。
- 危急值：V55 新增 `lab_critical_rule`（不预置数值，由检验科按本院制度在管理端「检验项目 › 危急值规则」录入，须填制度依据，修改留审计）和 `lab_critical_event`；检验提交时只比对已核对、单位一致的数值指标，命中写入事件、在结果上标「危急值」并通知开单医生；门诊医生在「危急值」页填写处置说明确认闭环。
- AI 标识：患者端新增 `AiNotice`，健康陪伴和健康建议页补「AI 生成 / 规则生成」标识与就医提示。
- 知识台账：V56 给知识文档和规则表加出处、版本、审核状态字段，现有内容全部标为未审核、出处「团队编写」；3 篇无正文的早期种子文档停用并注明原因。
- 验证：ai-service 新增 TriageRedFlagsTest 34 项、PromptPrivacyTest 4 项；inspection-service 新增 LabCriticalValuesTest 5 项及 LabWorkflowServiceTest 2 项；admin-service 新增规则校验 2 项；前端危急值页 3 项。三端 Vitest、vue-tsc、build 均通过。既存失败：ExamDeviceUsageServiceTest 1 项、KnowledgeUpdateServiceTest 5 项（H2 不支持 V34 多列 ALTER）、RagTextExtractorTest 6 项（测试用平台默认 GBK 编码），均与本次无关。真实接口已验证红旗、危急值权限与校验。

## 实训端来源与隐私链路补齐 + 防丢作答 V54 (2026-10-01)

- 单次检查题：创建时必须选数据来源类型；原图复制到 MinIO `training/`，ref 改为 `M{n}:{page}`，学生预览只读副本（旧题仍读原附件）；快照带隐私令牌，隐私扫描覆盖标题、说明、答案键、来源、AI 所见、教师所见和 PDF 文字层；发布前与分阶段、检验题一样须选来源类型并完成隐私确认（`requirePublishable`）。
- 隐私确认只在内容真正改变时清除，重复提交相同答案键不再清掉确认；教师页发布单次检查题只发 `{ status }`，答案键有未保存修改时禁止发布；旧草稿可补选来源类型。
- 学生端详情只返回来源类型，不再返回教师填写的来源说明；`LeaderCase` 增加 `provenanceType`，专栏卡片显示数据来源；修正临床、检验专栏说明文案。
- 真实脱敏栏目加题型、作答状态筛选和分页（每次 6 题）；案例列表只加载一次，刷新期间不重复请求。
- 三个作答页统一用 `guardUnsaved`：有未保存作答时，站内跳转弹窗确认，刷新、关闭由浏览器提示（覆盖检查所见、问诊判断、开单、检验判断和剧本当前步骤）。
- V54：题库 17 道 PTB-XL / CQ500 单次检查题补 `provenance_type = PUBLIC_DATASET`；`seed-exam.mjs` 创建时带来源类型，发布前先确认隐私。
- 验证：inspection-service 150 个测试中仅既存的 ExamDeviceUsageServiceTest 1 个错误；新增 ExamCaseFreezeTest 7 项。doctor-workstation Vitest 44 个文件 / 281 项通过，vue-tsc、build 通过；`seed-exam.mjs --dry-run` 通过。

## Student profile dashboard (2026-10-01)

- Replaced the student `/profile` branch with a learning dashboard: identity summary, progress metrics, continue-learning card, recent completions, inline student ID settings, and workspace links.
- Added `useStudentDashboard` to compose the existing profile, case list, leaderboard, and study report endpoints with independent module failures.
- Student accounts do not request doctor statistics, schedules, or professional profiles from this page.
- Verification: doctor-workstation Vitest 42 files / 267 tests passed, `vue-tsc --noEmit` passed, and `npm run build` passed.

## 实训基础题库第一批 + 专栏 V52 (2026-09-29)

- 结构（V52）：training_case 增加 track、group_code、origin。
  - 学生端分四个专栏：临床思维、影像识别、心电图判读、检验判读。专栏由题型决定。
  - 临床题按主诉分组（发热、胸痛与心悸、腹痛、乏力、头晕、排尿与口渴异常），不再按系统分组，避免泄露诊断方向。所有题目的 topic 在本人提交前返回 null。
  - 新题型 LAB_READING：只给检验报告，逐项判断高、低、正常。
  - 排行榜支持 `?track=&group=`。题目标注「基础题库」或「导师新题」，导师题发布 14 天内显示为新题。
- 基础题库脚本在 `deploy/training-library/`（见其 README）：
  - 用 validate.mjs 离线校验，用 seed.mjs 写入虚构就诊，走教师接口建题，经 AI 初评、带教确认、隐私确认后发布。
  - 可重复执行，已发布的题目跳过。
- 线上共 23 道已发布题目，全部 origin=LIBRARY，隐私已确认：
  - 临床思维 13 道：新增 10 道，各主诉组 1★、2★ 各一道；case 2 归入排尿与口渴异常，case 3 归入乏力，所以乏力组为 3 道。
  - 检验判读 10 道：血常规、生化、内分泌、尿便、感染与炎症各 2 道，每道设 1–2 个参考范围陷阱。
- AI 初评普遍比带教确认高 1–2 星：新题 AI 给 2–4★，确认为 1–2★。AI 的理由多是泛泛的「需要主动问诊、需要排除鉴别诊断」，没有区分题目的真实难度。星级以带教确认为准，AI 分只作参考。
- 数据约定：双侧范围含界值；数值不能恰好落在单侧界值（如 `<0.05`）上，M() 遇到这种情况会报错。
- 顺带修复：`--fg-soft` 是浅灰背景色（93% 亮度），实训相关 14 个页面和组件误把它用作文字颜色，说明文字、卡片副标题和未选中的标签几乎看不见。已统一改为 `--muted`。
- 验证：见 feature_list.json 中的 `feat-training-library`。
- 第二批（未做）：影像与心电图题，数据集用 PTB-XL（心电图）、LIDC-IDRI（胸部 CT）、Mendeley 超声数据集、CQ500（头颅 CT，仅限非商业）。答案键按数据集标签起草，由带教确认后发布。

## 实训挑战榜 V51 (2026-09-29)

- 学生端「实训挑战」：
  - 题目按临床专题分组（呼吸、心血管、消化、内分泌代谢、血液、神经、影像判读、综合），组内按星级升序排列。
  - 排行榜分总榜和专题榜，显示学生编号，自己那一行高亮。
  - 顶部显示我的积分、名次、完成数和平均得分率。
  - 做完题后显示「本题得分率 x%，获得 y 分（满分 z）」。
  - 陷阱类型 category 不再展示给学生。
- 星级由 AI 初评、教师确认：
  - 管理页每个案例有「挑战设置」：专题、星级、说明，以及「AI 评估难度」按钮。AI 给出的星级和理由只作参考，点「采用」后才填入。
  - 发布前必须设置专题和星级。有学生提交后星级锁定，专题和说明仍可修改。
- 计分规则见 docs/api/doctor/training.md。得分率在提交时写入 `training_attempt.score_rate`。
- 线上数据：case 2 SC-T2DM-01 为内分泌代谢 2★（AI 两次分别给 2 和 3），case 3 SC-IDA-01 为血液 4★（AI 两次都给 3，教师按线索隐蔽程度上调为 4）。两题仍为已发布状态，case 2 不需要下线，作为入门题。
- 研究数据注意：挑战榜上线后采集的作答都带有排行榜条件，学生可能为了积分改变作答方式，例如为避免扣分少开单，或刻意多问。和之前采集的数据对比时要作为一个变量处理。
- 部署注意：Flyway 只在 admin-service 执行。新迁移要先重建并重启 admin-service，再重启 inspection-service；这次曾因顺序反了，inspection-service 启动时报缺少 score_rate 列。
- 验证：见 feature_list.json 中的 `feat-training-challenge`。

## 实训：主动问诊 + 高难度案例 SC-IDA-01 (2026-09-28)

- 修复：服务端未开始作答时返回 `NOT_STARTED`，前端把它当成已开始，所以不显示「开始作答」。已改为用 `attemptStarted()` 判断，并补了测试。
- 主动问诊（阶段 1）：
  - 教师可以为问诊阶段配置问题，分问诊和查体两类，并勾选关键问题。
  - 学生开始时只看到年龄、性别、过敏史和主诉，逐题点击后才看到对应回答。提交后显示全文，给出关键问题命中数和漏问列表，第 4 步对照也会列出。
  - 服务端负责屏蔽未问的回答。`asked` 只能通过 `POST /cases/{id}/stages/1/questions/{qid}` 写入，每次提问记录 `QUESTION_ASKED` 事件。CSV 中增加逐题行。
  - 没有 questions 的旧案例不受影响。前端新增 ConsultQuestionPanel，StagedCaseEditor 可以编辑问题，mock 同步。
- 新案例 case 3 SC-IDA-01「老年女性乏力、活动后气短」，已发布：
  - 虚构 patient 12（enabled=0），registration 30。诊断为缺铁性贫血，需排查结直肠肿瘤。
  - 23 个问题中有 7 个关键问题：体重、排便、用药、绝经后出血、家族史、睑结膜、腹部。
  - 开单必开 5 项：血常规、网织红细胞、便隐血、胃镜、结肠镜。骨髓穿刺、冠脉 CTA 等列为不必要。
  - 11 项检验中有 4 个陷阱：
    - Hb 应套用女性参考范围。
    - NEUT% 为 75.0，正好在上限。
    - RET 在参考范围内，但相对贫血程度属于代偿不足。
    - CEA 应按非吸烟者范围判断。
  - 标题不透露诊断。
- 验证：
  - StagedTrainingTest 7 项通过，inspection 仍只有已知的 1 个失败。
  - doctor-workstation vitest 217 项、vue-tsc、build 都通过，inspection 容器已重建。
  - 用临时学生经网关走完整流程：未问的回答不返回，伪造 `asked` 被忽略，漏问的关键问题正确列出。临时数据已清理。
- 待定：旧的 SC-T2DM-01（case 2）难度偏低，仍是已发布状态，是否下线由用户决定。

## 首个可发布实训案例 SC-T2DM-01 (2026-09-28)

- 只在本地库中写入了数据，没有改代码。虚构病例「新诊断 2 型糖尿病」由 SQL 写入：patient 11（`vp-train-dm01`，enabled=0，不能登录）、registration 29、病历和问诊记录，以及检验单 50/51/52（血糖、糖化血红蛋白、血脂四项），每张单都有 snapshot_json。没有检查单，所以不需要影像确认。
- 由 doctor005（周平）通过教师 API 冻结为分阶段案例 2，数据来源为 FICTIONAL。填写了问诊初步判断；开单答案键为必开 3 项（LAB:5/36/33）、可选 5 项；6 项检验指标都有答案。privacyHits 为空，隐私确认后已发布。
- 验证结果：学生 S01 在列表中能看到该案例，3 个阶段都是 LOCKED，没有返回 content 和 key；管理端 `/api/admin/training/cases` 显示已发布、虚构、周平确认隐私；教师视图中找不到患者姓名、电话、用户名、挂号号或单号。

## 管理后台重组 + 实训教学模块 V50 (2026-09-28)

- 管理后台从 5 个域改为 6 个：新增「实训教学」，包含教学总览 `/teaching`、案例、场次与邀请码、学生。「人员」下不再有学生，`/students` 重定向到 `/teaching/students`。首页在有 `admin:training:read` 时显示实训摘要卡。删除两个未挂路由的死页面 ManagementOutcomesView、StatisticsVisitsView。
- 管理端只监督，不出题：
  - 案例列表只含元数据和作答计数。可以下线已发布案例，下线原因必填并写入审计。
  - 场次和邀请码可以新建（明文只显示一次，creator_type=ADMIN）、停用、延期和扩容。
  - 学生启停改走 `/api/admin/training/students/{id}/status`，非学生账号返回 404。
  - 支持 CSV 导出。
- 后端：
  - inspection-service 新增 `InternalAdminTrainingController`。教师侧的邀请码和导出逻辑抽成不依赖 DoctorAccount 的方法，教师接口行为不变。
  - admin-service 新增 `AdminTrainingController`，移除 `/api/admin/users/students`。
  - common-service-lib 的 AbstractInternalClient 增加 put。
- V50：
  - training_invite 加 creator_type 列。
  - 新增权限点 `admin:training:read`、`admin:training:manage`。
  - 新增角色 `TEACHING_ADMIN`，只有首页和实训教学菜单。
  - AUDIT_ADMIN 获得只读权限。
  - `admin:doctors:manage` 的 api_pattern 恢复为 V44 原值。
- 验证：
  - 后端测试：auth 125、admin 71、common 40 通过；inspection 101 个测试中只有 1 个已知失败（ExamDeviceUsageServiceTest，与本功能无关）。
  - 前端：admin-management vitest 153、vue-tsc、build 通过。
  - 4 个容器已重建，V50 已应用。
  - 网关冒烟：超级管理员访问 training 各接口返回 200；学生状态接口传医生 id 返回 404；下线不带原因返回 400；CSV 返回 200。
  - 临时 TEACHING_ADMIN 账号：training 接口返回 200，users/doctors、users/patients、rbac 返回 403；新建邀请码 creatorType=ADMIN、明文只返回一次、停用成功。测试后账号、邀请码和相关审计已清理。

## 管理端：实训学生单独视图 V49 (2026-09-28)

> 已被上节 V50 取代：页面移到 `/teaching/students`，接口改为 `/api/admin/training/students`。

- 医生列表（`/internal/admin/doctor-accounts`，管理端和药房操作员查找都用它）排除 `role_id = student`。
- 新增 `GET /api/admin/users/students`（auth-service `StudentAccountQuery` 以 SQL 读 doctor_account + training_invite + training_attempt），返回编号、场次、注册时间、已开始/已提交案例数。
- 管理端「人员 › 实训学生」页 `/students`：可搜索、按场次/状态筛选，启用/禁用复用 `doctor-account/status`。V49 把 `admin:doctors:manage` 的 api_pattern 扩到 `users/students`。
- 验证：auth/admin/prescription-service `mvn test` 通过；admin-management vitest 148、vue-tsc、build 通过；auth、admin、admin-web 容器已重建。经网关确认医生列表 9 人、不含学生，学生列表返回 S01；禁用后 S01 登录 403，冒烟后已恢复启用。

## 实训模式：分阶段虚拟病人 V48 (2026-09-28)

- 学生按 1 问诊 → 2 开单 → 3 结果判断的顺序作答，第 4 步与教师答案对照。每阶段提交后锁定并显示教师答案，第 3 阶段统一按教师开单给出结果。
- 教师（doctor / exam / lab）在 `/training-manage` 输入挂号编号创建病例草稿，可编辑阶段 1 文本、三个阶段的答案键和检查所见答案键。需通过隐私扫描并勾选核对后才能发布。网关 teacher 路径放宽到这三种角色。
- 前端：新增 `TrainingStagedCaseView`，以及 `ConsultRecordCard`、`OrderItemPicker`、`LabResultTable`、`OrderCompare`、`StagedCaseEditor` 组件；从 `TrainingCaseView` 抽出 `FindingJudgePanel`。Mock 带虚构病例 `SC-PNEU-01`。
- 验证：
  - StagedTrainingTest 5、TrainingServiceTest 11、gateway-service 测试通过。
  - vitest 214、vue-tsc、build 通过。
  - V48 已应用。经网关的虚构病例端到端冒烟通过（开单只含检验），数据已清理。
- 仍失败：`ExamDeviceUsageServiceTest.historicalCompletionDoesNotInventDeviceUsage`（设备登记模块，与本功能无关）。
- 管理端医生列表显示学生账号：已按「单独学生视图」处理，见上节 V49。

## 实训模式 D4 后端 + D5 前端 (2026-09-28)

- 按 `docs/training-mode-design.md` 实现。V47 建 training_case / attempt / answer / event / invite 五张表，doctor_account 加 `training_invite_id`。
- 学生凭场次邀请码在 `/student-register` 自助注册（role 固定 student，统一错误提示，IP 限流 5 次/分钟）；网关对 student 先行白名单，只放行 `/api/training/**`（不含 teacher）和通知。
- 学生端 `/training`、`/training/:id`：先看原图才能作答（服务端写 SOURCE_PREVIEWED），提交后锁定并显示教师版与答案键。教师端 `/training-manage`（exam）：邀请码、案例草稿、答案键、发布/下线、CSV 导出。
- 验证：TrainingServiceTest 11、auth-service 71、gateway-service 92 项通过；doctor-workstation vitest 206、vue-tsc、build 通过；容器重建后 V47 已应用，网关冒烟通过，冒烟账号和测试邀请码已清理。
- 本地演示邀请码 `DEMO1-TRAIN`（seed-data.sql，仅本地）。未做：真实案例发布（依赖 D3 影像）、D5 批量预生成。
- 注意：Git Bash 下 curl `-d` 直接带中文会被后端判为"请求体格式错误"，用 `--data-binary @file` 发 UTF-8 即可，浏览器不受影响。

## 检查影像 AI 提速：换模型、多批并行、流式进度 (2026-09-28)

- 默认视觉模型改为 `Qwen/Qwen3.6-35B-A3B`；合成样图单次 1.4–2.6 秒（原 Qwen3-VL-32B 为 8–51 秒且测量误读），尚未用真实病例复核医学效果。详见 `docs/research/exam-ai-latency-analysis.md`。
- 同一任务的 6 张一批最多 3 批并行，结果按顺序合并，任一批失败则整体失败。
- ai-service 流式读取模型输出，并通过 NDJSON 内部接口只回传 token 计数；医生端在处理中显示“已接收 N 个 token · 已等待 X 秒”。结果仍须完整校验后才展示。
- 验证：ai-service ExamModelClientTest 40 项、ExamAiServiceTest 26 项通过；common-service-lib 125 项通过；inspection-service ExamWorkflowServiceTest 13 项通过；doctor-workstation ExamAiWorkspace 10 项、vue-tsc 与 build 通过。
- 未解决：inspection-service `ExamDeviceUsageServiceTest.historicalCompletionDoesNotInventDeviceUsage` 失败（设备登记模块，本次未修改）；容器需重新 build 后生效。

## 患者端胸部 CT 病灶 3D 可视化首版 (2026-09-25)

- 参考并采用 `visual-symptom-explorer` 的 Z-Anatomy/BodyParts3D 模型资产，复制为患者端本地 `human-neutral-v1.glb`；随包提供 Draco 解码器、`ATTRIBUTION.md` 和 CC BY-SA 4.0 署名链接。模型只用于解释大致解剖区域，不作为医学测量或诊断工具。
- 患者端检查详情仅对胸部 CT / RADIOLOGY 请求病灶视图，支持 READY、EMPTY、UNSUPPORTED、UNAVAILABLE；Three.js 模型可拖动旋转、缩放、重置视角，红色病灶标记与右侧列表双向联动，信息卡展示位置、检查所见、测量、医生说明和医生确认来源。
- 医生端确认流程新增病灶编号、器官、侧别、解剖位置、归一化坐标、测量文字和医生说明；inspection-service 在最终检查提交事务内写入 `exam_lesion` 快照，患者接口校验检查归属且不提供写入能力。坐标轴为 x 右到左、y 足到头、z 背到前，范围 `[-1,1]`。
- 模型加载失败、WebGL 不可用和非法坐标均保留文字列表并给出降级提示；信息卡固定提示患者以正式报告和面诊意见为准。同步更新患者 API 文档、网关患者访问测试、Mock 路由和前端类型。
- 验证：患者端 `npm test -- --run` 通过（20 个文件、187 项），`npm run type-check` 通过，`npm run build` 通过。当前环境没有 `java`、`javac`、`mvn` 或 Maven Wrapper，因此 inspection-service / gateway-service Java 测试尚未执行；医生端既有测试类型/单元失败与本功能无关。
- 真实联调修正：inspection-service 的 `ExamItem.category` 实际值为 `影像检查`，患者端此前只识别 `RADIOLOGY/影像`，导致真实胸部 CT 不会请求病灶接口；已统一抽出 `isChestCtExam` 并兼容 `影像检查`，新增回归用例（患者端测试现为 189 项）。

## 四项检查工作流实现 (2026-09-20)

### 本次提交状态

- 四类识别提示词已内置，取消医生必填范围，异常优先、每处一句，资料缺口集中说明。既有JSON字段、引用及人工确认校验保留。
- 工作区增加加载图标、候选所见和草稿分页；影像独立限高，避免长报告拉伸。对应Stitch提示词已更新。
- 模型客户端增加JSON输出约束、明确错误分类、一次早期连接重试；报告引用兼容数字字符串并严格校验真实chunkId。
- 最新验证：ai/inspection及公共库回归通过，模型客户端31例；前端10项组件/API测试及生产构建通过。当前超声附件只读复测返回1条所见、描述54字、3项待补信息，未覆盖已有结果；医学效果仍需医生评价。
- 已更新本地AI和检查服务。识别耗时追溯见 `docs/research/exam-ai-latency-analysis.md`，未承诺固定响应时限。密钥及Python缓存不入库。

- 新增稳定检查配置、真实 base64 多图输入、PDF 逐页文字与渲染；每批6张、单次24页，附件用途／顺序／页码／器官可核对。
- inspection-service 保存异步任务、候选所见、确认历史和草稿；确认、编辑失效、生成、采用、提交独立校验，旧AI文本不能绕过。上传确认使用新对象键，来源快照含ETag；取消检查自动生成，保留手工完成。
- ai-service 新增独立 `cloudbrain_exam` 集合与 `chunkId` 召回，四项和器官隔离、启用版本过滤、混合检索最多5片段；模板单独加载、无命中不补建议、错误引用拒绝。
- 医生端两阶段工作区可逐条修改所见和查看来源；管理端支持导入、启停和重建检查知识索引。V23/V24新增数据结构和8份项目规则／空槽模板；这些不是外部临床规范。
- 验证：后端4模块及公共库相关测试共272项通过，含23项检查专项；前端4专项测试通过；医生端、管理端构建通过。临时MySQL库迁移验证4个检查配置及8份文档、8片段，验证后删除临时库，业务库未改动。
- 类型检查：医生端12处既有测试类型错误；管理端1处既有useAiConfig载荷错误，无新增实现文件错误。
- 初次旧候选模型探针返回403；重新读取具体响应确认是`30003: Model disabled.`，并非用户设置Key限制。同一API Key列出可用视觉模型，`Qwen/Qwen3-VL-32B-Instruct`双图和六图颜色与顺序测试均通过，已更新默认视觉模型及本地VISION_MODEL，未更改凭据。已记录20个固定评估场景，真实授权图片与医生标注尚待补齐，不能视为临床效果验证。
- 交付说明：`docs/exam-ai-workflow.md`；样例定义：`docs/evaluation/exam-ai-cases.json`。后续已完成本地部署（如下）；未进行浏览器截图验收。

### 页面未配置／系统异常修复与本地部署

- 根因：新版前端访问旧后端，任务接口报NoResourceFoundException；业务库只到V21，无exam_profile_code。
- 已更新admin、inspection、ai容器并执行V22–V24迁移；修复医生实体代理离开事务后读取、AI配置循环依赖、检查Chroma v2接口兼容。数据保留。
- 通过真实网关验证订单5返回ECG_12LEAD、任务接口与附件页预览正常；已部署AI服务内部签名双图调用成功，未向模型发送患者图片；四类8份文档向量全部SYNCED。
- inspection/ai与公共库回归通过，新增ExamChromaTransportTest通过，git diff --check通过。运行验证脚本为scripts/verify-exam-runtime.py，部署脚本为scripts/deploy-exam-local.py。

## 最新变更 (2026-09-20)

**feat-exam-result-workspace-layout**：将检查结果页从固定三栏调整为通栏检查摘要与影像、报告双栏，修复临床诊断被窄卡片内的双列布局挤成竖排、下方大面积空白的问题。

- 临床诊断单独宽行显示，14px / 1.7 行高；开单医生移至元信息，检查目的与备注并列。
- 桌面影像与报告约 55:45 分配，工作区填充剩余视口；报告文本框参与高度分配，提交栏吸底；1200px 以下纵向排列、640px 以下摘要字段单列。
- 附件组件新增可选 workspace 模式：空态大拖拽画布、上传后大图预览、附件切换、放大查看及 PDF 打开入口。其它页面默认沿用原模式。
- `docs/design/exam-result-stitch-prompt.md` 提供布局说明与可直接粘贴的完整中文 Stitch 提示词，包含空态、已上传状态、AI 确认状态和响应式规则。
- 验证：`init.sh` 基线构建通过；修改后医生端 `npm run build` 通过（9.35s）；`npm run type-check` 仍报同样的 12 条既有测试文件类型错误，与修改前逐项比较无新增；`git diff --check` 通过。
- 限制：当前 computer-use 未发现可连接浏览器，未执行截图或真实交互视觉验收；未改变检查订单、上传或提交业务数据。

## 最新变更 (2026-09-19)

**feat-exam-record-with-ai (PR-3/5)**: 检查结果录入页升级为「订单 · 影像上传 · 结构化录入 + AI 辅助」三栏工作台。AI 请求携带 `attachmentIds` 与推断得到的 `examType`（CT/ECG/US/MRI/XRAY/OTHER），ai-service prompt 与 mock 服务按检查类型生成结构化报告文本，前端 AI 结果强制医生显式「应用到医生解读」才纳入。视觉 LLM 真接入留到后续 PR。

- **背景**：PR-2 只完成菜单收敛，录入交互还是纯上下双卡结构。用户要求「上传影像 + RAG/LLM 专业解读」，本 PR 打通端到端：前端上传 → 后端携带 attachment URL 与 examType → ai-service prompt 拼装模板 → 医生审查后确认应用。
- **本次实现**（PR-3）：
  - 后端 ai-service：`ClinicalResultContext` + `InternalAiClinicalInterpretRequest` 加 `List<String> attachmentUrls / attachmentDescriptions / String examType`；`InternalAiController.interpretClinicalResult` 透传新字段；`ClinicalResultPromptBuilder` 追加「检查类型模板」（按 examType 输出 CT/ECG/US/MRI/XRAY 各自的报告结构提示）与「已上传影像 URL 列表」；`MockClinicalResultInterpretationService` 生成的每条候选文本前缀「已收到医生上传的 N 张 X 影像。」。
  - 后端 common-service-lib：`AiInternalClient.ClinicalInterpretRequest` record 加 3 个字段。
  - 后端 inspection-service：`ClinicalResultAiInterpretationRequest` DTO 加 `List<Long> attachmentIds / String examType`；`ExamOrderService.interpretExamResult` 新增 `resolveAttachments`（`ObjectProvider<AttachmentStorageService>` 惰性注入 + `ExamAttachmentRepository.findAllById` + 校验 orderId & STATUS_READY + presign GET URL）+ `inferExamType(ExamItem)`（关键字匹配 CT/心电/超声/磁共振/X 光 → 归一化）+ `AttachmentContext` 内部 record；`ExamOrderService.completeExam` 与 `LabOrderService.completeLab` 内部 `new ClinicalResultAiInterpretationRequest(...)` 补两个 null；`LabOrderService.interpretLabResult` 里的 `AiInternalClient.ClinicalInterpretRequest` 补三个 null（不给检验附件传值，仅编译对齐）。
  - 前端 doctor-workstation：`types/index.ts` `ExamAiInterpretRequest` 加 `attachmentIds?: number[] / examType?: string`；新增 `src/utils/examType.ts`（`inferExamType`/`EXAM_TYPE_OPTIONS`/`examTypeLabel`）；`api/mockHandlers.ts` `/ai-interpret` 按 attachment 数量与 examType 分支返回三甲风格模板文本；`OrderResultView.vue` 引入 `.record-layout.three-col` CSS grid（≥1200px 三栏：订单 320 / 影像 flex / 录入 460）+ 集成 PR-1 的 `ExamAttachmentUploader`（`@change` 同步 attachmentIds）+ AI 交互重设计（`AI 辅助` 标签 + 「应用到医生解读 / 忽略 / 重新解读」三键 + `aiConfirmed` 状态 + 未确认徽章 + 空态引导）；`requestAiInterpret` 请求体携带 `attachmentIds`（`attachments.value.map(a => a.id)`）与 `examType.value`。
  - 文档：`docs/api/doctor/exam.md` `/ai-interpret` 段落补 `attachmentIds` + `examType` 字段说明表。
- **验证**：
  - 后端 `mvn -pl inspection-service,ai-service -am -DskipTests compile` → BUILD SUCCESS（common-service-lib 3.9s + ai-service 5.8s + inspection-service 3.8s，合计 14.5s）。
  - 前端 `vue-tsc --noEmit` 无新增错误（既存 `__tests__/` 与本次无关）。
  - 前端 `npm run build` → built in 9.03s；`OrderResultView-*.js` 从 10.79 kB → 17.05 kB（+6.26 kB / gzip +2.58 kB，主要来自三栏 layout + AI 交互块 + Uploader 集成）。
- **未做 / 遗留 PR-4..5**：视觉 LLM 真接入（Qwen-VL / GPT-4o 多模态 API）留给 PR-3b 或运维配置侧；PR-4 医院标准报告 PDF 生成；PR-5 患者档案时间轴与对比。lab 侧仍走单栏原布局，对称化留到未来。

## 上次变更 (2026-09-19)

**feat-exam-workbench-merge (PR-2/5)**: 检查模块 3 页合并为 2 页。侧边栏 exam 角色从「检查申请 / 检查管理 / 结果录入」3 项收敛为「检查工作台 / 患者档案」2 项；状态驱动操作列统一命名（PENDING→开始检查 / PROCESSING→录入结果 / COMPLETED→查看报告）；旧 3 条 path 保留为 redirect 兼容书签。

- **背景**：用户明确指出旧 3 页语义混乱——「检查管理」按钮写「录入结果」而「结果录入」按钮写「开始检查」，且申请页纯展示无交互；且 `lab-manage` 路径命名遗留（label 是「检查管理」但 path 走 `lab`）。
- **本次实现**（PR-2）：
  - 新增 `src/composables/useExamOrderList.ts`：抽出原 `ResultEntryView` 的 tab / keyword / loadOrders / handleStart 状态化逻辑，去掉 `isLabMode` 分支（本 PR 只动 exam 侧）；导出 `loading / keyword / activeTab / tabData / countTabs / filteredOrders / emptyDesc / refresh / loadTab / switchTab / onSearchInput / handleStart`。
  - 新增 `src/views/ExamWorkbenchView.vue`：使用上述 composable；状态驱动 3 操作按钮；「开始检查」成功后立即 `router.push('/orders/:id/result')`，从待检查到录入一步到位。
  - 新增 `src/views/PatientArchiveView.vue`：空态占位（`el-empty` + 规划提示时间轴/影像对比/AI 趋势），为 PR-5 铺路。
  - 修改 `src/types/index.ts`：新增 `export type ExamOrderStatus = 'PENDING' | 'PROCESSING' | 'COMPLETED'`。
  - 修改 `src/router/index.ts`：新增 `/exam-workbench` 与 `/patient-archive`；`/exam-orders`、`/result-entry`、`/lab-manage` 三条改为 `redirect: '/exam-workbench'`；`/exam-detail/:id` 的 `navId` 改为 `exam-workbench`。
  - 修改 `src/components/AppShell.vue`：`ICONS` 新增 `archive`；`ROLE_NAV.exam.items` 3 项改 2 项（工作台 + 档案）。
  - 修改 `src/views/ExamDetailView.vue`、`LoginView.vue`、`OrderResultView.vue`：清理 3 处 `/lab-manage` / `/exam-orders` / `/result-entry` 硬编码引用，统一改为 `/exam-workbench`。
  - 删除 `src/views/{ExamDoctorOrdersView, LabManagementView, ResultEntryView}.vue` 三个视图（内容已整合进 `ExamWorkbenchView` + `useExamOrderList`）。**未删** `ExamDetailView.vue`——路由保留供 PR-5 患者档案潜在复用。
- **验证**：
  - `npx vue-tsc --noEmit` 无新增错误（既存 `__tests__/` TS 错误与本次无关）。
  - `npm run build` → built in 8.47s；`ExamWorkbenchView-BY4i3moQ.js` 产物 5.47 kB / gzip 2.63 kB。
  - Grep 确认 `/exam-orders`、`/lab-manage`、`/result-entry` 全部剩余引用均已切换为 redirect 或替换为 `/exam-workbench`。
- **未做 / 遗留 PR-3..5**：`OrderResultView`（`/orders/:id/result` 三栏录入页）保持原状，等 PR-3 三栏 + AI 影像解读重设计；`ExamDetailView` 现无入口但保留；lab 侧 3 页保持不动，对称清理不在本 PR 范围。

## 更早变更 (2026-09-19)

**feat-exam-attachment-minio (PR-1/5)**: 检查模块重构的基础层。引入 MinIO 对象存储 + `exam_attachment` 领域模型 + 预签名直传/下载接口 + 前端上传组件，为后续影像 AI 解读、患者档案时间轴、报告 PDF 生成打基础。

- **背景**：用户要求把「检查申请 / 检查管理 / 结果录入」三页合并为「订单工作台 + 患者档案」两页；核心新能力是上传检查影像（心电图/CT/超声/MRI）→ RAG+LLM 生成三甲标准报告 PDF。附件存储走 MinIO 而非本地磁盘，以便后续与 OSS 对齐。
- **本次实现**（PR-1）：
  - 后端 inspection-service 新增 `com.cloudbrain.attachment` 领域：`ExamAttachment` 实体、Repository、DTO（Presign/Confirm/Response）、`AttachmentStorageService`（MinIO SDK 包装）、`ExamAttachmentService`（业务）、`ExamAttachmentController`（`/api/exam-order/attachments/{presign,confirm,list,{id}}`）。
  - 后端 config：新增 `com.cloudbrain.config.StorageProperties`（`cloudbrain.storage.minio.*`）+ `MinioConfig`（内部/预签名双客户端、启动时自动建 bucket）。
  - 后端 `InspectionServiceApplication` 扫描 + `pom.xml` 引入 `io.minio:minio:8.5.14`（父 pom 版本管理）。
  - 数据库：`admin-service/V22__add_exam_attachment.sql` 新表 + 3 个索引（order/patient/uploader）。
  - Docker：`docker-compose.yml` 新增 `minio` 服务（含 healthcheck、卷、9000/9001 端口）、`inspection-service` `depends_on` + 环境变量透传；`.env.example` 补充 MinIO 段。
  - 前端 doctor-workstation：`types/index.ts` 新增附件类型；`api/client.ts` 新增 `presignExamAttachment / uploadFileToPresignedUrl / confirmExamAttachment / fetchExamAttachments / deleteExamAttachment`；`mockHandlers.ts` 注册 4 个 mock handler；新增 `composables/useExamAttachment.ts` 提供组合式 `uploadAttachment(file, options)`；新增 `components/exam/ExamAttachmentUploader.vue`（`el-upload` 拖拽 + 缩略图墙 + `el-image-viewer` 灯箱 + `el-popconfirm` 删除）。
  - 文档：`docs/api/doctor/exam.md` 增补 4 个附件端点说明。
- **验证**：
  - 后端 `mvn -pl inspection-service -am -DskipTests compile` → BUILD SUCCESS（92 sources），50.297s。
  - 前端 `vue-tsc --noEmit` 无新增错误（既存 `__tests__/` TS 错误与本次无关）。
  - 前端 `npm run build` → built in 10.84s，产物完整。
- **未做 / 遗留 PR-2..5**：页面合并（工作台）、AI 报告生成 + PDF 下载、患者档案时间轴、多影像对比。缩略图生成、DICOM 预览、AI 视觉模型联调将随后续 PR 展开。

## 更早变更 (2026-09-14)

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
## 真实就诊闭环实训采集 V69/V70 (2026-10-06)

- 门诊医生可在实训管理页选择自己负责且已完成的挂号记录，查看 AI 分诊、问诊、影像确认和检验完成度；缺少任一阶段时阻断一键创建。
- 新增异步采集任务 `QUEUED → COLLECTING → REDACTING → AI_PROCESSING → READY_FOR_REVIEW`，失败任务可重试；服务重启会将未完成任务标记为失败。
- 服务器先使用隐私令牌扫描并替换身份字段，再通过 `/internal/ai/training/deidentify` 进行教学化改写，结果仍保持草稿、需要教师复核、患者授权和医学审核。
- 新增受限来源时间线，学生端只看到脱敏后的分阶段三阶段内容；AI 分诊摘要作为阶段一的仅供参考上下文，不参与评分。
- 补充创建前的本人挂号归属校验、日期筛选、分页查找、来源版本哈希和重复 READY 任务复用；AI 请求移除项目/媒体内部引用，AI 输出再次检查身份与对象路径。
- 修复可选身份字段为空时的脱敏异常、失败任务重试未持久化的问题；医生复核界面可编辑 AI 分诊摘要。
- 验证：inspection-service 全量测试通过（177 项）；common-service-lib 的脱敏契约定向测试通过；common-service-lib、ai-service、inspection-service 编译通过；doctor-workstation 53 个测试文件/317 项、vue-tsc 和 production build 通过；landing-page production build 通过。ai-service 全量测试仍被仓库既有 H2 迁移兼容和中文文件编码问题阻断；未进行真实数据库或公网账号 E2E，Docker 数据库未启动。
