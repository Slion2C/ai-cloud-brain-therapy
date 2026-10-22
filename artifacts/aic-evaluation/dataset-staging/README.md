# AIC P0 数据集暂存说明

本目录只保存下载方法、来源版本和聚合校验信息；原始 DICOM/CSV 数据保存在 Azure VM 的 `/data/aic-datasets/`，不进入 Git。

## 已部署到 VM

| 来源 | 版本/范围 | 预计或实际大小 | 标签边界 | 状态 |
|---|---|---:|---|---|
| LIDC-IDRI | IDC `v25` 索引，300 名患者，每名选 1 个 CT 系列；SEG/SR 标注按患者下载 | CT 28,110,941,814 bytes；标注约 695 MB | 4 名胸部影像科医师的读者标注和属性；不是病理金标准 | CT 300/300 已完成；SEG/SR 已完成，待逐例几何和医生 ROI 复核 |
| MIMIC-IV Demo | 2.2，100 名脱敏患者，选取检验、处方、诊断和人口学表 | 约 4.9 MB（部署归档） | 真实脱敏 EHR 记录；未完成双人临床标签 | 已部署；仅作技术/评测数据源 |
| MIMIC-IV-ED Demo | 2.2，本地急诊表实际覆盖 64 名患者、222 次就诊；选择母体为 100 名 Demo 患者 | 包含在上述归档 | 真实脱敏急诊分诊记录；未完成双人临床标签 | 已部署；仅作技术/评测数据源 |
| VinDr-CXR | v1.0.0，下载影像中确定性抽取 50 个 DICOM（25 个异常、25 个纯 No finding）及对应标签/框选 | 549,294,525 bytes | 来源发现标签，50 张影像有 75 条标注；患者标识为空，不能证明患者级划分 | 已暂存；来源、许可和媒体复核待完成 |
| MIETIC | 1.0.0，9,629 条指令记录（9,630 个物理数据行含 1 行重复表头）、50 条验证样本，以及提示词、SQL 和评测代码 | 23,815,677 bytes | 官方记载样本专家审核；验证表含原始 acuity，最终 RETAIN 36 / REMOVE 14 | 已暂存；官方文件比对、个人授权和划分待完成 |
| MIMIC-IV-ED 完整归档 | 用户提供 `mimic-iv-ed_2.2.zip`，保留原始 ZIP | 121,986,287 bytes | 完整 ED 归档，与上述 100 人公开 Demo 分开登记；未统计患者数 | 已暂存；包内 8 个 SHA 条目通过，许可待核验 |
| LIDC 派生 YOLO 切片包 | `肺部CT数据集LIDC-IDRI.zip`，20,204 张二维 CT 派生切片及 YOLO 标签 | 971,428,728 bytes | Benign/Equivocal/Malignant 来源标签；不是原始 DICOM/LUNA；train/valid/test 患者号重叠 | 私有内部演示；允许切片级工程指标，禁止临床评分和学生端 |

来源链接：

- [LIDC-IDRI / TCIA](https://www.cancerimagingarchive.net/collection/lidc-idri/)，CC BY 3.0，IDC API 版本记录在 VM 下载目录的 provenance 文件中。
- [MIMIC-IV Demo 2.2](https://physionet.org/content/mimic-iv-demo/2.2/)，Open Data Commons Open Database License 1.0。
- [MIMIC-IV-ED Demo 2.2](https://physionet.org/content/mimic-iv-ed-demo/2.2/)，Open Data Commons Open Database License 1.0。
- VinDr-CXR v1.0.0 的本地来源由用户提供；许可证和字段说明随部署包保存。

## VM 目录和复核

```text
/data/aic-datasets/lidc-idri-ct-300/
/data/aic-datasets/lidc-idri-annotations-300/
/data/aic-datasets/physionet/
/data/aic-datasets/vindr-cxr-demo/
/data/aic-datasets/mietic-demo/
/data/aic-datasets/mimic4-ed-demo/
```

2026-10-12 新增包总量约 0.65 GiB，110 个文件通过逐项传输校验。MIETIC 的 49 个包内 SHA 条目和 ED 归档的 8 个条目通过；这证明包内一致性，不能替代官方来源认证。部署登记见 [vindr-mietic-deployment.json](vindr-mietic-deployment.json)，传输清单 `/data/aic-datasets/checksums.json` 的原始字节 SHA-256 为 `3fb37b8a4bb64c890a3523aabbb16b8ac7c84eebfb319a492ff01cc299d35cbd`。

三份新增包都包含 PhysioNet Credentialed Health Data License 1.5.0，须核验使用者资质和数据使用协议。暂存目录隔离保存，不进入学生接口、第三方 AI 或现有冻结测试集。VinDr 缺少患者关联标识；MIETIC 的 9,629 条指令记录缺少 subject_id，50 条验证样本的患者字段表头存在原始编码问题，读取时应记录规范化，不改原始文件。AI 角色模拟与来源专家意见分开记录。原始数据未进入 Git；本机未识别的 3.15 GiB 多卷归档已排除。

2026-10-12 已确认三个官方版本、DOI 与许可条款，并确认 VinDr 的影像医生标注方法及 MIETIC 的来源样本专家审核方法。官方 SHA 清单无登录访问返回 403，本地文件身份及个人 DUA 仍待核验。MIETIC 的一行重复表头明确计为非病例，原始 9,630 行和 50 条验证样本分母保留，详见 [来源确认](../../../docs/evaluation/aic/imported-source-verification.md)。

新增数据的只读审计入口和复现命令见 [导入数据审计](../../../docs/evaluation/aic/imported-dataset-audit.md)。VinDr 是单帧胸片数据，标签与二维框按胸片语义核验；现有 CT 算法的三维体积、病灶和检索评测继续按 LIDC 来源登记。

本机百度网盘导入的 LIDC 派生包由 [audit_lidc_derived_demo.py](../../../scripts/audit_lidc_derived_demo.py) 只读审计，结果见 [lidc-derived-demo-audit.json](lidc-derived-demo-audit.json)。该包仅用于账号所有者的私有切片级演示和工程调试；`internalTechnicalMetricsEligible=true` 不等于 `clinicalScorable=true`。原始 ZIP 不进入 Git、学生接口或第三方 AI。

远程 VM 部署收据见 [lidc-derived-vm-deployment.json](lidc-derived-vm-deployment.json)。网关只读取聚合审计文件，原始 ZIP 所在目录保持 0700，容器无法读取原始压缩包。

LIDC 下载脚本保留 `provenance.json` 和 `*.s5cmd.txt`。CT 下载完成后脚本报告 `completePatients=300`；SEG/SR 下载报告 `annotationObjects=4468`。这些结果仍然是技术完整性结果，不能直接写成临床准确率。

MIMIC Demo 的每个文件按官方 `SHA256SUMS.txt` 校验；部署归档中包含 `selected-provenance.json`。PhysioNet 出口对 VM 返回 403，因此小型 Demo 在本机校验后通过 SSH 复制到 VM。

## 评测前必须完成

2026-10-10 更新：400 名患者的联合队列已冻结，跨分区身份检查通过；773 个 ROI 的来源 UID 和几何匹配已通过，人工 ROI 复核仍未完成。冻结分母、哈希及模型训练重叠限制见 [公开数据冻结说明](../../../docs/evaluation/aic/public-evidence-freeze.md)。AI 模拟复核不能替代下列真人临床标签要求。

1. 对 LIDC CT 与 SEG/SR 做逐层空间引用匹配，排除未引用或不匹配序列。
2. 用两名影像专业人员盲法复核病灶相关性，第三人仲裁分歧，写入 `clinical-labels.schema.json`。
3. 按患者级冻结 `train/development/test`，运行泄漏检查并保存 SHA-256。
4. MIMIC Demo 只提供原始脱敏 EHR/分诊记录；分诊、检验和处方指标在完成双人标注前保持 `UNSCORABLE`。
5. 原始患者数据、影像和完整模型响应不得提交 Git 或学生端。
