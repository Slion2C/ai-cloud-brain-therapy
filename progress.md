# AI 智慧云脑诊疗平台 · 迁移进度

**最后更新**: 2026-09-25
**当前分支**: `master`
**活跃功能**: 患者端胸部 CT 病灶 3D 可视化首版 — 前后端实现完成，后端 Java/Maven 编译待补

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
