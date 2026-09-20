# 四项检查的影像识别与 RAG 文献调研

检索日期：2026-09-20。范围仅限当前项目实际开放的 **头颅 CT、胸部 CT、心电图、腹部超声**。本次为面向产品设计的定向检索，不是系统综述。

## 结论

四项检查都有相关视觉语言模型或医学信号与语言模型研究。但「读取影像」「检索知识」「生成报告」是不同能力，应分别建立和验证：

1. 头颅 CT、胸部 CT：已有针对三维扫描／多切片的专用模型。论文结果不能直接套用到上传一两张截图的工作流。
2. 心电图：已有波形图片加临床文本的视觉语言模型，也有原始十二导联信号与文本的对齐模型。两种输入路径需要不同的预处理与模型。
3. 腹部超声：已有直接针对腹部标准切面质控和胆囊息肉的研究；这些结果不代表能完成肝胆胰脾肾的全覆盖诊断。
4. RAG：可检索规范、术语、相似病例和报告示例，支持解释及报告生成。现有研究中也有 RAG 仅用于训练数据构建的情况。
5. 本次未找到一个已充分验证、开箱即用、同时覆盖这四项检查的统一「图片上传 → LLM + RAG → 完整诊断报告」方案。

## 1. 头颅 CT

### [1] BrainGPT：优先阅读

**论文**：Towards a holistic framework for multimodal LLM in 3D brain CT radiology report generation.\
**发表**：Nature Communications，2025。\
**链接**：https://doi.org/10.1038/s41467-025-57426-0\
**开放全文**：https://pmc.ncbi.nlm.nih.gov/articles/PMC11885477/\
**核对层级**：摘要及全文。

- **输入与方法**：多切片头颅 CT 与对应报告，基于 Otter 架构进行临床视觉指令微调。全文说明模型输入按扫描采样为 **24 张切片**。
- **数据**：18,885 组扫描—报告配对；训练数据主要来自台湾某医院阿尔茨海默病患者，平均年龄约 82.6 岁，有明显人群特征。
- **结果**：摘要报告 FORTE 平均 F1 为 0.71。该数值是报告临床特征评价指标，不能解释为“诊断准确率 71%”。
- **RAG 关系**：主要研究多切片识别、报告生成和评价，并不是一个现成的在线 RAG 系统。
- **资源**：代码 DOI https://doi.org/10.5281/zenodo.14852686 ；模型权重 https://huggingface.co/Charliebear/BrainGPT 。训练数据需申请，不能称为完整公开数据集。
- **对项目的启示**：头颅 CT 工作区应保留同次检查的切片顺序、覆盖范围与窗设置。上传截图时只能研究对已提供切片的辅助描述；要复现这类模型，需要从原始序列形成符合模型要求的多切片输入。

### 新近补充，需与正式发表论文区分

**ERBrain**：A retrospective study of a Chinese vision-language large model for emergency 3D brain CT interpretation，2026 年 7 月预印本。\
https://doi.org/10.64898/2026.07.11.26357421

摘要描述三维头颅 CT、中国语境报告生成、急诊分级与轻量知识增强提示；使用超过 10,000 项多中心检查。本次仅核对摘要，不能将“知识增强提示”直接归类为已经实现动态检索的 RAG。预印本身份及回顾性设计需要保留。

## 2. 胸部 CT

### [2] CT-RATE / CT-CLIP / CT-CHAT：数据与模型路线最明确

**论文**：Generalist foundation models from a multimodal dataset for 3D computed tomography.\
**发表**：Nature Biomedical Engineering，2026，2026-02-12 首次发表。\
**链接**：https://doi.org/10.1038/s41551-025-01599-y\
**索引**：https://pubmed.ncbi.nlm.nih.gov/41680439/\
**核对层级**：正式发表版本摘要；本次出版社全文连接失败。

- **输入**：三维非增强胸部 CT 体数据及配套放射报告。
- **数据**：CT-RATE 包含 25,692 例扫描、21,304 名患者；CT-CHAT 使用超过 270 万组问答数据微调。
- **能力拆分**：CT-CLIP 学习影像与文本的共同表征，用于异常识别与病例检索；CT-CHAT 将视觉编码器和语言模型连接，支持三维 CT 问答。
- **RAG 关系**：病例检索／跨模态向量检索可为影像 RAG 提供基础；摘要不足以证明其已实现本项目所需的临床指南 RAG 全流程。
- **资源**：论文摘要声明公开 CT-RATE、CT-CLIP、CT-CHAT；本次未下载权重或验证本地部署。
- **对项目的启示**：这是“CT 编码器 → 影像与文本对齐 → 检索与生成”的参考，不应将普通胸片模型的效果替代胸部 CT 实验。

### [3] 胸部 CT 报告的病例检索增强

**论文**：Case-matched retrieval improves textual alignment of LLM-generated radiology impressions.\
**发表**：PLOS ONE，2026。\
**链接**：https://doi.org/10.1371/journal.pone.0354688\
**全文**：https://pmc.ncbi.nlm.nih.gov/articles/PMC13426976/\
**核对层级**：摘要及全文。

- **输入**：CT 肺动脉造影（CTPA）报告中的 **findings 文字**，并非直接输入 CT 影像。
- **RAG 方法**：对新的 findings 做向量检索，取 top-k 相似的历史 findings—impression 配对作为示例，生成 impression。
- **数据**：11,998 份报告，其中 11,399 份用于检索库，599 份用于测试。
- **结果**：动态病例检索比零样本和固定少样本提示获得更好的 ROUGE、BERTScore 等文本指标。
- **限制**：研究是 CTPA，不能直接代表当前胸部 CT 的全部检查场景；指标反映文本对齐程度，不是影像病灶识别准确率。全文按报告划分数据，未保证同一患者只出现在一个集合中，评估时应注意患者级交叉风险。
- **对项目的启示**：非常适合参考“医生确认所见 → 检索相似报告 → 生成结论草稿”的设计；相似报告中的个体病灶事实不能复制成当前患者事实。

## 3. 心电图

### [4] ECG-R1：直接读取波形图片

**论文**：Differentiating Ischemic From Nonischemic T-Wave Inversion Using a Multimodal Vision-Language Model With Reinforcement Learning (ECG-R1): Development and Validation Study.\
**发表**：JMIR Medical Informatics，2026。\
**链接**：https://doi.org/10.2196/87227\
**全文**：https://pmc.ncbi.nlm.nih.gov/articles/PMC13281817/\
**核对层级**：摘要及全文。

- **输入**：ECG 波形图片，以及相关临床文本。
- **模型**：Qwen2-VL-2B，以 GRPO 强化学习进行任务适配。
- **任务范围**：区分缺血性与非缺血性 T 波倒置（TWI）；不能描述为全病种心电诊断模型。
- **数据与结果**：医院 A 12,917 例，医院 B 1,356 例用于外部验证。内部准确率 75.21%，外部准确率 72.93%；这些数字只适用于论文定义的 TWI 任务。
- **RAG 关系**：研究重点是视觉语言模型适配与强化学习，不是 RAG。
- **对项目的启示**：说明波形图片输入值得研究；需要保留完整导联、走纸速度、增益与校准标记，不能为排版而裁掉关键区域。

### [5] ESI：确实结合了 RAG，但在训练阶段

**论文**：ECG Semantic Integrator (ESI): A Foundation ECG Model Pretrained with LLM-Enhanced Cardiological Text.\
**年份**：2024（Europe PMC 论文记录的发表年，索引收录时间可能更晚）。\
**链接**：https://pmc.ncbi.nlm.nih.gov/articles/PMC12974696/\
**代码**：https://github.com/comp-well-org/ESI\
**核对层级**：Europe PMC 摘要；开放全文 XML 返回错误，未据此声称已核对全文。

- **输入**：原始十二导联 ECG 信号与对应文本描述，不是简单的 JPG 心电图照片。
- **RAG 方法**：Cardio Query Assistant（CQA）使用 RAG 辅助生成训练用的心电描述，形成超过 660,000 组信号—文本数据。
- **后续训练**：通过对比学习和描述生成目标学习心电表征；论文验证心律失常检测、身份识别等下游任务。
- **对项目的启示**：可以借鉴“规范知识增强训练数据”的思路，但不能把 ESI 描述为上传图片后实时检索知识并出报告的成品。未来引入原始信号时，还需要通道顺序、采样率和单位等信息；具体文件容器须按最终选择的模型确认。

### [6] 通用多模态模型的反向证据

**论文**：Comparative Diagnostic Performance of a Multimodal Large Language Model Versus a Dedicated Electrocardiogram AI in Detecting Myocardial Infarction From Electrocardiogram Images: Comparative Study.\
**发表**：JMIR AI，2025。\
**链接**：https://doi.org/10.2196/75910\
**核对层级**：摘要。

在 928 张十二导联心电记录的心肌梗死识别实验中，GPT-4o 准确率 65.95%、敏感度 36.40%，专用 ECG 工具表现更好。这是特定数据集和特定模型版本上的实验，不应外推为所有模型的固定能力；它说明“能接收图片”与“已证明能可靠解释波形”需要分开验证。

## 4. 腹部超声

### [7] AbVLM-Q：直接相关，适合作为上传质控参考

**论文**：AbVLM-Q: intelligent quality assessment for abdominal ultrasound standard planes via vision-language modeling.\
**发表**：BMC Medical Imaging，2025。\
**链接**：https://doi.org/10.1186/s12880-025-01885-w\
**全文**：https://pmc.ncbi.nlm.nih.gov/articles/PMC12374393/\
**核对层级**：摘要及全文。

- **输入**：腹部超声静态图像，涵盖 11 类标准切面。
- **数据与方法**：7,766 张多中心图像，主要使用 Qwen2-VL-2B，采用 LoRA 微调、分层提示和临床评分规则。
- **任务**：关键结构识别、标准切面分类、切面图像质量评分。
- **结果**：论文报告切面分类 label accuracy 98.96%。不能将此改写为腹部疾病诊断准确率 98.96%。
- **RAG 关系**：临床规则与提示不等同于运行时检索；本文不是直接的 RAG 疾病诊断系统。
- **对项目的启示**：适合设计“识别器官／切面 → 判断资料是否足够 → 提示补传”的工作流。影像质量和器官覆盖应先于完整报告生成。

### [8] 胆囊息肉：比较图像与结构化文字输入

**论文**：Evaluating Multiple Input Strategies of Large Language Models for Gallbladder Polyps on Ultrasound: Comparative Study.\
**发表**：JMIR Medical Informatics，2025。\
**链接**：https://doi.org/10.2196/71178\
**全文**：https://pmc.ncbi.nlm.nih.gov/articles/PMC12777648/\
**核对层级**：摘要及全文。

- **输入**：处理后的 JPEG 灰阶／彩色多普勒超声图；另比较超声特征文字、评分模型文字。
- **模型与数据**：GPT-4o、Claude 3.5 Sonnet；初始分析队列 223 人，另外 100 人用于测试；目标为 ≥1 cm 胆囊息肉的鉴别。
- **结论**：研究认为基于评分系统的文字输入策略更合适，纯图像识别仍需提升。
- **限制**：仅涵盖特定病灶。正文中的后续测试集来自同一医院不同时段，即使摘要称 external test set，也不能据此称为跨医院验证。
- **RAG 关系**：这是输入策略与评分规则研究，不是动态知识检索实验。
- **对项目的启示**：腹部超声可以结合图片和医生确认的尺寸、回声、部位等结构化所见，再由知识检索与语言模型辅助组织报告。

## 5. 可复用的 RAG 研究

### [9] RadioRAG：知识检索与问答

**论文**：RadioRAG: Online Retrieval-Augmented Generation for Radiology Question Answering.\
**发表**：Radiology: Artificial Intelligence，2025。\
**链接**：https://doi.org/10.1148/ryai.240476\
**核对层级**：摘要；全文 XML 接口未提供内容。

- **输入／检索**：放射学问题，动态检索 Radiopaedia 的相关知识。
- **实验**：80 道 RSNA 问题及另 24 道专家问题；部分模型准确率改善。例如 GPT-3.5-turbo 在 80 题集上由 66% 提升至 74%。
- **边界**：这是问答能力的验证，没有证明对四项检查的原始影像识别性能。知识检索效果也因模型而异。
- **项目用途**：对“所见的解释、鉴别要点、规范术语、建议依据”提供可追溯的知识来源。

### [10] 放射学 RAG 综述：用于判断证据缺口

**论文**：Retrieval-Augmented Generation in Radiology: A Scoping Review of Architectures, Imaging Applications, and Directions for Equitable Deployment.\
**发表**：Journal of Imaging Informatics in Medicine，2026。\
**链接**：https://doi.org/10.1007/s10278-026-02150-4\
**核对层级**：摘要。

综述纳入 45 项研究，主要任务为报告生成和问答，研究明显偏向胸片／X 线；CT、超声与神经放射学相关研究较少。大量评价依赖文本相似度和自动指标，专家验证及部署评估不足。这个结论支持将本项目的研究目标收敛到四种明确任务，分别评价识别、检索和报告质量。

## 6. 对当前项目输入与架构的建议

以下为结合论文与现有实现提出的工程建议，不是上述论文共同验证过的统一系统。

| 项目 | 现有 JPG／PNG／WebP／PDF 输入可做的研究原型 | 如需进一步贴近原始检查数据 |
|---|---|---|
| 头颅 CT | 多切片图像辅助描述，记录切片顺序和医生确认所见 | DICOM 序列导入、窗设置、空间信息与模型采样预处理 |
| 胸部 CT | 关键切片描述及报告文字辅助生成，标明资料覆盖范围 | 三维 CT 体数据和符合 CT 专用编码器要求的输入管线 |
| 心电图 | 完整十二导联波形图片，附采集参数及临床上下文 | 原始数字信号、通道顺序、采样率、单位与校准信息 |
| 腹部超声 | 按器官／切面组织静态图，结合测量值和医生所见 | 同次检查多切面／动态图像管理，以及相应模型与验证集 |

PDF 需区分文字报告与扫描影像：前者提取文字，后者渲染页面再做图像处理。将 PDF 保存到对象存储，并不自动完成其中内容的读取。RAG 的文档向量索引也不会自动变成医学影像编码器。

```mermaid
flowchart LR
    A[四项检查的图片、序列或信号] --> B[按检查类型预处理与质量检查]
    B --> C[对应视觉／信号模型提取所见]
    C --> D[医生核对所见]
    D --> E[检索规范、术语与匹配病例]
    E --> F[语言模型生成带来源的报告草稿]
    F --> G[医生编辑与确认]
```

建议先做 **医生确认所见 + RAG 报告辅助** 的可评估闭环；随后分别验证心电图图片、腹部超声静态图与 CT 多切片的视觉识别能力。

评价至少拆成三组：

- **识别层**：关键阳性／阴性所见、部位与侧别、测量值、遗漏率；CT 额外评估输入切片覆盖。
- **检索层**：检索到的规范是否适用、出处是否匹配、版本是否正确、相似病例是否误导。
- **报告层**：是否只陈述当前资料支持的事实、是否出现编造、是否与医生确认所见一致，避免仅以 BLEU／ROUGE 判定成功。

## 7. 检索记录与限制

- 首选 Firecrawl，但本地 CLI 未认证；本次实际使用 Europe PMC 公开检索接口、PubMed 索引信息及开放全文 XML。
- 关键词包含 brain/head CT、chest CT、ECG/electrocardiogram、abdominal/liver/gallbladder ultrasound，与 vision-language、large language model、retrieval-augmented generation 的组合；另以 BrainGPT、CT-CHAT 等精确名称补充检索。
- 主要检索时间范围为 2020-01-01 至 2026-09-20；精确名称检索逐项确认发表年。
- 所有量化结果仅对应各论文实验，不能跨任务比较为统一的“模型准确率排行榜”。
- 已区分正式发表、预印本、摘要核对及全文核对。没有把胸片、乳腺超声、心脏超声的效果作为当前胸部 CT／腹部超声的直接证据。
- 本次没有下载或运行模型，没有修改业务代码，也没有验证在线 AI 服务能否读取当前附件。

复查输入：四项实际检查范围、上述关键词、检索截止日期；优先重新核对新预印本的发表状态、模型权重可用性和数据许可。
