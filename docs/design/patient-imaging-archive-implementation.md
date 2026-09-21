# 患者影像档案与前后对比：实现说明

更新：2026-09-21。已接入真实前端、网关、检查服务、AI 服务、MySQL 与 MinIO。页面入口为 `/patient-archive`，对比工作区为 `/exam-comparison`。本地前端：<http://127.0.0.1:5174/patient-archive>，使用检查医生账号登录。

## 已实现的工作流

1. 患者列表按姓名、手机号、患者 ID 搜索并分页；档案按检查类型、时间范围及“范围内有同类记录”筛选。记录按患者 ID 聚合，同名患者不会合并。
2. 已完成检查的附件继续保存在原有 MinIO 附件体系中，档案复用真实订单、附件和最终报告，不另建模拟病史。图片可预览、缩放、平移；PDF 按实际页码渲染。历史最终报告只读。
3. 默认推荐近 90 天同类历史，可切换 30、180、365 天或全部。先按同患者、不同订单、同检查配置筛选，再核对日期、部位、侧别及检查条件。推荐显示依据和缺口，不自动发起 AI 请求。
4. 两次检查分别保存真实采集时间、时间来源、检查条件、覆盖范围和医生核对所见。未知采集时间可浏览，但不能用报告完成日期代替采集时间生成变化结论。
5. 医生明确选择前后对应图像或 PDF 页面，标记原始影像或已有报告，并确认共同范围。最多 12 组、24 张/页，每批最多 3 组、6 张。页码相同不代表切面相同。
6. 服务端读取已授权的 MinIO 附件，将实际图片编码送入现有视觉模型；四类规则写入内置提示词。模型返回简短候选变化、双侧来源和局限，不生成治疗或随访建议。
7. 医生逐项浏览、修改摘要、删除不采用项，确认保留项后才能应用。长结果在固定高度区域内分页显示，生成状态有旋转图标及处理阶段。
8. 从进行中检查进入对比，再返回录入页时，保留手工填写内容并追加已确认的对比摘要。草稿按医生和订单存储在当前浏览器会话，退出登录或完成提交时清理。撤销采用不会在普通 AI 草稿撤销时重新加入旧对比。
9. 最终提交携带采用任务 ID、版本；服务端再次验证订单归属、确认采用状态、操作者及资料版本，保存被采用的 AI 内容和任务关联。医生仍可完全手工完成检查。

## 四类可比条件

| 配置 | 需要核对 | 受限时行为 |
|---|---|---|
| `HEAD_CT` | 共同脑区、侧别、脑窗/骨窗、对应切片与覆盖范围 | 不自动配准，不推算 HU、毫米数，不外推完整阴性结论 |
| `CHEST_CT` | 共同部位、侧别、肺窗/纵隔窗、平扫/增强 | 增强条件不同则限制密度/强化比较；无可靠测量不计算增长率 |
| `ECG_12LEAD` | 导联范围、走纸速度、增益、设备或医生确认参数 | 校准不同不直接比较振幅、间期；通用模型不承担波形精确计量 |
| `ABDOMINAL_US` | 同器官、侧别、对应切面/测量目标、多普勒资料 | 不跨器官或切面比较；缺少共同多普勒资料不判断血流变化 |

截图资料即使通过必要条件核对，也标记为“部分可比较”，不宣称检查完整。缺图不等于病灶消失。已有报告文字保留报告来源，不能成为独立图像识别证据。

## 接口

统一前缀：`/api/exam-order/exam-doctor/archive`。复用网关现有检查医生权限；服务端再校验启用的 `exam` 角色。修改、确认、采用任务要求任务发起者本人。

| 方法 | 路径 | 用途 |
|---|---|---|
| GET | `/patients?keyword=&page=0&size=20` | 患者检索与分页 |
| GET | `/patients/{id}/exams?profile=&days=90&page=0&size=10&relatedOnly=false` | 最终检查时间线；同类筛选在数据库分页前执行 |
| GET | `/exams/{id}` | 检查摘要、最终报告和有效附件 |
| POST | `/exams/{id}/metadata` | 保存核对事实，校验资料版本 |
| GET | `/exams/{id}/related?days=90` | 同类历史候选、关联理由与可比状态 |
| GET | `/compatibility?previous={id}&current={id}` | 前后条件校验 |
| POST | `/comparisons` | 创建持久化异步任务 |
| GET | `/comparisons/{id}` | 查询进度、候选项、来源、失败或过期状态 |
| GET | `/exams/{id}/comparisons` | 恢复当前检查已有任务 |
| POST | `/comparisons/{id}/confirm` | 保存医生核对后的保留项 |
| POST | `/comparisons/{id}/edit` | 撤销确认并继续编辑 |
| POST | `/comparisons/{id}/cancel` | 取消未归档任务 |
| POST | `/comparisons/{id}/apply` | 显式采用，重复调用幂等 |
| POST | `/exams/{id}/invalidate` | 标记资料变更并使未归档任务失效 |

附件上传沿用原有 presign / confirm 接口；预览沿用 `/api/exam-order/exam-doctor/ai/{orderId}/attachments/{attachmentId}/preview?page=1`。

最终提交沿用 `/api/exam-order/exam-doctor/complete`，新增可选字段 `acceptedComparisonId`、`comparisonVersion`。AI 内部调用为签名保护的 `/internal/ai/exam/comparison`。

## 数据、版本和部署

迁移 `V25__patient_imaging_archive.sql` 新增：

- `exam_archive_metadata`：每次检查的核对资料、确认人、更新时间、资料版本及数据库乐观锁。
- `exam_comparison_task`：前后订单、操作者、输入范围、事实快照、来源指纹、候选/确认内容、确认与采用审计、状态及版本。
- `exam_result.accepted_comparison_id`：最终报告采用的任务关联。
- `exam_order(patient_id,status,completed_at)` 索引。

正常状态链为 `PENDING → RUNNING → SUCCEEDED → CONFIRMED → APPLIED → FINALIZED`，另有 `FAILED / CANCELLED / STALE`。资料指纹包含选中范围、核对资料版本、有效附件集合及存储指纹、已有资料分析确认版本。修改资料后，旧结果不能继续采用；已完成报告保留当时采用的内容。

检查服务使用 2 个工作线程及容量为 8 的有界等待队列。服务重启将中断任务标记失败并保留手工资料；首版未实现多实例任务租约或跨实例自动恢复。扩容前需要外部队列/租约机制。

主要代码：

- 前端：`PatientArchiveView.vue`、`ExamComparisonView.vue`、`components/exam/Archive*.vue`、`api/examArchive.ts`，以及 `OrderResultView.vue` 的录入联动。
- 检查服务：`com.cloudbrain.examarchive` 包，及 `ExamOrderService` 最终采用校验。
- AI 服务：`ExamComparisonModelService`，共用 `ExamComparisonContracts` 和现有模型配置。
- Spring 启动类已纳入 `examarchive` 的组件、实体与 repository 扫描。

Windows PowerShell 构建与本地部署：

```powershell
# backend 目录；必须执行 repackage 产生可运行 JAR
mvn -pl inspection-service,ai-service,admin-service -am package spring-boot:repackage '-Dtest=Exam*' '-Dsurefire.failIfNoSpecifiedTests=false' -q

# 仓库根目录；脚本检查 JAR 完整性，先等待数据库迁移
python scripts/deploy-exam-local.py

# frontend/doctor-workstation 目录
npm run build
```

当前本地 V25 已执行，相关容器已更新。

## 验证结果与边界

2026-09-21：

- 后端 `Exam*` 相关测试 98 项通过，含 23 项新增测试，覆盖四类条件、真实多模态请求结构、双侧来源、报告用途、手工提交、确认/采用/版本失效等。
- 前端相关测试 20 项通过，含 10 项新增测试，覆盖手动启动、处理中/失败、资料修改失效、只读限制、录入草稿恢复、幂等追加及撤销联动。
- 独立 HTML 原型的 10 组 DOM 交互检查通过；该检查不代替视觉验收。
- `npm run build` 通过；全量 `npm run type-check` 仍有 12 处旧测试文件错误，涉及 Vitest hooks 导入及历史测试 fixture 缺失必填字段，本次新增功能文件无类型错误。
- 真实网关测试通过：患者/档案/关联接口、未登录和错误附件拒绝、历史图片预览、同类筛选及其跨页总数。
- 合成通路通过：临时患者和两次检查 → 上传并确认纯色 PNG → 历史图片预览 → 真实视觉模型调用 → 医生确认 → 幂等采用 → 完成报告 → 档案及 FINALIZED 校验。仅发送合成图片，未发送既有患者资料；临时数据库记录和对象存储文件已清理。
- 前端路由 HTTP 200；当前工具未发现可用浏览器会话，未完成浏览器截图和不同屏幕尺寸的视觉验收。

复现验证：

```powershell
# 默认仅查询；凭据可通过 EXAM_SMOKE_USERNAME / EXAM_SMOKE_PASSWORD 覆盖
python scripts/verify-exam-archive.py

# 新建并清理临时合成资料，实际调用已配置模型
python scripts/verify-exam-archive.py --synthetic-workflow

# frontend/doctor-workstation 目录
npm run test -- src/__tests__/components/OrderResultComparison.test.ts src/__tests__/components/ExamComparisonView.test.ts src/__tests__/components/ExamAiWorkspace.test.ts src/__tests__/api/examAiClient.test.ts
```

关联候选最多取最近 100 条进行排序，完整历史仍可分页浏览。时间线范围按报告完成日期筛选；推荐以已核对采集日期优先，未知时仅以记录时间找候选，真正生成前仍强制核对采集时间。首版只处理院内四类检查、一次两次检查，不含外院导入、DICOM、影像配准或专用病灶检测。合成测试验证技术闭环，不代表四类检查的医学效果已通过评价。
