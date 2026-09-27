# LIDC 1,000 名患者扩库与离线排序实验

更新日期：2026-09-26。当前处理在稳定实例 `connect.bjb2.seetacloud.com:44277`；
本文不保存连接密码、服务令牌或私钥。原始 CT / SEG / SR、派生图和向量仍属于公开来源的研究数据，
保留出处，不改称项目自有原始病例。

## 已完成的数据完整性检查

- 1,000 名患者、1,000 个选定 CT 序列、240,674 个唯一 CT 实例。
- 原始 CT 大小 126,677,413,116 字节，约 117.98 GiB。
- `validate_lidc_ct_download.py` v2 对每一个正式 `.dcm` 执行患者、Study、Series、
  SOP 类别和实例唯一性检查，解码像素并检查 HU 参数，核对 IDC 目录提供的源字节数。
- 1,000/1,000 序列通过上述完整性检查。检查不等同于空间匹配或医生审核。
- 原先 33 例“解析异常”来自中断下载的临时文件，不是 33 例缺失正式 CT。
  2,048 个 `.dcm数字后缀` 文件已在对应正式 CT 身份与像素验证后移入隔离目录；
  保留原文件和 SHA-256 移动记录，未删除病例。
- 6,846 个 SEG 对象涉及 865 名患者；已有引用审计显示所有被引用 CT 实例均存在。
  剩余患者未找到相应标注不代表正常。
- IDC `seriesSizeMB` 使用十进制 MB；旧粗估把 MB 当 MiB，并不代表需要下载 123.26 GiB。

## 可复现处理

源目录位于 `/root/autodl-tmp/cloudbrain-lesion/data/`：

| 资产 | 路径 |
| --- | --- |
| 原始 CT | `lidc-1000-ct/` |
| 原始标注 | `lidc-1000-annotations/` |
| 完整性检查 | `lidc-1000-ct-integrity-v2.json` |
| 临时文件隔离 | `lidc-download-temporaries-20260926/` |
| 待审核病灶 | `lidc-1000-staged-v1/` |
| 独立研究向量与实验 | `lidc-1000-offline-ranking-v1/` |
| 影像文字审核导出 | `lidc-1000-review-export-v1/` |

`scripts/stage_lidc_rois.py` 仅在完整性检查通过后工作：

1. 使用既有 `lesion.dicom.build_volume` 临时构建 HU 体数据，检查轴位方向、层间距和切片平移；
   不将每个完整 float32 体数据额外落盘。
2. 每个 SEG 帧同时核对患者、检查、序列、Frame of Reference、源 SOP、尺寸、
   像素间距、方向及位置。拒绝无法明确逐层匹配的帧。
3. 每份 SR 测量组必须直接引用该 SEG 实例及 segment number，同时匹配 Tracking UID；
   不凭“同患者”或“同一结节名称”混入其他读者评分。
4. 保留每份读者标注，以患者和 Tracking UID 合并同病灶。按“有直接 SR → SEG UID”
   确定性选一份代表标注，绝不按图像分数选取最优读者。
5. 沿用既有多尺度预处理，保留源掩膜、叠加预览、紧裁剪与 10mm 上下文裁剪，以及来源摘要。
   很小的结节可能只有 1–2 个不同代表层面，不能强行记为每结节 3 张。
6. 所有新增条目均标为 `PENDING_DOCTOR_ROI`、`eligibleForActiveIndex=false`。
   本次是源标注 ROI 扩库；没有把 MONAI 自动框冒充已由医生确认的 ROI。

## 患者隔离与实验边界

- 对 1,000 名患者固定分成 700 gallery、150 development、150 test。
- 先前用于 smoke 的 0001/0003/0005 固定放入 gallery。
- 因源标注或几何问题无法生成 ROI 的患者仍保留原分组和排除原因，不填造影像。
- 研究 FAISS 只含 gallery 患者；开发/测试查询在检索前即与 gallery 隔离。
- 每个开发/测试分组确定性选至多 50 名患者，每患者 1 个结节，使用相同图像候选 Top-50
  比较纯图像、BGE 与 RRF（k=60）。
- 对照两个文字条件：相同泛化查询；来自对应 SR 的属性查询。后者是源字段技术查询，
  不是医生在临床使用中写出的查询，也不是独立病理真值。
- 相同查询的 BGE 分数只计算一次；描述不含患者 ID 或病理结论。
- 当前报告提供排名变化、Top-10 重合和位次变动。尚无合资格审核的跨患者相关性标签，
  因此 Recall/nDCG/MRR、临床效果和不匹配阈值均不报告为有效性能结果。
- `relevance-review-queue.json` 把候选对的相关性保留为 `null`，随机化盲评顺序并去掉排名分数。
  仅标注 Top-50 候选池不能直接支持全 gallery 的 Recall。
- LIDC 与模型训练资料存在重叠风险，不能宣称独立临床验证或 SOTA。

## 最终验收结果

2026-09-26 在稳定实例完成验收。`lidc-1000-staged-v1/staging-report.json`
显示全量 staging 已处理 1,000/1,000 名患者，生成 847 名患者的 2,549 个来源结节、
6,572 份读者标注、6,047 个代表层面和 12,094 张编码裁剪图。最终患者状态为：
`SOURCE_ROI_READY_FOR_REVIEW=830`、`PARTIAL_REVIEW_REQUIRED=29`、
`NO_SEG_ANNOTATION_NOT_NORMAL=132`、`CT_GEOMETRY_OR_PROCESSING_REJECTED=9`。
这些排除是源标注或几何处理结果，不代表正常病例或临床结论。

研究分组中的可用结节数为 gallery 1,764、development 411、test 374。离线 pipeline
状态为 `COMPLETE`，编码缓存 2,549 个结节；`research-gallery.faiss` 实际读取为
1,764 个 1,024 维向量，gallery metadata 也是 1,764 条，向量均为有限值，L2 范数范围
约 0.99999988 到 1.00000012。gallery 覆盖 602 名患者；development 和 test 各抽取
50 名查询患者，查询患者与 gallery 无交叉，development/test 查询患者无交叉。

排序实验共 100 个查询，每个查询使用相同的图像 Top-50 候选池比较 image、BGE 和 RRF
联合排序。候选池一致性通过；`relevance-review-queue.json` 包含 5,000 个无重复候选对，
`relevance` 全部为 `null`，状态保持 `PENDING_CLINICAL_ADJUDICATION`。临床
Recall/nDCG/MRR 仍为 `null`，不报告不匹配阈值或临床准确率。

排序诊断摘要：

| 分组 | 文字条件 | BGE Top-1 改变率 | BGE Top-10 重合 | BGE 平均位次变化 | RRF Top-1 改变率 | RRF Top-10 重合 | RRF 平均位次变化 |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| development | 通用查询 | 1.00 | 0.188 | 16.475 | 0.78 | 0.548 | 9.150 |
| development | 来源属性查询 | 0.98 | 0.234 | 16.086 | 0.82 | 0.580 | 8.870 |
| test | 通用查询 | 0.94 | 0.202 | 16.789 | 0.76 | 0.592 | 9.379 |
| test | 来源属性查询 | 1.00 | 0.214 | 16.324 | 0.82 | 0.582 | 8.979 |
| combined | 通用查询 | 0.97 | 0.195 | 16.632 | 0.77 | 0.570 | 9.265 |
| combined | 来源属性查询 | 0.99 | 0.224 | 16.205 | 0.82 | 0.581 | 8.925 |

`summarize_staged_lidc.py` 已生成可查看目录：1,000 名患者目录、覆盖统计和 24 个审核样例。
本地已同步小型成果到 Git 忽略目录
`services/lesion-imaging/artifacts/lesion-corpus/lidc-1000-results-v1/`，其中入口页面为
`lidc-1000-review-export-v1/review-samples/index.html`；同步包为
`services/lesion-imaging/artifacts/lesion-corpus/lidc-1000-results-v1.tgz`。没有同步原始 CT、
SEG/SR 全量文件或所有中间 embedding。

覆盖统计仅描述公开源标注肺结节：来源质地字段中 solid pulmonary nodule 1,854、
non-solid pulmonary nodule 196、part-solid pulmonary nodule 161，另有数值型质地记录
`4 out of 5` 为 275、`2 out of 5` 为 63。SR algorithm 直径分层为 `<5 mm` 229、
`5-<10 mm` 1,537、`10-<20 mm` 570、`>=20 mm` 213。这些是来源字段和工程分层，
不是诊断标签或临床阈值。

执行版本核对：远端实际运行的 `stage_lidc_rois.py`、`run_lidc_experiment.py`、
`evaluate_staged_lidc.py` 和 `summarize_staged_lidc.py` 与本地当前版本 SHA-256 一致。
远端 `lesion/lidc_staging.py` 为
`ae77782a1a1115520c52235a516506bbd422c0d533d053e42f83146625c7abe9`，本地当前版本为
`983c852ce51fb1955c8bf57f10b8f11cf80c270184911af33481d1cbc46535b3`。差异是执行启动后
本地把描述文字中的 `pylidc Diameter/Volume` 改为 `SR algorithm Diameter/Volume`，
并微调 SEG/SR 引用方向表述；远端本次生成的审核文字仍按旧文案输出。后续若重新导出审核页，
应记录使用了哪一个文本版本。`download_lidc_ct.py` 与 `inventory_idc_lidc.py` 也有本地后续修正，
但本轮没有重新下载 CT，也没有用这些修正改变已验收结果。

远端代码测试在同一 `cloudbrain-lesion` 环境中通过：
`PYTHONPATH=. /root/miniconda3/envs/cloudbrain-lesion/bin/python -m pytest -q`
返回 48 passed、4 个第三方 deprecation warnings。

## 运行与恢复

运行进度保存在 `pipeline-state.json`，每个病灶编码有模型、预处理、裁剪与向量摘要，
中断后只重用验证通过的缓存。ROI 每患者单独记录成功或失败，最终汇总再开始完整排序。

```bash
cd /root/cloudbrain-lesion/lesion-imaging
export PYTHONPATH=.
export LESION_MODEL_MANIFEST=/root/autodl-tmp/cloudbrain-lesion/models/manifest.json
python scripts/run_lidc_experiment.py \
  --stage-root /root/autodl-tmp/cloudbrain-lesion/data/lidc-1000-staged-v1 \
  --output /root/autodl-tmp/cloudbrain-lesion/data/lidc-1000-offline-ranking-v1 \
  --expected-patients 1000 --queries-per-split 50
```

本地只同步小型清单、结果和代表预览到 Git 忽略的
`services/lesion-imaging/artifacts/lesion-corpus/`，不提交病例大文件。

## 在线服务状态

2026-09-26 复核时，在当前稳定实例的 `/root/autodl-tmp/` 内没有找到旧
`index.faiss` 或 `current` 活动指针。历史记录中的三例快照
`16fd487145034b15a2d437196cabfe6e` 不能视为本实例已激活的在线库。
本轮独立研究索引不调用 `Corpus.publish`，不改变在线索引或医生采用报告状态。
