# 胸部 CT 公开病例演示库

2026-09-26 更新：1,000 名患者、240,674 张原始 CT 已完成完整性和像素解码检查，
新一批源标注 ROI、患者隔离研究索引及排序实验见
[LIDC 千例扩库记录](lesion-lidc-1000-expansion.md)。
下文的三例活动快照是历史演示记录，当前稳定实例未发现其活动索引文件。

2026-09-23：已迁移 **3 名公开研究受试者、3 个经空间匹配的结节、406 张 CT 切片**。病例原始体数据、SEG/SR 来源记录和代表图资料位于 Git 忽略目录；当前快照在 AutoDL 数据盘。技术核对不等于临床签审。

## 已有内容

- 本地目录：`services/lesion-imaging/artifacts/lesion-corpus/`（已忽略提交）。
- 浏览入口：`index.html`，可在浏览器直接打开，不依赖外部脚本。
- `downloads/LIDC-IDRI-0001-ct.zip`：TCIA 原始 CT，保留 ZIP 中的许可文件。
- `downloads/LIDC-IDRI-0001-seg.zip`：QIICR 转换的人工结节分割标注。
- `downloads/LIDC-IDRI-0001-sr.zip`：同一结节另一读者的结构化评分。
- `reviewed-cases.json`：当前入库证据、来源摘要、模型框、标注框及技术核验记录。
- `supplementary-reader-evidence.json`：原始英文评分、中文整理及 SR 实例关联，独立于活动索引。
- `verification.json`：实际 GPU HTTP 编码、检索及排除本患者的结果。
- `reviewed-cases-3.json`：三例完整技术核对 manifest；`verification-3.json` 为三例 HTTP 验证。
- `evaluation-set.json`：患者隔离、相关性标注状态和查询定义；跨患者标签仍待合资格审核。

## 来源与描述

CT 来自 [TCIA LIDC-IDRI](https://www.cancerimagingarchive.net/collection/lidc-idri/)，DOI [10.7937/K9/TCIA.2015.LO9QL9SX](https://doi.org/10.7937/K9/TCIA.2015.LO9QL9SX)。DICOM SEG/SR 转换来源 QIICR，DOI [10.7937/TCIA.2018.h7umfurq](https://doi.org/10.7937/TCIA.2018.h7umfurq)，保留 [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/) 许可与文件 SHA-256。

描述分为三层，不能互相冒充：

1. **活动索引的事实文字**：由人工 SEG 的肺结节标记、真实切片范围与 DICOM 空间信息确定性整理，不附加病理结论。
2. **AI 图像观察草稿**：基于实际三张代表图生成，明确 `AI_VISUAL_SUMMARY / UNREVIEWED_NOT_DIAGNOSTIC_EVIDENCE`。与来源原文分开保存；不进入检索的证据摘录。
3. **另一读者的详细评分**：SR 与当前用于几何匹配的 SEG 具有相同患者、检查及结节 Tracking UID，但引用的是另一 SEG 实例，因此单独展示，不混入该分割标注。包含可见程度、内部结构、钙化、球形度、边缘、分叶、毛刺、质地、可疑程度和来源算法的体积/直径。后两项来自 pylidc 0.2.0，不冒充临床长径；医师可疑程度评分不等于病理确诊或概率。

数据经过 Codex 的来源、几何及代表图技术核对，**没有获得临床医师签审**；记录保留 `clinicalReviewStatus=NOT_CLINICALLY_REVIEWED`。源分割用于审核匹配，模型输出仍为检测框且 `mask=null`。

## 已激活的真实索引

- AutoDL 目录：`/root/autodl-tmp/cloudbrain-lesion/data/corpus`。
- 当前快照：`16fd487145034b15a2d437196cabfe6e`。
- 预处理：`ct-nodule-roi-v2-axial3-lung1500-600-margin10mm-w06-fit512`。
- MedImageInsight：1024 维；FAISS `IndexFlatIP`；BGE 真实重排。
- MONAI 第一个检测框与该 SEG 外接框 3D IoU 为 `0.4066717576`，三张叠加图定位一致。框更小，不以检测框边长代替临床测量。
- 三例均经 HTTP 实际编码并返回 `MATCHED`；每次查询排除自身患者后仍可检索另外两例，患者隔离校验通过。
- `verification-3.json` 中的返回顺序是技术检索结果，不是相关性金标准；三例仍不足以支持跨病例 Recall@K 或独立临床性能。

## 扩充流程

从 `services/lesion-imaging` 目录运行：

```powershell
python scripts/build_lidc_demo_corpus.py --root artifacts/lesion-corpus --patients LIDC-IDRI-0003 LIDC-IDRI-0005
python scripts/review_lidc_demo.py --candidate artifacts/lesion-corpus/LIDC-IDRI-0003-candidate.json --detection detector-result.json --output artifacts/lesion-corpus/review
```

第一步只生成**待审核候选**，不设置 `reviewedBy`，不能直接进入索引。下载使用临时文件、有限重试和 ZIP 校验；解析核对 CT 患者/序列、SR 直接引用的 SEG 实例与病灶号、SEG 原始切片与几何。SR 只提取该测量组，不把其他病灶或其他读者的评分合并。

用实际检测器生成 `detector-result.json`，完成框匹配及图像审核后，将通过审核的全部目标病例整理到完整 manifest；不得因为下载失败替换为模拟数据。运行 `python -m lesion.cli build-index --manifest reviewed-cases.json --root <corpus>` 原子启用新快照。修订既有证据须使用新版本 ID，不覆盖旧 ID 内容。

当前活动索引包含三例经技术核对的源 SEG 事实记录。另一读者 SR 资料保留在来源描述中，不能把读者评分自动当作病理或检索相关性标签。

## 验证

Python 原有 37 项测试及真实接口验证已在 AutoDL 记录；当前工作区新增患者隔离评价器测试。真实接口验证保存在 `verification-3.json`；本次未改业务数据库、未创建虚构患者或医生诊断。
