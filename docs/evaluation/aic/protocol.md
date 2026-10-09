# AIC 竞赛版评测协议

项目主线是“证据约束与人工确认驱动的多模态医疗 AI 协作平台”。平台功能是应用载体，算法贡献是多源证据绑定、规则与模型协同风险门控、影像多通道检索与加权 RRF，以及人工确认和可追溯反馈闭环。

## 评测原则

- 先按患者级别划分 gallery/development/test，再冻结索引、模型和规则版本。
- 没有可靠临床标签的结果只记为技术试算，不计算 Recall、准确率或医学有效性。
- 每个结论绑定来源类型、来源 ID、审核状态和版本；无来源、来源冲突、引用失效或知识库未覆盖进入 `REVIEW_REQUIRED`，非法来源进入 `BLOCKED`。
- 医生确认前不写入正式病历、处方或检查报告。学生端只收到已授权的脱敏内容。

## 平台指标

`evaluate-aic-platform.mjs` 读取脱敏的结构化输入，输出红旗敏感度/误报率、急诊建议准确性、分诊 Top-1/Top-3、检验异常发现一致性、无依据结论率、引用有效率、处方知识覆盖说明准确率、人工确认前阻断率、耗时、失败率和降级率。临床指标只接受 `labelStatus=LABELED`、双人标注审计完成、训练重叠校验为零，且每行包含病例 ID、患者级 subject、来源、理由、标签版本和 `LABELED` 状态；指标分母固定为输入队列的 eligible 行，显式排除必须带原因并单独计数。比例指标附 Wilson 95% 置信区间，患者级指标和延迟附患者 cluster bootstrap 95% 区间。字段缺失、训练重叠未核验或标签不完整时输出 `UNSCORABLE`，不以零代替。

证据门控固定提供四组冻结的配对运行：`none`、`source_validity`、`source_version`、`claim_level`。四组必须覆盖完全相同的患者集合，报告 false release、false block 和 model call ratio；缺少任一组或患者集合不一致时只输出 `UNSCORABLE`，不能从本地服务状态重建或补齐运行。

## 影像指标

统一比较 image-only、size-only、BGE-only、加权 RRF 和固定视野；报告 Recall@1/3/5、nDCG@1/3/5、MRR、P@5、MAP、FROC/CPM、FP/scan 和 95% 置信区间。至少做三组消融：固定视野、尺寸通道、文本重排/来源门控。LUNA 单折和代理相关性只能作为技术参照，不能写成 SOTA 或临床效果。
