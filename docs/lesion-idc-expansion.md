# IDC 病例扩充与技术实验记录

复核日期：2026-09-24。用途：研究技术演示，未经临床评价。

本批从 NCI Imaging Data Commons 的 `lung_fused_ct_pathology` 集合取得 6 名公开患者。临床表对每个 CT 结节记录了 `invasive_adenocarcinoma`、CT 结节尺寸、实性成分、体积、层厚、层间距和 CT-组织病理结节重叠度。每例同时取得描述为 `Nodule Segmentation from majority voting based on 3 rater manual` 的结节掩膜；血管分割没有下载到候选目录。

下载和迁移结果：

- 6 名独立患者；1,602 张 CT 和 1,602 个结节掩膜对象。
- 本机压缩包 SHA-256：`d5ca7af2962465e910e30a9189ce9b41d6c35cd48dcc75d81100af584baa8372`。
- AutoDL 数据盘：`/root/autodl-tmp/cloudbrain-lesion/data/idc-lung-fused-ct-pathology-reviewed/`。
- 6 例均通过患者标识、CT 方向/层间距、像素间距、逐层 `ImagePositionPatient` 对齐；层间距分别为 1、1、5、1、2、1 mm。
- 该来源的“SEG”实际是 `Modality=SEG` 的逐层单帧图像对象，不是带标准引用序列的 DICOM SEG。掩膜背景原始值为 1024，前景通常为 1025；校验器按逐层众数统计前景，避免把背景当病灶。

AutoDL 已生成候选派生资产：

- `derived/LungFCP-*/volume.npy`：HU 体数据。
- `derived/LungFCP-*/mask.npy`：与体数据同空间的二值掩膜。
- `derived/LungFCP-*/metadata.json`：安全几何元数据、源实例 UID、掩膜编码和摘要。
- `derived/candidate-manifest.json`：6 条 `PENDING_DOCTOR_ROI` 候选，`split=pending_review`，不会被 `Corpus.ingest` 接受。

当前技术分层结果：6 例均为来源临床表中的侵袭性腺癌，CT 结节尺寸均在 `>=8 mm`，由总尺寸与实性成分字段标记为 `PART_SOLID`（该密度标记仍需合资格审核）；形态和扫描质量尚未有经过验证的标签，均保持 `PENDING_REVIEW`。这批病例因此补充了病理类别和半实性大结节层，但还没有覆盖良性、磨玻璃纯 GGO、鳞癌或感染性结节。

MONAI 真实检测已在 4090 上对 6 例运行；每例得到 11–45 个候选框，未达到输出上限。与来源掩膜框的最佳 3D IoU 依次为 0.185、0.229、0.490、0.314、0.371、0.609。结果只用于几何核对，不能当作敏感度、外部验证或疾病诊断；所有 ROI 仍需医生确认。

MedImageInsight 多尺度编码已对 6 例运行，得到 1024 维向量。使用统一文字查询 `肺结节，公开人工标注区域`，比较患者隔离后的 image-only、BGE-only 和 RRF 联合排名。BGE-only 的前列在查询之间高度重复，说明统一文字会覆盖图像排序；该实验没有合格相关性标签，不能计算 Recall@K 或声称 SOTA。

已加入的可重复脚本：

- `services/lesion-imaging/scripts/download_idc_corpus.py`：IDC API/S3 下载、断点复用、对象 SHA-256 和临床表保存。
- `services/lesion-imaging/scripts/validate_idc_series.py`：患者、几何、逐层掩膜对齐校验。
- `services/lesion-imaging/scripts/prepare_idc_cases.py`：生成 HU 体数据、掩膜、候选框和待审核清单。
- `services/lesion-imaging/scripts/evaluate_idc_detection.py`：检测框与来源掩膜框的技术 IoU。
- `services/lesion-imaging/scripts/evaluate_idc_ranking.py`：图像、BGE、RRF 排名行为实验。

当前活动 FAISS 快照仍为 `16fd487145034b15a2d437196cabfe6e`，仍只有原来的 3 条向量。新增 6 例必须完成医生 ROI 审核、病理证据复核、患者级评价标注和完整快照重建后，才可进入活动索引。

## SPIE-AAPM 第二批

另外从 IDC 的 `spie_aapm_lung_ct_challenge` 选择并迁移了 6 名患者的 1,854 张 CT 和 6 个标准 DICOM SEG。临床表覆盖 3 例 `Benign nodule`、3 例 `Primary lung cancer`；CT002 有两个临床结节，因此转换为 7 条待审核病灶候选。SEG 引用 CT 实例校验全部通过，segment 2 为 Nodule，优先使用了放射科修正 SEG（可用时）。

SPIE 的 AI/修正分割是挑战数据的标注来源，不等同于组织病理。部分 segment 2 前景包含多个区域或与临床中心坐标存在偏差，候选已保留 `centerSelectionFallback`、`patientHasMultipleLesions` 等审计字段，未进入向量库。该批仍需逐病灶医生确认。

## 远端真实模型实验（2026-09-24）

本机传输到 AutoDL 的脚本在 `cloudbrain-lesion` 环境中完成了真实 GPU 实验；原始病例和派生体数据已在数据盘，不重复上传。实验输出同步回本机忽略目录 `services/lesion-imaging/artifacts/lesion-corpus/`。

- Lung-Fused 批次：6 个候选、6 名患者、1024 维 MedImageInsight，耗时约 23.86 秒。
- SPIE 批次：7 个候选、6 名患者、1024 维 MedImageInsight，耗时约 25.57 秒；CT002 的两个病灶按病灶级运行，同时按 `subjectId` 排除同一患者，未把患者内病灶当作独立患者。
- 两批均运行 image-only、BGE-only 和 RRF 联合排序。统一查询下 BGE 前列高度重复，联合排序受文字分数影响；结果是排序行为诊断，不是 Recall@K、敏感度或 SOTA 结果。
- 分层清单显示 Lung-Fused 为 6 例侵袭性腺癌、`>=8 mm`、候选 `PART_SOLID`；SPIE 为 7 个病灶（4 个 `Benign nodule`、3 个 `Primary lung cancer`），尺寸、密度和扫描质量均为 `PENDING_REVIEW`。
- 活动 FAISS 快照仍为 `16fd487145034b15a2d437196cabfe6e`，记录数仍为 3；新增候选没有进入线上检索。

## LIDC 1000 患者文字目录（待扩容）

已从 IDC 的 `lidc_idri` 清单中确定性选择 1,000 名患者，生成文本和来源目录：
`services/lesion-imaging/artifacts/lesion-corpus/lidc-1000-text-catalog.json`。这一步没有下载 CT 像素，也没有改动 FAISS。

- IDC CT 源清单为 1,018 个序列、1,010 名有可用 CT 序列的患者；本次选取 1,000 名。
- 其中 865 名同时有 IDC SEG 和 SR 系列，135 名只有 CT，没有可直接匹配的 IDC 病灶标注。
- 目录中的每条文字描述只说明 CT、切片数和标注可用性；结节数量、读者属性、病理状态和三维 ROI 均保持待核验。
- IDC 全部 CT 源大小约 0.128 TB，当前 AutoDL 50GB 数据盘剩余约 34GB。若保留原始 CT、SEG/SR、派生体数据和下载临时空间，目标总容量至少 200GB，建议 256GB；扩容前不启动 1000 例原始 CT 下载。
- 在扩容前已先迁移标注对象到 `/root/autodl-tmp/cloudbrain-lesion/data/lidc-1000-annotations/`：13,625 个 SEG/SR 文件，实际约 3.2GB，并记录逐文件 SHA-256。解析得到 865 名患者的 SR/SEG 读者与算法字段，0 个 DICOM 解析错误；135 名患者仍只有 CT 清单，不能生成病灶级描述。
- 增强文字目录同步到 `services/lesion-imaging/artifacts/lesion-corpus/lidc-1000-text-catalog-enriched.json`。描述包含读者恶性可疑度、纹理、边缘、毛刺、分叶、钙化、体积和算法直径等原始字段，但全部保持 `PENDING_DICOM_SEG_ROI`，没有进入活动 FAISS。

## 稳定实例续作（2026-09-24）

稳定 AutoDL 连接为 `connect.bjb2.seetacloud.com:44277`，数据盘 250GB。使用本机作为中转下载并上传了固定 revision 的三组研究权重；远端 `models/manifest.json` 已对 75 个受控文件完成 SHA-256 核验。远端 CUDA 为 PyTorch 2.4.0+cu121、NVIDIA GeForce RTX 4090 D。

远端模型 smoke 已通过：检测 5.70 秒、MedImageInsight 编码 21.23 秒、BGE 重排 7.62 秒；峰值显存分别约 0.62、2.73、2.48GB。该结果只证明运行兼容性，不代表检测、检索或临床性能。

1,000 例 SEG/SR 已完成迁移：13,625 个对象、约 3.2GB；逐个解析得到 865 名有可解析标注患者，0 个 DICOM 解析错误，增强目录仍全部为 `PENDING_DICOM_SEG_ROI`。CT 像素正在按 8 个互不重叠批次并行断点下载，目录目标约 123.3GiB；完成后必须逐患者核对实例数、Series UID 和空间元数据，再生成派生 ROI。原始 CT 和标注不会自动写入活动 FAISS。
