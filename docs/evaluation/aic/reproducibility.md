# 复现说明

1. 使用仓库锁定的 Node.js、Python 和 Java 版本，复制 `docs/evaluation/aic/case-manifest.json`，填入经脱敏和版本冻结的标签文件。
2. 运行 `node scripts/evaluate-aic-platform.mjs --input <脱敏运行数据> --output artifacts/aic-evaluation/platform-report.json`。
3. 运行影像评测前执行 `freeze_evaluation.py`，明确患者级分区和 `training_overlap`；只有同时提供 `--training-overlap-evidence <json>`（包含 `source`、`reviewedBy`、`checkedAt`、`statement`）时，才允许写入 `CONFIRMED_ABSENT`。再运行 `validate_review_labels.py` 与各基线/消融评测器。
4. 排序运行导出必须保留 image、BGE、size、RRF 和结构化 v4 的候选分数；固定视野、去尺寸、去文本重排和去来源门控等消融通过每个查询的 `ablationRanks` 导出，评测器不从未版本化的本地状态重建排名。
5. 运行产物只保存结构化指标、版本和 SHA-256，不保存患者原文、原始影像、Prompt 或完整模型响应。
6. 竞赛材料必须同时提交失败案例、`REVIEW_REQUIRED` 案例、数据许可、模型权重来源和局限性。

提交前运行 `node scripts/create-aic-checksums.mjs`，生成 `artifacts/aic-evaluation/checksums.json`，记录评测脚本、算法实现和 AIC 文档的 SHA-256。真实病例、原始影像和患者标签不应放入该清单；数据集和模型权重的摘要应由各自的冻结脚本另行生成。
