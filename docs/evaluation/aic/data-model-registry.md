# 数据与模型登记表

核查日期：2026-10-12。本表记录官方文档与 VM 实物核查结果；软件核查不等于临床人员或许可负责人的签署。登记表只保存聚合元数据，不保存患者原文、原始影像、Prompt、完整模型响应、令牌或部署 .env。

## 数据集登记

| 名称 | 来源与版本 | 许可证/用途限制 | 可派生 | 可商业使用 | 患者级划分证明 | 训练重叠 | 脱敏方式 | 审核人 | 状态 |
|---|---|---|---|---|---|---|---|---|---|
| LIDC-IDRI CT | [TCIA](https://www.cancerimagingarchive.net/collection/lidc-idri/)，IDC v25，现有 300 名患者，每患者 1 个系列 | CC BY 3.0；须保留归属、引用和修改说明，不构成医疗用途授权 | 许可证允许，须遵守归属要求 | CC BY 3.0 不限定非商业；部署用途另审 | 保留原 gallery/development/test = 210/45/45；773 个 ROI 的标识泄漏审计通过 | MONAI 官方 fold0 训练命中 193 患者、验证命中 24；不能称独立检测测试集 | 沿用公开去标识数据；原始 ID/UID、图像及映射仅存 VM 私有目录 | 自动来源核查；人工签署待完成 | SOURCE_VERIFIED / KNOWN_MODEL_OVERLAP |
| LIDC SR/SEG | [DICOM-LIDC-IDRI-Nodules](https://www.cancerimagingarchive.net/analysis-result/dicom-lidc-idri-nodules/)，IDC v25 下载快照 | CC BY 3.0；来源和转换流程必须引用 | 同上 | 同上 | 与 CT 同患者分区；273 患者有 ROI，192/41/40；其余 27 人保留缺失原因 | 同 CT | 原始读者属性与计算直径/体积分开；恶性评分不是病理诊断，不能当相似性金标 | 自动来源核查；ROI/临床复核待完成 | SOURCE_LABELS_AVAILABLE |
| MIMIC-IV Demo | [PhysioNet 2.2](https://physionet.org/content/mimic-iv-demo/2.2/)，100 名公开去标识患者；当前下载的住院相关表 | ODbL 1.0；保留归属，派生数据库的共享义务按许可证处理 | 允许，遵守 ODbL | 不限定非商业；仍须履行许可义务 | 与 ED 共用 subject_id 空间，一次分配并跨域继承；见冻结报告 | API 模型训练清单未披露，UNKNOWN | 官方移除 PHI、替换标识、患者内一致日期偏移；本项目再次使用伪名，原文不入 Git | 自动来源核查；任务标签未获真人签署 | SOURCE_VERIFIED / TASK_LABELS_PENDING |
| MIMIC-IV-ED Demo | [PhysioNet 2.2](https://physionet.org/content/mimic-iv-ed-demo/2.2/)，本地 222 次急诊记录、64 名患者 | ODbL 1.0；官方选择母体为同一 100 名 MIMIC Demo 患者，不把母体数量写成本地 ED 患者数 | 同上 | 同上 | 与住院表按同一患者划分 | 同上；官方还说明抽样刻意与 MIMIC-CXR 重合，不能推断预训练独立性 | 同上；15 条分诊等级缺失必须保留，不推断红旗/非红旗 | 自动来源核查；任务标签未获真人签署 | SOURCE_VERIFIED / TASK_LABELS_PENDING |
| VinDr-CXR 暂存子集 | 用户下载的 v1.0.0 标注和 50 个 DICOM，约 524 MiB；官方版本/DOI 已确认，文件字节身份待核验 | 官方和包内均为 PhysioNet Credentialed Health Data License 1.5.0；个人资质与 DUA 未核验 | 待个人授权核验 | 科研用途；不代表商业或学生公开授权 | PatientID/Study UID 为空；image_id 不代替患者身份，尚不能建立患者级测试集 | UNKNOWN，不因换数据源自动判为独立 | 官方记载像素文字清理与人工复核；本地媒体审核待完成 | 官方记载 17 名影像医生参与，测试集 5 人共识；本项目无新增真人审核 | SOURCE_METHOD_DOCUMENTED / PACKAGE_AUTHENTICITY_PENDING / UNSCORABLE |
| MIETIC | 用户下载的 1.0.0；9,629 条 instruction/input/output（9,630 个物理数据行含 1 行重复表头），50 条含专家意见的验证样本，约 23 MiB | 同上；原包 49 个 SHA 条目通过，官方清单访问需登录 | 待个人授权核验 | 科研用途 | 验证表 50 名患者；指令表缺少身份映射，尚未冻结；原始 subject 表头编码异常保留 | UNKNOWN；50 名验证患者与当前公开 Demo 的患者交集为 0 不代表模型训练无重叠 | 来源病例表达经 LLM 整理；专家意见是审核判断，最终 RETAIN 36 / REMOVE 14；不冒充新 ESI 标签 | 官方记载 50 条专家样本，前两人分歧由第三人判断；不代表本项目双人审核 | SOURCE_METHOD_DOCUMENTED / PACKAGE_AUTHENTICITY_PENDING / UNSCORABLE |
| MIMIC-IV-ED 完整归档 | 用户提供 `mimic-iv-ed_2.2.zip`，约 116 MiB；官方 2.2 版本/DOI 已确认，本地归档字节身份未认证 | 同上；包内 README 明确凭资质与 DUA 使用，8 个 SHA 条目通过 | 待个人授权核验 | 科研用途 | 与现有公开 Demo 分开登记；未解压/未纳入冻结集；与 MIMIC-IV/CXR 共用患者空间 | UNKNOWN；不能把完整 ED 当作新的独立患者空间 | ZIP 私有保存，未向业务数据库或第三方服务导入 | acuity 由分诊临床提供者记录；不是本项目红旗双人标签 | SOURCE_METHOD_DOCUMENTED / PACKAGE_AUTHENTICITY_PENDING / UNSCORABLE |
| LUNA16 fold0 清单 | [MONAI 官方发布 0.8.1](https://github.com/Project-MONAI/MONAI-extra-test-data/releases/download/0.8.1/LUNA16_datasplit-20220615T233840Z-001.zip)，仅下载 1.7 MB 清单 | 仅用于训练来源比对；不能据此扩展原 CT 使用权 | 不生成新的病例 | 本次不涉及 | 534 个训练系列、533 个患者；67 个验证系列/患者 | 与现有 LIDC 交集已量化；详情及哈希见训练重叠报告 | 只提交聚合数；逐 UID/患者交集私有保存 | 自动交集核查 | AUDITED_KNOWN_OVERLAP |
| PTB-XL / CQ500 | 未纳入本次冻结队列 | 需要纳入时再核实具体版本与许可 | 本次不适用 | 本次不作判断 | 本次不适用 | 本次不适用 | 本次不适用 | 未安排 | OUT_OF_SCOPE |
| 真实脱敏病例 | 患者授权后内部使用 | 仅授权范围 | 禁止超范围派生 | 仅内部演示 | 患者级隔离 | 不进入训练 | 授权、令牌替换、版本哈希、撤回审计 | 待填 | PENDING_AUTHORIZATION_REVIEW |

## 模型、规则和索引登记

2026-10-12 新增数据的传输与包内核查见 [部署登记](../../../artifacts/aic-evaluation/dataset-staging/vindr-mietic-deployment.json)。原有 400 人冻结队列与其评测结果保持独立，新暂存数据的校验通过不等于新增临床验证。

官方原始标注方法、个人授权边界及 VM 训练重叠复验见 [新增来源确认](imported-source-verification.md)。VM 健康接口实测为 `LOCAL_CPU_DEMO`，权重与运行索引目录文件数均为 0；此模式只能支持演示。研究模型和托管模型的训练重叠限制继续保留。

| 类型 | 名称与版本/revision | 来源/许可证 | 权重或配置 SHA-256 | 训练数据重叠 | 服务区域/第三方留存 | 评测用途 | 审核人 | 状态 |
|---|---|---|---|---|---|---|---|---|
| 影像检测器（研究配置） | MONAI/lung_nodule_ct_detection，`9d6622fda0e52be0a4155fed2e0afb9c17bcd80b` | [固定版本 README](https://huggingface.co/MONAI/lung_nodule_ct_detection/blob/9d6622fda0e52be0a4155fed2e0afb9c17bcd80b/docs/README.md)；使用权重前另核许可 | VM 挂载模型目录为空，不能提供已部署权重 SHA；README/train 配置 SHA 已记录 | 官方明确 LUNA16 fold0 训练/验证；当前 test 45 人中分别命中 29/7 | 当前 VM 无该权重 | 只能按已知重叠标记研究结果 | 自动文献/清单核查 | KNOWN_OVERLAP / NOT_INSTALLED_ON_VM |
| 影像编码器（研究配置） | lion-ai/MedImageInsights，`8b332dbcc542ca6b84b955269e547533960ab197` | [社区封装](https://huggingface.co/lion-ai/MedImageInsights/blob/8b332dbcc542ca6b84b955269e547533960ab197/README.md) 标 MIT；不能用封装标记替代 Microsoft 原始权重条款 | 当前 VM 无权重；模型卡及论文 SHA 已记录 | [原论文 §3.1.1/Table 8](https://arxiv.org/html/2410.06542v1) 明确预训练含 LIDC-IDRI 80,201 图像、MIMIC-CXR 203,170 图像；具体患者交集 UNKNOWN，不能称独立 | 计划本地；当前未安装 | 研究候选，不能记成 VM 已运行算法 | 自动文献核查；许可待复核 | KNOWN_DATASET_REUSE / SUBJECT_OVERLAP_UNKNOWN / NOT_INSTALLED_ON_VM |
| 文本重排（研究配置） | BAAI/bge-reranker-v2-m3，`953dc6f6f85a1b2dbfca4c34a2796e7dde08d41e` | [固定模型卡](https://huggingface.co/BAAI/bge-reranker-v2-m3/blob/953dc6f6f85a1b2dbfca4c34a2796e7dde08d41e/README.md)，Apache-2.0 | 当前 VM 无权重；模型卡 SHA 已记录 | 没有可核对本次患者的训练清单，UNKNOWN | 计划本地；当前未安装 | 研究候选 | 自动来源核查 | UNKNOWN_PRETRAINING / NOT_INSTALLED_ON_VM |
| 实际文本 API | SiliconFlow，Qwen/Qwen2.5-72B-Instruct | 模型卡为 Qwen 自定义许可证；托管服务受服务条款约束 | API 不暴露部署权重 SHA/revision；每次调用记录实际返回 model/request ID | 未提供逐患者训练清单，UNKNOWN | `api.siliconflow.cn`；具体地域、留存与训练用途未获服务方书面核实 | 公开脱敏数据的 AI 模拟候选标注 | 无真人签署 | AI_SIMULATION_ONLY / UNKNOWN_PRETRAINING |
| 实际视觉 API | SiliconFlow，Qwen/Qwen3-VL-32B-Instruct | 上游模型卡 Apache-2.0；托管服务条款另计 | 同上；模型卡 revision 不当作 API 权重 revision | UNKNOWN | 同上 | 公开 ROI 的 AI 模拟相关性评审 | 无真人签署 | AI_SIMULATION_ONLY / UNKNOWN_PRETRAINING |
| 实际向量 API | SiliconFlow，Qwen/Qwen3-Embedding-8B | 上游模型卡 Apache-2.0；托管服务条款另计 | 同上 | UNKNOWN | 同上 | 已配置的文本向量服务；本次模拟标签无需调用 | 无真人签署 | CONFIGURED / UNKNOWN_PRETRAINING |
| 证据规则/知识库 | 以仓库代码与 checksums.json 为版本依据 | 各条知识的来源与人工医学审核仍需补齐 | `artifacts/aic-evaluation/checksums.json` | 不把确定性规则误写成预训练模型；独立性仍按输入资料审计 | 内部服务 | 门控工程消融 | 医学审核待完成 | CHECKSUMMED / CLINICAL_REVIEW_PENDING |
| 检索索引 | VM `/data/lesion-runtime` 实测为空；源码检索配置不代表索引存在 | 继承数据源许可 | 无当前 VM 索引文件，不能生成虚构 SHA | 需将来用实际建库清单核查 | 本地/私有存储 | 现有 ROI 标注准备不代表已执行检索比较 | 自动实物核查 | NOT_INSTALLED_ON_VM |

## AI 模拟评审与真人临床标签

本轮用户选择由 AI 模拟评审角色。模型生成的候选标签必须标为 `AI_SIMULATED`、`humanReviewed=false`、`clinicalMetricsEligible=false`，并保存实际模型、请求标识、输入摘要、提示词模板摘要、失败与分歧。两个角色使用同一模型时不能称为两个独立专家。AI 仲裁不能把结果改成真人 `ADJUDICATED`，七天后重复评审不能提前填日期。

公开来源已经存在的 acuity、检验 flag 和影像读者评分保留其原始含义与溯源，不能改写成 AI 新生成的标签，也不自动等同于红旗、用药安全或病例相似性真值。分诊等级缺失和空检验 flag 不当作阴性。临床发布门禁继续保留。

## 冻结与复现清单

提交前必须同时保存以下聚合文件：

- case-manifest.json：病例数量、患者级划分、重复标注和标签状态；
- checksums.json：代码、规则、知识库、模型配置和索引摘要的 SHA-256；
- platform-report.json：仅保存计数、指标、固定分母、置信区间和失败摘要；
- clinical-metrics-input.schema.json / platform-evaluation-pending.json：新增 ESI、危急值和用药风险统计的输入扩展契约与当前不可评分状态；不包含患者行或模拟预测，详见 [指标补充](clinical-metrics.md)；
- 标签校验报告：唯一患者数、重复标注时间间隔、争议数和不可评分原因；
- 失败案例摘要：只保存脱敏原因码，不保存原文、附件路径或患者标识。

冻结项还必须记录：代码提交、模型 revision、提示词模板版本、规则版本、知识库版本、影像预处理、索引版本、阈值、数据划分和评测脚本版本。任何一项变化都要递增 contentRevision 并重新生成 SHA-256。

## 审核闸门

只有在数据许可、患者级划分、训练重叠、脱敏范围、模型服务留存和审核人全部完成后，状态才能从 PENDING_* 改为 REVIEWED。评测器发现任一患者跨 split、标签为 PENDING/DISPUTED、重复标注不足 7 天或必要字段缺失时，相关医学指标必须输出 UNSCORABLE。
