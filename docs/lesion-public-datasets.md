# 公开胸部 CT 数据集清单

整理日期：2026-09-24。用途：胸部 CT 结节级 RAG 的公开数据源筛选，未经临床评价。

表中的规模是官网或论文中常见的 release 规模；真正下载前必须保存当次 release manifest、许可文件和对象摘要。公开影像不等于可以把原始数据或原始诊断改写成项目自有数据。

## 优先用于结节级 RAG

| 数据集 | 常见规模 | 可用标注/证据 | 访问和限制 | 本项目用途 |
| --- | --- | --- | --- | --- |
| [LIDC-IDRI](https://www.cancerimagingarchive.net/collection/lidc-idri/) | 约 1,018 名受试者 | 4 名胸部放射科医师的结节轮廓、属性和恶性可疑评分 | TCIA，常见 release 标注为 CC BY 3.0；没有统一病理真值 | 结节形态、大小、密度和读者评分基线；当前已有 3 例 |
| [LUNA16](https://luna16.grand-challenge.org/) | 888 个 CT、约 1,186 个结节 | 结节中心和直径 | LIDC 派生挑战集，条款以挑战页为准；与 LIDC 有数据重叠 | 检测/检索技术基线；不能作为 LIDC 的独立测试集 |
| [LNDb](https://lndb.grand-challenge.org/) | 约 294 个 CT，规模以 release 为准 | 多名读者的结节标注和评分 | Grand Challenge 下载，需接受当期条款 | 补充读者一致性和小结节形态；入库前核对版本和许可 |
| [SPIE-AAPM Lung CT Challenge](https://www.cancerimagingarchive.net/collection/spie-aapm-lung-ct-challenge/) | 挑战集为数十例，已选择 6 名患者 | 结节中心、诊断字段和标准 DICOM SEG | 挑战数据标注不等于病理；当前已有 6 例、7 个病灶待审核 | 良性/原发肺癌候选，适合病灶级复核 |
| [Lung-Fused-CT-Pathology](https://api.imaging.datacommons.cancer.gov/v3/collections/lung_fused_ct_pathology) | IDC collection，当前已选择 6 名患者 | CT 结节、病理相关临床表和多数投票掩膜 | IDC 来源；掩膜需要逐层几何核对 | 侵袭性腺癌和半实性大结节；当前已有 6 例待审核 |

## 肺癌和病理关联数据

| 数据集 | 常见规模 | 可用标注/证据 | 限制 | 本项目用途 |
| --- | --- | --- | --- | --- |
| [NSCLC-Radiomics](https://www.cancerimagingarchive.net/collection/nsclc-radiomics/) | 约 422 名 NSCLC 患者 | CT、临床资料和放疗/结构信息，具体结构以 release 为准 | 多数标签是患者或肿瘤级，不可自动套给每个肺结节 | 肺癌患者级分层、扫描质量和疗效相关研究；需单独建立肿瘤级索引 |
| [NSCLC-Radiogenomics](https://www.cancerimagingarchive.net/collection/nsclc-radiogenomics/) | 约 200 名患者 | CT、临床结局和基因组关联字段 | 不是天然的病灶级病理标签 | 癌症表型和预后检索；不能直接替代结节 ROI 证据 |
| [TCGA-LUAD](https://www.cancerimagingarchive.net/collection/tcga-luad/) / [TCGA-LUSC](https://www.cancerimagingarchive.net/collection/tcga-lusc/) | 以 collection release 为准 | CT 与 TCGA 病理/组学关联 | 癌症标签通常是患者级，检查协议和可用 CT 不一致 | 仅在患者级证据明确、病灶匹配后使用 |
| [CPTAC-LUAD](https://www.cancerimagingarchive.net/collection/cptac-luad/) / [CPTAC-LSCC](https://www.cancerimagingarchive.net/collection/cptac-lscc/) | 以 collection release 为准 | CT 与 CPTAC 病理/蛋白组关联 | 组学和影像的患者匹配需要逐例核验 | 研究病理关联，不直接当作结节级真值 |

## 感染和弥漫性肺病

这些数据不应强行塞进肺结节索引，应建立区域级或器官级索引。

| 数据集 | 常见规模 | 标注 | 许可/限制 | 本项目用途 |
| --- | --- | --- | --- | --- |
| [MosMedData](https://mosmed.ai/) | 约 1,110 个胸部 CT | COVID 肺部受累等级，只有部分病例有像素级病灶掩膜 | 下载和使用条款以官网当前版本为准；标签主要是感染受累范围 | 感染区域检索和扫描质量分层，不作为肺结节病理证据 |
| [COVID-19 CT Lung and Infection Segmentation](https://zenodo.org/records/3757476) | 约 20 个 3D CT，具体以 Zenodo release 为准 | 肺和感染区域掩膜 | Zenodo release 许可和引用要求必须随数据保存 | 区域级分割 smoke 和感染病例检索 |

## 大规模弱标签或辅助分割数据

| 数据集 | 常见规模 | 标注 | 适用边界 |
| --- | --- | --- | --- |
| [DeepLesion](https://nihcc.app.box.com/v/DeepLesion) | 约 10,594 项 CT 研究、32,120 个弱标签病灶 | 从临床影像标记中提取的框和标签 | 标签弱、病灶粒度混杂；适合预训练/候选召回，不是病理金标准 |
| [Data Science Bowl 2017](https://www.kaggle.com/c/data-science-bowl-2017) | 约 2,000 个低剂量 CT | 患者级肺癌分类标签 | Kaggle 条款、格式和标签定义独立；缺少稳定的病灶级掩膜 |
| [SegTHOR](https://segthor.grand-challenge.org/) | 数十例胸部 CT | 心脏、主动脉、气管和食管轮廓 | 器官分割挑战集，不是结节疾病集 | 校验器官级 ROI 和建立区域索引 |
| [StructSeg 2019 Thoracic OAR](https://structseg2019.grand-challenge.org/) | 以挑战 release 为准 | 胸部器官/危及器官轮廓 | 挑战条款和非结节粒度 | 扫描质量、器官级定位和预处理验证 |

## 不宜直接视为公开可下载

COPDGene、NLST 等大型筛查队列通常需要申请、数据使用协议或受控访问。它们可以作为后续申请目标，但当前不应写入“已获取病例库”。

## 纳入流程

每个来源至少保存：

1. collection URL、DOI 或 challenge 页面、release 日期和许可文件；
2. 去标识患者 ID、Study/Series/SOP UID 关系和原始文件 SHA-256；
3. 标注类型：病理、报告、随访、读者评分、算法 SEG 或弱标签；
4. CT 与标注的空间匹配结果、ROI 审核人和审核时间；
5. 患者级 `split`、相关性标签和排除列表。

当前最合理的扩充顺序是：先完成现有 Lung-Fused 和 SPIE 的医生 ROI 复核，再迁移 NSCLC-Radiomics/NSCLC-Radiogenomics 的少量患者级癌症证据，同时单独建立 MosMedData 感染区域索引。LIDC/LUNA16 适合技术基线，但不能与训练来源重叠后宣称独立 SOTA。
