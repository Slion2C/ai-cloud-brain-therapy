# Imported dataset audit（导入数据集只读审计）

`scripts/audit_imported_aic_datasets.py` 对已落到 VM 数据盘的公开数据集做只读、可复现的
结构审计。它只输出聚合计数/哈希/状态/固定原因码，**绝不输出患者文本、原始 ID、DICOM 路径、
标签行、文件名或异常消息**。所有源文件只读打开；报告文件 0600、新创建的专用目录 0700。

## 运行

```bash
# 基础审计（不解码像素）
python scripts/audit_imported_aic_datasets.py \
  --sources-root /data/aic-datasets \
  --output /data/aic-evidence/imported-dataset-audit.json

# 追加像素解码验证（需 numpy+pydicom；缺失时记录 PIXEL_DECODE_UNAVAILABLE 并 FAIL）
python scripts/audit_imported_aic_datasets.py \
  --sources-root /data/aic-datasets \
  --output /data/aic-evidence/imported-dataset-audit.json \
  --verify-pixels

# 传输清单期望 SHA256 可覆盖（默认固定值）
#   --expected-manifest-sha256 3fb37b8a4bb64c890a3523aabbb16b8ac7c84eebfb319a492ff01cc299d35cbd
```

所有路径（含根 `checksums.json`、各 CSV/manifest、images 目录与每个 DICOM 成员）统一经
`safe_join` 校验：拒绝绝对路径、Windows 盘符、UNC、`..` 逃逸，以及任意中间目录/目标为
符号链接。ZIP 成员与 SHA 清单同样拒绝重复、逃逸与绝对成员，并按 SHA 清单所在目录精确定位
成员（不做根目录同名回退）。

## 审计内容

- **传输清单**：校验 `checksums.json` 自身 SHA256 是否等于期望值，再逐条校验清单内每个文件
  的 bytes/SHA256（两者都通过才计为 verified）。严格拒绝空清单、缺失 hash/bytes、非法 hash、
  非整数/负 bytes、重复规范化路径；绝对/UNC 路径在 `safe_join` 阶段即被拒绝。
- **vindr-cxr-demo**：images 计数/重复/缺失/多余；读取原始 `image_labels_test.csv` 与筛选表
  逐 ID 比对标签值（改值/缺失即 `LABEL_MISMATCH`）；`No finding=1` 且另有病灶=1 判矛盾；
  固定分母 abnormal 25 / pure No finding 25。标注须**精确等于**原始 `annotations_test.csv`
  中选中 ID 的多重集（丢行/多行/多余 ID 即 `ANNOTATION_MISMATCH`）。坐标校验使用
  `math.isfinite`、非负、`x_min<=x_max`、`y_min<=y_max`，并在有 DICOM Rows/Columns 时校验
  落在可用维度内；`No finding` 标注行坐标必须为空（非空即 `NO_FINDING_WITH_COORDS`）。
  selection-manifest 的 `selectedCount/labelRows/annotationRows` 与实际不符、缺必需列均 FAIL。
  DICOM 身份/像素为可选能力：无 `pydicom` 时 `dicom.verified=false`；`--verify-pixels` 时
  逐张解码并校验 shape 恰为 (Rows, Columns)（单帧）且元素有限，失败即 `PIXEL_DECODE_FAILED`。
- **mietic-demo**：校验包内 `SHA256SUMS.txt`（重复/非法行不静默忽略）；MIETIC.csv 行数；
  validate-samples 的独立 subject 数、`Expert Opinion`（仅 AGREE/DISAGREE/UNCERTAIN）与
  `Final Decision`（仅 RETAIN/REMOVE）分布、acuity（严格整数 1..5）。`Expert Opinion` 是评审
  一致性，不是 ESI 分级；`subject_id` 表头 mojibake 仅读取时规范化并记录，原始文件不改。
  `mieticCsv.rows` 统计 CSV 表头之后的物理行数：本次 9,630 行含 1 行重复表头，实际指令
  记录为 9,629；差异、来源标注方法和授权状态见 [来源确认](imported-source-verification.md)。
- **mimic4-ed-demo**：流式校验 `mimic-iv-ed_2.2.zip` 内部 SHA 清单成员（不解压、不导入）；
  记录 macOS 垃圾条目数。

## 固定状态

- `clinicalMetricsEligible=false`
- `clinicalStatus=UNSCORABLE`
- `trainingOverlap=UNKNOWN`
- CXR 患者标识为空 → `patientSplitStatus=UNVERIFIABLE`

## 私有 LIDC 派生切片包

百度网盘导入的 `肺部CT数据集LIDC-IDRI.zip` 是二维 JPG/YOLO 派生包，不是原始
LIDC/LUNA DICOM。使用专用只读审计器生成聚合登记，不解压也不把原始文件写入仓库：

```bash
python scripts/audit_lidc_derived_demo.py \
  --archive "D:\\BaiduNetdiskDownload\\肺部CT数据集LIDC-IDRI.zip" \
  --output artifacts/aic-evaluation/dataset-staging/lidc-derived-demo-audit.json
```

该包允许账号所有者进行切片级工程指标和内部流程演示，状态为
`internalTechnicalMetricsEligible=true`。由于三个 split 存在患者重叠，且没有本项目
双盲复核、冻结测试集和训练成员证明，`clinicalScorable` 固定为 `false`；任何内部结果
都不能改写为独立临床验证或发布到学生端。

## 输出与安全

- 报告仅含聚合计数、哈希校验结果、固定原因码（如 `SHA_MISMATCH`、`DUPLICATE_PATH`、
  `LABEL_MISMATCH`、`ANNOTATION_MISMATCH`、`PIXEL_DECODE_UNAVAILABLE` 等）。
- 输出路径不得位于 sources-root 内；输出或其任意祖先为符号链接时拒绝写入。
- 新目录逐级以 0700 创建；已有父目录权限保持不变；报告文件以 0600 独占创建后原子替换。

## VM 离线复现（offline container）

在 VM 上用固定镜像隔离复现（只读根文件系统 + 网络断开 + 受限资源）。`/sources`、`/tools`
只读，`/outputs` 可写，`/tmp` 为 tmpfs；以 `azureuser`（UID 1000）运行，避免 root 写入的
0600 报告无法被 azureuser 读取/回取。

```bash
docker run --rm \
  --user 1000:1000 \
  --network none \
  --cpus 1 \
  --memory 768m \
  --read-only \
  --tmpfs /tmp:rw,nosuid,noexec,size=128m \
  --entrypoint python \
  --mount type=bind,src=/data/aic-datasets,dst=/sources,readonly \
  --mount type=bind,src=/data/aic-tools/import-audit-20261012-v1,dst=/tools,readonly \
  --mount type=bind,src=/data/aic-evidence/aic-imported-20261012-v1,dst=/outputs \
  --workdir /tools \
  sha256:c5b0a305cf98a9308af6619455045f7d757f03b24f5b89325ac3a6e722b41443 \
  -B /tools/scripts/audit_imported_aic_datasets.py \
    --sources-root /sources \
    --output /outputs/source-audit.json \
    --verify-pixels
```

- 镜像 `sha256:c5b0a305cf98a9308af6619455045f7d757f03b24f5b89325ac3a6e722b41443`
  （Python 3.11 + pydicom 3.0.1 + numpy 1.26.4）。
- 单元测试沿用该命令的镜像和容器选项，将镜像后的参数替换为：
  `-B -m unittest scripts.tests.test_audit_imported_aic_datasets -v`。

## 测试

```bash
python -m unittest scripts.tests.test_audit_imported_aic_datasets -v
```
