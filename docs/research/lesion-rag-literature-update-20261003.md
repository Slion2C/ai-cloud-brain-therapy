# 病灶级 RAG 论文对照与改进路线

整理日期：2026-10-03。

本文服务于当前胸部 CT 肺结节病灶级 RAG。核心链路保持不变：

`检测/医生确认 ROI -> 病灶级图像编码 -> 跨患者候选检索 -> 证据重排 -> 可追溯输出`

论文方法只作为编码器、度量学习、跨模态通道或评估协议的增量对照，不把系统改成单纯的病例分类器或通用医学聊天模型。

## 结论先行

当前最值得验证的改进顺序如下：

1. **RAD-DINO/图像自监督编码器并行对照**：当前 MedImageInsight 是合理起点，但其表示包含文本和标签监督。RAD-DINO 说明仅用医学图像预训练也能获得强的医学视觉表示，适合检验当前检索是否受文本监督偏置影响。
2. **真正的 3D 病灶表示**：当前病灶编码使用 tight/context 多切片聚合。可增加固定物理尺寸的 3D crop、轴向/冠状/矢状视图和轻量 attention pooling，再使用同一 FAISS、同一患者隔离和同一 Top-50 候选池比较。
3. **多正例度量学习与难负例**：借鉴 Nodule2vec 和半监督肺结节检索，把同一病灶的多阅片者标注作为多正例；把尺寸相近但形态不一致的候选作为 hard negative。训练只用 gallery，策略只在 development 固定。
4. **真实报告文本的受控跨模态通道**：MedCLIP/GLoRIA/ConVIRT 可作为可选文本通道，但只有真实病灶描述、测量或报告句子才允许触发；公开 SR 属性不能同时作为监督标签和 test 特征。文本通道必须与图像通道做消融和校准。
5. **证据可靠性与拒答校准**：报告生成方向的工作表明关键不只是相似度，而是事实一致性、关键短语和证据引用。当前 `REVIEW_REQUIRED` 应继续保留，并在有盲评标签后训练阈值、校准置信度和报告引用覆盖率。

## 直接相关论文：肺结节检索

| 论文 | 主要方法 | 对当前方案的启发 | 局限 |
|---|---|---|---|
| [Dhara et al., 2016](https://doi.org/10.1007/s10278-016-9904-y), *Content-Based Image Retrieval System for Pulmonary Nodules* | 形态/纹理等内容特征做肺结节 CBIR | 支持保留结构化形态通道，并作为非深度 baseline | 早期特征工程；不能直接代表 3D 深度编码性能 |
| [Pan et al., 2016](https://doi.org/10.1155/2016/3162649), *Rapid Retrieval of Lung Nodule CT Images Based on Hashing and Pruning Methods* | 哈希压缩与剪枝提高大库检索效率 | 可参考向量压缩、粗召回再精排的工程分层 | 评价集和标签是旧协议，不能直接与当前指标排列 |
| [Perez Ibanez et al., 2017](https://doi.org/10.1109/icdmw.2017.158), *Deep Learning for Pulmonary Nodule CT Image Retrieval* | 3D 肺结节 embedding 与在线辅助检索 | 支持把 3D crop 作为当前 2D 多切片方案的对照 | LIDC 规模和标注协议有限；需核对患者划分与训练重叠 |
| [Loyman and Greenspan, 2019](https://doi.org/10.1117/12.2512115), *Lung Nodule Retrieval Using Semantic Similarity Estimates* | 用语义相似度估计训练肺结节检索 | 支持从属性相似转向多阅片者语义相似和相似度学习 | 语义标签仍不是病理真值，不能替代临床盲评 |
| [Nodule2vec, 2020](https://doi.org/10.1007/978-3-030-59725-2_58) | 3D 肺结节低维表示与 CBIR | 最接近的 3D 病灶 embedding 对照；可复现其 3D crop/度量学习思想 | 不应直接替换当前 RAG 主线；LIDC 复用会带来训练重叠问题 |
| [Semi-supervised lung nodule retrieval, 2020](https://arxiv.org/abs/2005.01805) | 用部分标注预测属性，再学习语义相似空间 | 可作为多正例、弱标注和属性不完整场景的研究对照 | 预测属性仍可能形成循环代理，必须保留独立人工相关性评估 |

## 编码器与跨模态表示

| 论文 | 主要方法 | 推荐用法 |
|---|---|---|
| [MedImageInsight, 2024](https://arxiv.org/abs/2410.06542) | 医学图像 embedding，覆盖 CT 等多模态，并报告 image-image search | 当前系统已使用的编码器可作为主 baseline；固定版本后与其他编码器同候选池比较 |
| [RAD-DINO, 2025](https://doi.org/10.1038/s42256-024-00965-w) / [arXiv](https://arxiv.org/abs/2401.10815) | 只用医学图像进行自监督预训练，不依赖文本监督 | **最高优先级新增对照**：比较图像-only 表示是否减少文本属性偏置；不直接替换生产编码器 |
| [GLoRIA, 2021](https://doi.org/10.1109/iccv48922.2021.00391) | 全局-局部图文对比表示 | 可用于病灶 crop 与报告短句的局部对齐实验 |
| [MedCLIP, 2022](https://doi.org/10.18653/v1/2022.emnlp-main.256) | 不要求严格配对的医学图像-文本对比学习 | 适合作为真实报告文本通道的离线对照，不应使用源 SR 属性制造伪文本 |
| [ConVIRT, 2020](https://doi.org/10.48550/arxiv.2010.00747) | 利用图像-描述文本的双向对比学习 | 可作为跨模态检索的经典基线；需要注意胸片与 CT 病灶域差异 |
| [Mahbod et al., 2025](https://doi.org/10.1016/j.engappai.2025.110571), *Evaluating ... Feature Extractors for Content-Based Medical Image Retrieval* | 比较 CNN 与医学 foundation model 作为 CBIR 特征提取器 | 直接支持做 encoder benchmark，不要只比较融合器权重 |

## 数据、报告和证据治理

| 论文 | 主要贡献 | 对当前系统的启发 |
|---|---|---|
| [DeepLesion, 2018](https://doi.org/10.1117/1.jmi.5.3.036501) | 从 PACS bookmark 挖掘大规模病灶数据，覆盖多种病灶 | 可参考病灶级证据对象、来源 provenance 和多病种扩展；不能把 bookmark 自动当成真值 |
| [Knowledge matters, 2022](https://doi.org/10.1016/j.media.2022.102510) | 胸部报告生成中融合通用和特定知识 | 报告生成应区分病灶事实、通用知识和指南建议，分别保留来源 |
| [Improving the Factual Correctness of Radiology Report Generation with Semantic Rewards, 2022](https://doi.org/10.18653/v1/2022.findings-emnlp.319) | 用语义奖励改善报告事实一致性 | 可引入事实检查和“引用覆盖所见”的离线指标，但不把 BLEU/ROUGE 当医学正确率 |
| [Collaboration between clinicians and vision-language models in radiology report generation, 2024](https://doi.org/10.1038/s41591-024-03302-1) | 研究临床医生与视觉语言模型协作 | 支持把医生复核设计成主动确认和纠错环节，而不是自动签发 |
| [RA-RRG, 2026](https://doi.org/10.18653/v1/2026.findings-acl.247) | 通过关键短语提取做多模态检索增强报告生成 | 可参考“先提取病灶事实短语，再检索证据”的流程，但必须验证每个短语能追溯到病灶证据 |

## 建议的可执行实验

### 实验 A：编码器对照

固定当前 1,764 gallery 病灶、411 development 查询、374 test 查询、患者排除规则和 Top-50 候选池，只替换编码器：

1. MedImageInsight baseline；
2. 当前 adapter；
3. RAD-DINO image-only；
4. RAD-DINO + 同样的低秩 adapter；
5. 可选的 3D Nodule2vec 风格 encoder。

只在 development 选择 adapter 强度；test 只运行一次。报告图像 proxy、盲评 Recall@K、nDCG、MRR、延迟和拒答率。没有盲评标签时，只能报告技术代理，不能称为临床检索性能。

### 实验 B：3D 表示增量

在相同 encoder 下比较：

- 当前 tight/context 多切片聚合；
- 固定物理尺寸 3D crop；
- 3D crop + 三正交视图 attention pooling；
- 3D crop + 结构化属性通道。

每种配置都独立生成 FAISS snapshot，禁止混用向量、索引和模型 revision。

### 实验 C：真实文本通道

只使用真实病灶描述或报告句子，比较 image-only、text-only、image+text late fusion。记录文本缺失率、否定词错误、报告来源、通道冲突率和 `REVIEW_REQUIRED` 比例。源属性代理标签不能同时进入 test 特征和 test 评分标签。

## 暂不建议

- 不建议现在直接把 Nodule2vec、RAD-DINO 或 MedCLIP 替换线上 encoder；先做同候选池、同患者划分的研究 snapshot。
- 不建议继续增加固定 RRF 权重网格。当前严格学习型融合 test 为 proxy Top-1/5/10 `0.5615/0.8850/0.9679`，没有优于 adapter；下一步应优先增加真实盲评标签，而不是继续调代理标签。
- 不建议用肺结节恶性评分、报告生成分数或公开 SR 属性宣称病理准确率、临床 Recall 或 SoTA。

