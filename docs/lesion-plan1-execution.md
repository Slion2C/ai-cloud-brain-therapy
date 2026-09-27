# 病灶级 RAG 最终方案执行记录

更新日期：2026-09-26。以用户提供的“方案一最终版”为目标架构。
当前实施范围是胸部 CT 肺结节。患者端以影像和确认后的结构化 ROI 为输入，
重排查询由结构化所见生成，无需患者提供报告文本。

## 本轮完成：融合候选与位置统计

代码：`services/lesion-imaging/lesion/algorithms.py`、`lesion/corpus.py`。
检索规则版本：`confidence-rrf-top20-v1`。

1. 每个病灶独立取得图像 Top-50，患者排除、证据撤销和分组过滤在 Top-K 之前执行。
2. 以检测置信度直接作为 RRF 权重，k=60；医生手工确认来源的 ROI 权重为 1。
   同一病灶的候选列表内，同病例只计一次融合贡献。
3. 融合后的 Top-20 病例实际用于筛选 BGE 重排候选。每个病灶仍只对自己图像
   Top-50 中的病例重排；每个病例选该病灶图像相似度最高的一条病灶记录，最多 20 条。
   保留每病灶 Top-3 的现有接口，避免跨病灶混用历史 ROI。
4. 明确提供 `sizeMm < 2` 且检测 `confidence < 0.5` 的 ROI 单列为低置信度发现，
   不贡献主检索候选或 RRF 分数。2mm、0.5 边界仍参与；未知长径不自动排除。
   `sizeMm` 必须是可追溯的毫米长径，不能用检测框尺寸或任意解析测量文字代替。
5. 重排查询包含已提供的位置、描述、测量、`sizeMm`、形态和检测置信度。
   缺失属性保持缺失。
6. 每个病灶的 Top-3 返回 `positionPrior`，位置只从所选历史记录的 `anatomy`
   提取，保留病例和证据 ID。缺失位置不补猜；分母 `caseCount` 包括位置未知病例。
   该分布表示检索到的历史病例位置，不证明当前患者定位，也不是疾病概率。

### 新增返回字段

| 字段 | 含义 |
| --- | --- |
| `retrievalVersion` | 检索策略版本，与图像预处理版本独立 |
| `fusedCandidateCaseIds` | 按 RRF 排名截取的最多 20 个病例 ID |
| `lowConfidenceFindings` | 单列的病灶 ID、毫米长径、检测置信度和排除原因 |
| `matches[].retrievalStatus` | `MATCHED`、`NO_MATCH`、`LOW_CONFIDENCE_FINDING` |
| `matches[].positionPrior` | 历史位置分布、已知位置计数及可追溯 ID |

本轮返回服务字段。医生工作站对新字段的展示、Java 持久化及报告 Prompt 消费
尚待联调；已有自由文本 `measurement` 不会自动转成 `sizeMm`。

## 验证

将本地 Python 模块、脚本和测试同步到稳定实例的独立临时目录
`/tmp/cloudbrain-plan1-check-jSL4yKmp`，使用现有 `cloudbrain-lesion` 环境运行：

```bash
PYTHONPATH=. /root/miniconda3/envs/cloudbrain-lesion/bin/python -m pytest -q
```

结果：**54 passed，4 个第三方弃用警告**。新增 6 项测试验证融合 Top-20 实际
控制重排、低置信度分流和边界、位置来源、结构化查询以及空查询/向量数量校验。
重排使用测试替身；本轮没有运行真实 BGE 或完整 LLM 报告链路。
测试在临时目录构建独立索引，没有激活研究索引或修改服务器在线服务代码。

本地和上传测试代码 SHA-256 一致：

| 文件 | SHA-256 |
| --- | --- |
| `lesion/algorithms.py` | `b1e91cdc21cf4aff0a13eeeee5222c7c1eeb228b6b6c6f188f27ba5358c17c37` |
| `lesion/corpus.py` | `fb6aee620349ef40573257db799e585c29501caa32afd86db523972b18ece02a` |
| `tests/test_retrieval.py` | `70f634ef343a22ddf8805fa4e24f162300878c73616dc02b591fba594375fb9a` |

## 后续实施顺序

| 阶段 | 当前情况 | 下一项交付 |
| --- | --- | --- |
| 检测/分割 | 既有 MONAI 3D 检测输出框；mask 为空 | 检测验证及真实分割适配，保留全部候选 |
| 多尺度编码 | 已有双尺度编码；固定 0.6/0.4，10mm 上下文 | 固定基线与按大小调整权重的离线对照，统一历史/查询预处理版本 |
| 多病灶检索 | 本轮补齐融合候选和极小病灶分流 | 真实 GPU 检索 smoke 与接口联调 |
| BGE 重排 | 已有重排；当前按 token 重叠分块 | 报告语义分块及块级出处，验证真实长文本输入 |
| 位置先验 | 本轮生成可追溯服务字段 | 工作站展示及报告输入联调 |
| 临床知识库 | LIDC 已处理 1,000 患者、2,549 结节，待审核 | 病灶级诊断/病理/随访证据清单、来源核验和医生审核 |
| 报告生成 | 完整链路需联调验收 | 当前/历史 ROI、仅作上下文的全图、Top-3 证据和低置信度发现组织；结论级引用验证 |
| 评估 | 5,000 个候选对等待相关性审核 | 医生标注后比较基线，分别报告检测、检索和报告指标 |

当前可计算指标试算与 SoTA 可比性见
[检索排序评价计划](lesion-sota-comparison.md)，机器可读结果位于
`services/lesion-imaging/artifacts/lesion-corpus/available-metrics-v1.json`。

现有千例实验使用原先策略和固定预处理；本轮检索代码更新不改写其结果。
详见 [千例扩库验收](lesion-lidc-1000-expansion.md)。LIDC 的放射科读者评分
保留为 `RADIOLOGIST_RATING`，临床决策知识库还需真实诊断、病理、随访或结构化分级。
位置统计和相似病例均不能直接转为当前患者诊断；指南建议需单独核对真实出处与适用条件。
