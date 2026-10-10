# AIC P0 数据集暂存说明

本目录只保存下载方法、来源版本和聚合校验信息；原始 DICOM/CSV 数据保存在 Azure VM 的 `/data/aic-datasets/`，不进入 Git。

## 已部署到 VM

| 来源 | 版本/范围 | 预计或实际大小 | 标签边界 | 状态 |
|---|---|---:|---|---|
| LIDC-IDRI | IDC `v25` 索引，300 名患者，每名选 1 个 CT 系列；SEG/SR 标注按患者下载 | CT 28,110,941,814 bytes；标注约 695 MB | 4 名胸部影像科医师的读者标注和属性；不是病理金标准 | CT 300/300 已完成；SEG/SR 已完成，待逐例几何和医生 ROI 复核 |
| MIMIC-IV Demo | 2.2，100 名脱敏患者，选取检验、处方、诊断和人口学表 | 约 4.9 MB（部署归档） | 真实脱敏 EHR 记录；未完成双人临床标签 | 已部署；仅作技术/评测数据源 |
| MIMIC-IV-ED Demo | 2.2，本地急诊表实际覆盖 64 名患者、222 次就诊；选择母体为 100 名 Demo 患者 | 包含在上述归档 | 真实脱敏急诊分诊记录；未完成双人临床标签 | 已部署；仅作技术/评测数据源 |

来源链接：

- [LIDC-IDRI / TCIA](https://www.cancerimagingarchive.net/collection/lidc-idri/)，CC BY 3.0，IDC API 版本记录在 VM 下载目录的 provenance 文件中。
- [MIMIC-IV Demo 2.2](https://physionet.org/content/mimic-iv-demo/2.2/)，Open Data Commons Open Database License 1.0。
- [MIMIC-IV-ED Demo 2.2](https://physionet.org/content/mimic-iv-ed-demo/2.2/)，Open Data Commons Open Database License 1.0。

## VM 目录和复核

```text
/data/aic-datasets/lidc-idri-ct-300/
/data/aic-datasets/lidc-idri-annotations-300/
/data/aic-datasets/physionet/
```

LIDC 下载脚本保留 `provenance.json` 和 `*.s5cmd.txt`。CT 下载完成后脚本报告 `completePatients=300`；SEG/SR 下载报告 `annotationObjects=4468`。这些结果仍然是技术完整性结果，不能直接写成临床准确率。

MIMIC Demo 的每个文件按官方 `SHA256SUMS.txt` 校验；部署归档中包含 `selected-provenance.json`。PhysioNet 出口对 VM 返回 403，因此小型 Demo 在本机校验后通过 SSH 复制到 VM。

## 评测前必须完成

2026-10-10 更新：400 名患者的联合队列已冻结，跨分区身份检查通过；773 个 ROI 的来源 UID 和几何匹配已通过，人工 ROI 复核仍未完成。冻结分母、哈希及模型训练重叠限制见 [公开数据冻结说明](../../../docs/evaluation/aic/public-evidence-freeze.md)。AI 模拟复核不能替代下列真人临床标签要求。

1. 对 LIDC CT 与 SEG/SR 做逐层空间引用匹配，排除未引用或不匹配序列。
2. 用两名影像专业人员盲法复核病灶相关性，第三人仲裁分歧，写入 `clinical-labels.schema.json`。
3. 按患者级冻结 `train/development/test`，运行泄漏检查并保存 SHA-256。
4. MIMIC Demo 只提供原始脱敏 EHR/分诊记录；分诊、检验和处方指标在完成双人标注前保持 `UNSCORABLE`。
5. 原始患者数据、影像和完整模型响应不得提交 Git 或学生端。
