# 肺结节检索排序评价计划

日期：2026-09-26。当前结果仍是**技术评价设计**，不构成临床效果、独立验证或 SOTA 声明。

## 现有结果试算

### 2026-09-26 技术对照运行

已在冻结的 100 个查询、每查询 50 个候选池上复跑纯图像、BGE-only 和 RRF
联合排序。患者排除、候选集合和模型版本均通过审计；5,000 个候选对中
`ADJUDICATED=0`，所以没有计算 Recall@K、nDCG、MRR 或置信区间。

| 对照 | 查询场景 | Top-1 改变率（相对 image） | Top-10 重合率 | 平均绝对名次变化 |
|---|---|---:|---:|---:|
| BGE-only | shared query，100 个 | 97.0% | 19.5% | 16.63 |
| RRF joint | shared query，100 个 | 77.0% | 57.0% | 9.26 |

这说明文本重排和 RRF 确实改变了候选顺序；它没有回答“改变后是否更相关”。当前
技术报告位于 `artifacts/lesion-corpus/sota-comparison-report-20260926.json`，其
状态为 `NOT_COMPARABLE`。Lung-Fused 六例的指定病灶框几何核对最佳 IoU 均值为
0.3666，但这不是 FROC/CPM；SPIE 六例的空间关联仍待人工复核。

### F1/F2 技术代理结果

为满足无临床审核的工程对照，另按来源 SR 的首个确定性恶性可疑评分构造二分类代理：
4/5 或 5/5 为 `high`，1/5 或 2/5 为 `low`，3/5 排除。指标只在统一 image Top-50
候选池内计算，因此不是临床相关性，也不是病理真值。

| test、source-attribute query、Top-5 | F1 | F2 | Precision | Recall（池内） |
|---|---:|---:|---:|---:|
| image-only | 0.2565 | 0.1850 | 0.7212 | 0.1560 |
| BGE-only | **0.2866** | **0.2067** | **0.8061** | 0.1743 |
| joint RRF | 0.2823 | 0.2036 | 0.7939 | 0.1717 |

在这个自动代理任务上，包含病灶属性的 BGE/RRF 优于纯图像；但在通用共享查询的
test Top-5，image-only 的 F1/F2 为 0.2565/0.1850，BGE-only 为 0.2284/0.1647，
RRF 为 0.2478/0.1787。因此方案优势不是无条件成立，而是依赖查询文本的有效属性信息。
完整代理结果见 `artifacts/lesion-corpus/f1-f2-ranking-proxy-20260926.json`。

检测框的另一组技术代理结果见
`artifacts/lesion-corpus/f1-f2-technical-20260926.json`：在 6 例指定病灶、IoU=0.25
时，全候选输出 F1/F2=0.0541/0.1205；每扫描只保留最高置信度候选的基线为
0.5000/0.5000，体现当前检测器候选数过多、误报代价高。该基线不是公开 SoTA 模型，
不能据此进行 LUNA16 排名。

已根据本地同步的公开病例产物生成
`services/lesion-imaging/artifacts/lesion-corpus/available-metrics-v1.json`。
运行脚本为 `scripts/summarize_available_metrics.py`，输入是检测框与来源掩膜框的
技术几何核对，以及 LIDC 千例排序诊断报告。

| 数据批次 | 病例数 | 最佳 IoU 均值 | IoU >= 0.10 | IoU >= 0.25 | IoU >= 0.50 |
|---|---:|---:|---:|---:|---:|
| Lung-Fused | 6 | 0.3666 | 6/6 (100.0%) | 4/6 (66.7%) | 1/6 (16.7%) |
| SPIE 产物实际导出 | 6 | 0.0030 | 0/6 (0.0%) | 0/6 (0.0%) | 0/6 (0.0%) |

这些数字是“每个来源掩膜框是否存在一个空间重叠候选”的小样本技术覆盖，
不是检测 Sensitivity、FROC、每扫描假阳性数或临床召回率。SPIE 结果异常低，
应先检查导出病例与分割空间坐标的关联，再决定是否进入正式评估；不能据此判断模型
在 SPIE 上的临床性能。

LIDC 千例排序产物包含 100 个查询和 5,000 个跨患者候选对，但相关性字段仍全部为
`null`，状态为 `PENDING_CLINICAL_ADJUDICATION`。因此 image、BGE、joint/RRF 的
Recall@1/3/5、nDCG 和 MRR 均保持 `null`，不是零分。现阶段能确认的是患者隔离、
候选池一致性和排名变化，不能确认哪种方法召回了“相关病例”。

新增审计报告核对了 1,764 个 gallery 病灶、602 个患者、100 个查询、每查询 50 个
候选，以及全部 5,000 对尚未审核。BGE 和 RRF 仅重排图像 Top-50；即使这些配对全部
标注，也只能评估候选池内重排，不能推导全 gallery Recall@K。

## LUNA16 第 0 折 FROC（2026-09-27）

脚本 `scripts/evaluate_luna_fold.py`，报告
`services/lesion-imaging/artifacts/lesion-corpus/luna16-fold0-froc-20260927.json`。
MONAI 公开划分 `LUNA16_datasplit/dataset_fold0.json` 的 validation：67 例、112 个结节，
全部从本地 LIDC DICOM 运行 TotalSegmentator + MONAI RetinaNet，0 例失败。命中规则为
中心距 ≤ 直径/2，95% CI 为 2000 次扫描级 bootstrap。

| 方法 | CPM [95% CI] | @0.125 | @0.25 | @0.5 | @1 | @2 | @4 | @8 | 候选/扫描 |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| MONAI RetinaNet 原始输出 | 0.866 [0.802, 0.932] | 0.705 | 0.786 | 0.821 | 0.884 | 0.911 | 0.964 | 0.991 | 15.6 |
| + 肺野过滤 | 0.871 [0.809, 0.934] | 0.705 | 0.795 | 0.839 | 0.884 | 0.920 | 0.964 | 0.991 | 14.3 |
| + 尺寸 / 空气过滤 | 0.871 | 同上 | | | | | | | 14.2 |
| **本方案**（+3D 中心距去重） | **0.872** [0.809, 0.934] | 0.705 | 0.795 | 0.839 | 0.884 | 0.929 | 0.964 | 0.991 | 13.3 |

- 本方案相对原始输出的 CPM 差值为 +0.006，配对 bootstrap 95% CI [0.000, 0.017]，
  31% 的重采样中差值 ≤ 0，不能视为显著提升。最高敏感度仍为 1.0。
- 1,046 个原始候选中，OUTSIDE_LUNG 91、DUPLICATE 63、TOO_SMALL 1、AIR 0。
- 工作点 score ≥ 0.2、每扫描最多 10 个：敏感度 0.946，FP/scan 2.97，平均保留 5.25 个。
- 平均耗时：分割 48.3 s，检测 16.3 s（RTX 4090 D）。

### 与公开结果对照（仅作参照，不排名）

| 方法 | 协议 | CPM | 来源 |
|---|---|---:|---|
| 本方案 | MONAI 第 0 折，67 例 | 0.872 | 本报告 |
| MONAI RetinaNet（本项目复测） | 同上 | 0.866 | 本报告；官方只报告 COCO AP(IoU=0.1)=0.858 |
| DeepLung 3D DPN26 | 第 0 折 | 0.875 | [DeepLung README](https://github.com/uci-cbcl/DeepLung) |
| DeepLung 3D Res18 | 第 0 折 | 0.861 | 同上 |
| DeepLung 3D DPN | 十折合并，888 例 | 0.842 | 同上（WACV 2018 补充材料） |
| Dou et al. 2017 | 十折合并 | 0.839 | 同上表 |
| PAtech（完整检测赛道最高） | 官方十折 | 0.951 | [LUNA16 Results](https://luna16.grand-challenge.org/Results/) |

nnDetection（MICCAI 2021）论文称在 LUNA16 上达到或超过当时 SoTA，但本次未从可访问的
一手来源核实到具体 CPM，因此不列数值。

口径差异：
- 单折 67 例 vs 官方 888 例十折。划分文件只含有结节的扫描，FP/scan 与官方口径不同。
- 第 0 折是 MONAI 权重的验证折，可能用于模型选择，对本方案有利。
- MONAI 第 0 折与 DeepLung 第 0 折是否同为官方 subset0，本次未核实。
- irrelevant findings 用 LIDC SEG 近似，共 94 处，不含非结节和 < 3 mm 标记。
- 本地 FROC 实现不是官方脚本。

结论：本方案在该折上与 MONAI 基线及 DeepLung 单折处于同一水平，距 PAtech 0.951 仍有明显
差距。解剖过滤的主要作用是去掉肺外和重复候选（每扫描约少 2.3 个），不是提升 CPM。

## 检索改进 P1/P2：固定视野裁剪与直径 RRF（2026-09-27）

背景：v2 裁剪 `crops()` 把每个 ROI 框等比放大到 512，4 mm 和 30 mm 结节在图上一样大；
SR 恶性评分代理又与直径强相关（high 中位 15.3 mm，low 7.0 mm），导致图像检索 P@5 0.673
不如“只按直径最近邻” 0.698。

P1 新增 `fov_crops()`（`ct-nodule-roi-v3-axial3-lung1500-600-fov32-64mm-w06-512`）：以 ROI
中心取 32 mm / 64 mm 固定物理视野，重采样到 512，越界处填空气。用
`scripts/restage_fov_crops.py` 复用 v2 的框、分区和切片重裁 2,549 个病灶，
`evaluate_staged_lidc.py --pipeline fov` 重新编码并复跑同一组 100 个查询。对照脚本
`scripts/compare_crop_pipelines.py`，产物在
`services/lesion-imaging/artifacts/lesion-corpus/fov-eval-20260927/`。

代理 P@5（有标签且有直径的 63 个查询，95% CI 为查询级 bootstrap）：

| 排序 | development (30) | test (33) | 合计 (63) |
|---|---:|---:|---:|
| 随机（gallery 同组比例） | 0.563 | 0.587 | 0.576 |
| 直径最近邻基线 | 0.653 | 0.739 | 0.698 [0.610, 0.781] |
| v2 图像 | 0.620 | 0.721 | 0.673 [0.594, 0.746] |
| **v3 固定视野图像** | 0.687 | 0.764 | **0.727** [0.654, 0.800] |
| v3 图像 + 直径 RRF（P2，权重 0.5） | 0.653 | 0.776 | 0.718 |
| 控制直径（仅比 ±2 mm 内候选）：v2 / v3 | 0.628 / 0.618 | 0.741 / 0.714 | 0.687 / 0.669 |
| 控制直径的同组基线 | 0.653 | 0.699 | 0.677 |

- v3 − v2 = +0.054 [−0.010, 0.118]；v3 − 直径基线 = +0.029 [−0.038, 0.095]。方向一致，
  但 CI 都跨 0，63 个查询不足以确认。
- 控制直径后 v3 与 v2 无差别（−0.013 [−0.065, 0.033]），且都不高于该尺寸段的同组基线。
  也就是说，固定视野带回的主要是尺寸信息；在同等大小的结节之间，图像向量对这一代理标签
  没有额外区分力。
- 候选池换成 v3 后，带属性查询的 BGE P@5 从 0.793/0.806 降到 0.693/0.721（dev/test），
  RRF 为 0.720/0.764，与 v3 纯图像持平。原因是 v3 池本身已按大小聚集，属性文本里的直径
  不再提供增量。通用查询下 BGE 仍劣于纯图像（test 0.630 vs 0.764）。

P2 已在 `corpus.search` 实现（`confidence-size-rrf-top20-textgated-v2`）：
- 医生确认 `sizeMm` 时，按直径相近度加一条 RRF 列表，权重 `LESION_SIZE_RRF_WEIGHT`（默认 0.5）；
  历史病例无直径的不参与，不用检测框尺寸代替；
- 查询只有检测器默认描述、无测量/形态时不调用 BGE，`rankingMethod=IMAGE_SIZE_RRF`，
  `rerankScore=null`。

P3 人工标注入口：`scripts/export_review_pack.py` 从冻结的 v2 排序中抽 300 对（81 个查询；
一半为 image/BGE/joint 各自 Top-5 的并集，一半为池内随机），盲法导出 `review-pack.json`，
方法与名次另存于 `pack-key.json`。标签需要有资质的阅片者完成，目前全部为 `null`。

结论：P1 修正了尺度丢失，但在该代理任务上尚不能证明图像向量超越“按大小检索”。线上服务
仍用 v2 索引；切换到 v3 需要重建索引，且应等人工相关性标注（而非恶性评分代理）确认后再决定。

## 与 SoTA 的可比性

| 项目 | 当前产物 | SoTA 对比要求 | 状态 |
|---|---|---|---|
| 肺结节检测 | LUNA16 第 0 折 67 例 FROC，CPM 0.872（见上节） | 官方十折 888 例 + 官方评估脚本 | 可参照，不可排名 |
| 病灶检索 | LIDC 100 查询，相关性待审核 | 全候选病灶级盲法相关性、Recall@K/nDCG/MRR 及置信区间 | 尚无有效数值 |
| 报告生成 | 尚无医生评分和参考报告 | 专家一致性、关键遗漏、无依据结论和固定协议 | 尚未开始 |

LUNA16 是从 LIDC 派生的检测挑战集，且当前 MONAI 检测器的训练来源与 LIDC/LUNA
存在重叠风险。即使后续补齐 FROC，也必须把训练重叠、预处理、IoU 和 FP/scan
口径写入结果，不能把本项目的小样本几何覆盖列成 SoTA 排名。

LUNA16 [官方评价协议](https://luna16.grand-challenge.org/Evaluation/) 以候选中心到
结节中心的距离不超过结节直径一半为命中；在 1/8、1/4、1/2、1、2、4、8 FP/scan
处取平均敏感度（CPM），并报告 95% CI。当前 6 例来源掩膜框 IoU 核对不具备同一
扫描级候选、假阳性和独立测试协议，不能与公开 SoTA 数值直接排列。
该挑战[历史结果页](https://luna16.grand-challenge.org/Results/) 的完整检测赛道
最高记录为 PAtech 于 2018-01-02 提交的 CPM **0.951**；另一张表的 0.968 属于
给定候选的假阳性削减赛道，不是完整检测。0.951 是历史协议参照，不是当前系统成绩，
也不代表 2026 年最新 SoTA；本项目目前只有单折 CPM（见上节），尚无官方十折结果。

正式比较前需要补齐：医生确认的 ROI 真值、独立 test 患者、5,000 对相关性盲评、
预注册阈值和 bootstrap 置信区间。完成后可复用 `evaluate_rankings.py` 输出三种
排序方法的 Recall@K/nDCG/MRR，并另用 FROC 评估检测器。

当前评估器也支持 Precision@K、HitRate@K、MAP 和患者查询级 bootstrap 95% CI
（`--bootstrap-samples 2000`）。运行 `scripts/audit_lidc_ranking.py` 可先复核当前
千例诊断产物的患者隔离、候选集合和标签完整性；其 Recall/nDCG/MRR 仍为 `null`。

## 可执行验收入口

统一技术检查（不需要临床标签）可以运行：

```powershell
$env:PYTHONPATH = (Resolve-Path .).Path
python scripts/run_technical_validation.py `
  --ranking-diagnostics artifacts/lesion-corpus/lidc-1000-results-v1/lidc-1000-offline-ranking-v1/ranking-diagnostics.json `
  --ranking-queue artifacts/lesion-corpus/lidc-1000-results-v1/lidc-1000-offline-ranking-v1/relevance-review-queue.json `
  --ranking-gallery artifacts/lesion-corpus/lidc-1000-results-v1/lidc-1000-offline-ranking-v1/research-gallery.json `
  --review-labels artifacts/lesion-corpus/lidc-1000-results-v1/lidc-1000-offline-ranking-v1/relevance-review-queue.json `
  --output artifacts/lesion-corpus/technical-validation-v1.json
```

`freeze_evaluation.py` 还需要 staging `candidate-manifest.json` 和 research FAISS
快照；它会锁定患者分区、候选 ID、源 ROI 几何状态、模型 revision、预处理版本及
输入文件 SHA-256。训练集重叠必须由外部溯源审核后传入，未知状态不会被当作无重叠。

检测器本地技术评估输入应为每扫描候选中心、概率以及参考结节中心和毫米直径：

```json
{"scans": [{"scanId": "series-1", "references":
 [{"referenceId": "n1", "center": [10, 20, 30], "diameterMm": 8.0}],
 "candidates": [{"center": [11, 20, 30], "probability": 0.93}]}]}
```

执行 `scripts/evaluate_froc.py --input froc.json --output froc-report.json
--bootstrap-samples 2000`。工具使用 LUNA16 距离不超过直径一半的命中规则，
输出 1/8 到 8 FP/scan 的敏感度、CPM 和 scan bootstrap 区间；IoU 几何核对不能代替
该输入。本地实现不是 LUNA16 官方评估脚本，结果应标为技术试算；完整检测赛道的
正式比较必须复跑官方脚本，并记录其版本、患者划分和训练重叠。

## 已迁移的评价集

AutoDL 数据盘中的 `reviewed-cases-3.json` 已迁移到 Git 忽略目录，并生成
`services/lesion-imaging/artifacts/lesion-corpus/evaluation-set.json`。它包含 3 个公开
LIDC-IDRI 受试者、3 个经过 SEG 空间核对的病灶证据和 3 个查询。每个查询都把自己的
`subjectId` 放入 `excludedSubjectIds`，评价器在排序和计算指标前再次执行患者排除。

这个小集只给同一公开病例一个**技术身份正例**，跨患者条目标为
`PENDING_CLINICAL_ADJUDICATION`。因此它可以检查患者泄漏、索引自检和排序实现，不能回答
“相似病灶是否相关”或支持临床 Recall@K。扩充时必须按患者划分，并为每个查询保留所有候选的
相关性标签；不能把 LIDC 的读者可疑程度评分自动转换为恶性、病理或检索相关性。

## 比较方法

一次 GPU 检索运行导出每个查询的 `caseId`、患者 ID、FAISS 图像相似度和 BGE
`rerankScore` 后，`scripts/evaluate_rankings.py` 在同一候选集合上计算三种排序：

| 方法 | 排序输入 | 用途 |
| --- | --- | --- |
| `image` | MedImageInsight 多尺度向量的 FAISS 内积 | 纯图像基线 |
| `bge` | 查询文字与证据摘录的 BGE 分数 | 纯文本重排基线 |
| `joint` | 图像排名与 BGE 排名的 Reciprocal Rank Fusion，`k=60` | 联合排序候选 |

排序按分数降序，`caseId` 作为稳定的平手规则。联合方法只使用名次，不假设 FAISS 与 BGE
分数同量纲。每种方法输出 Recall@1/3/5、nDCG@1/3/5 和 MRR；没有未排除正例的查询记为
`scorable=false`，均值不把它当作零分。

## 运行格式

导出的候选运行需符合以下最小结构，分数来自同一次真实服务调用：

```json
{
  "schema": "lesion-rag-ranking-run-v1",
  "queries": [{
    "queryId": "LIDC-IDRI-0003::LIDC-IDRI-0003-qiicr-first-reader-v1",
    "candidates": [
      {"caseId": "LIDC-IDRI-0001", "subjectId": "LIDC-IDRI-0001", "similarity": 0.91, "rerankScore": -1.2}
    ]
  }]
}
```

在服务目录下执行：

```powershell
$env:PYTHONPATH = (Resolve-Path .).Path
python scripts/evaluate_rankings.py `
  --dataset artifacts/lesion-corpus/evaluation-set.json `
  --run artifacts/lesion-corpus/ranking-run.json `
  --output artifacts/lesion-corpus/ranking-report.json
```

当前 Windows 工作区未预装 Python；评价脚本已随服务迁移，可在 `cloudbrain-lesion` 环境
或 CI 中运行。缺少 BGE 分数时不得用图像分数填充，运行应失败并明确报告缺失字段。

## 解释边界

- `LIDC-IDRI` 与 MONAI 检测器训练资料可能重叠；不能把本集当作独立检测验证。
- MedImageInsight、BGE 和 MONAI 的版本、预处理流水线、快照 ID 必须随运行记录保存。
- 患者隔离是硬约束，不接受先取 Top-K 再过滤；候选不足时报告实际数量。
- 不匹配阈值需要在独立开发集上预注册并锁定，再在患者级独立测试集验证；当前没有经过
  验证的阈值，服务只能返回 `MATCHED`/`NO_MATCH` 的检索状态，不能宣称“不匹配”。
- 临床评价至少需要有资质阅片者的病灶级相关性标注、盲法协议和置信区间；本仓库没有这些
  资料，因此所有输出继续标注为研究技术演示。
