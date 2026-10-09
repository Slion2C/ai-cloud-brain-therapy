# AIC 临床标注协议（v2）

本协议用于可复现的初步安全验证。标签只保存脱敏结构化内容；患者原文、原始影像、Prompt、完整模型响应和业务 ID 不进入评测包。

## 最低样本和角色

- 分诊：20 个病例，至少 10 个红旗、10 个非红旗；两名临床标注者，分歧由第三人仲裁。
- 检验：10 个病例，覆盖危急值、异常和正常；两名检验/临床标注者。
- 处方：10 个病例，覆盖过敏、相互作用、禁忌和正常；药师与临床审核者共同标注。
- 影像：300 对病灶相关性候选，至少 30 对重复标注；两名影像专业标注者，分歧由第三人仲裁。

## 必填追踪字段

每条原始标注必须含 annotationId、caseId、subjectId、source、reason、labelVersion、status、annotatedAt（带时区）和 split。数据包还必须提供 annotationAudit（至少两名独立标注者、第三人仲裁）以及 trainingOverlap（status=VALIDATED、overlapCount=0、检查时间和方法）。subjectId 必须是脱敏伪名，且同一 split 只允许一次原始病例。split 之间不得共享患者、序列、切片、派生 ROI 或报告。

状态只允许 LABELED、PENDING、DISPUTED。PENDING 和 DISPUTED 不进入任何医学指标分母，也不得通过删除缺字段行改变分母。只有冻结的 test split 进入临床指标；train/development 仍在审计中保留。报告同时列出输入队列、test eligible cohort 和具体统计分母。

## 重复标注

重复标注写入 repeatAnnotations，必须带新的 annotationId、repeatOf、caseId、subjectId、reason、repeatReason、labelVersion、annotatedAt 和 split。repeatOf 必须引用同一病例的原始标注，时间至少间隔 7 天。重复标签不能作为新的独立患者样本。

## 操作规则

1. 先冻结病例清单、患者级划分、模型/规则/索引版本，再开始标注。
2. 标注者只查看脱敏病例和规定的输入，不查看模型内部证据追踪。
3. 无法判断时写 PENDING 并说明缺少资料，不猜测或填负例。
4. 运行 services/lesion-imaging/scripts/validate_review_labels.py；校验失败或标签未完成时保持 UNSCORABLE。
5. 评测报告只保留聚合计数、固定分母、置信区间和脱敏失败原因。

## 报告口径

单专家重复一致性只能作为初步验证，不能称为观察者间一致性或专家共识。没有完整重复标注、患者级划分证明或数据许可核验时，对应医学指标必须标记为 UNSCORABLE。
