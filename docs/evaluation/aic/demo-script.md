# 5 分钟竞赛演示脚本

1. **30 秒**：展示架构图，明确平台是应用载体，主算法是声明级证据绑定、风险门控和人工确认闭环。
2. **60 秒**：输入带红旗症状的分诊场景，演示规则优先、急诊提示、声明来源和 `READY_FOR_REVIEW`；同时显示真实模型/规则降级标记。
3. **60 秒**：演示检验或处方缺少知识库依据时进入 `REVIEW_REQUIRED`，展开单条声明查看来源版本、支持状态和阻断原因，未确认不能提交。
4. **60 秒**：切换四组技术门控（`none`、`source_validity`、`source_version`、`claim_level`）。只展示同一批合成证据上的阻断数和模型调用次数 `8 / 5 / 3 / 2`。误放行率、误阻断率和患者级 95% CI 保持 `UNSCORABLE`，不把技术消融说成临床安全增益。
5. **50 秒**：说明真实脱敏病例仍待授权和冻结。可以展示授权、撤回和媒体复核的产品入口；没有授权记录时不展示患者时间线，学生端只看到脱敏教学内容。
6. **40 秒**：打开胸部 CT 工作区，说明当前双接口：检测走研究 GPU，标记 `researchOnly` 和 `UNSCORABLE`；检索为 `REMOTE_RETRIEVAL_DISABLED`，按钮不可用，不回退到 CPU 演示索引。FOV、CT-DINO 和 learned fusion 仍是隔离研究候选。
7. **40 秒**：分别打开两份 AI 相关性标签。`ai-relevance-labels.json` 是冻结 test×gallery 队列；`project-lesion-ai-relevance-labels.json` 是项目病灶对。两者都是 `AI_SIMULATED`，不是同一批配对。再运行一键评测，展示固定分母和仍为 `UNSCORABLE` 的临床项。结尾注明“研究、教学和辅助决策用途，不替代医生诊断”。
