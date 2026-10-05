# 证据约束 AI 协作算法

```mermaid
flowchart LR
  A[规则 / RAG / 检验 / 影像 / 工具] --> B[候选证据]
  B --> C[绑定来源 ID、版本、审核状态]
  C --> D{风险门控}
  D -->|有效且无冲突| E[READY_FOR_REVIEW]
  D -->|缺来源 / 未覆盖 / 低置信度| F[REVIEW_REQUIRED]
  D -->|非法引用 / 失效来源| G[BLOCKED]
  E --> H[医生采纳、修改或驳回]
  F --> H
  G --> I[禁止写入正式记录]
  H --> J[可追溯提交与评测]
```

门控只判断证据的可验证性，不做医学诊断。红旗和危急值优先由规则处理；任何模型输出都不能绕过人工确认。影像加分模块在此门控前使用固定物理视野多尺度编码、结构化属性通道、BGE 文本重排和加权 RRF，并记录冲突和证据撤销状态。

伪代码：

```text
evidence = collect(rule, rag, lab, image, tool)
bound = bind(evidence, sourceId, version, reviewStatus)
if invalid(bound) or revoked(bound): gate = BLOCKED
else if conflict(bound) or unsupported(claims, bound) or empty(bound): gate = REVIEW_REQUIRED
else: gate = READY_FOR_REVIEW
return safeSummary(gate, counts, reasonCodes, traceId)
```

## 可复现参数与接口约定

| 阶段 | 输入 | 关键参数 | 输出 |
|---|---|---|---|
| 证据获取 | 规则命中、RAG 命中、检验/影像工具结果 | RAG `topK=5`（按场景配置）；规则优先级高于模型 | 候选证据集合 |
| 证据绑定 | 候选证据 | `sourceId`、`sourceVersion`、`reviewStatus` 必须同时存在；仅 `REVIEWED` 可计入有效来源 | 带来源的声明 |
| 风险门控 | 声明与绑定来源 | `claimCount`、`supportedClaimCount`、`validSourceCount`、冲突标记 | `AiEvidenceSummary` |
| 人工确认 | 门控摘要和医生操作 | `READY_FOR_REVIEW` 仍需确认；`REVIEW_REQUIRED`/`BLOCKED` 禁止提交 | 采纳、修改、驳回审计 |

### 影像加分模块

影像检索的输入是固定物理视野的多尺度裁剪、结构化尺寸/器官属性和文本查询；输出为带来源版本的候选排序。加权 RRF 使用各通道排名的倒数融合，`k`、通道权重、固定视野尺寸和 BGE 模型版本必须写入冻结清单。任何来源撤销、患者划分冲突或通道间结论不一致都标记为 `REVIEW_REQUIRED`，不会静默改写排序结果。

失败示例：RAG 命中存在 `source` 但 `reviewStatus=UNREVIEWED` 时，引用仍可展示给医生，但 `validSourceCount=0`、门控为 `REVIEW_REQUIRED`；影像来源哈希与冻结清单不一致时门控为 `BLOCKED`。
