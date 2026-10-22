# 复现说明

1. 使用仓库锁定的 Node.js、Python 和 Java 版本，复制 `docs/evaluation/aic/case-manifest.json`，填入经脱敏和版本冻结的标签文件。
2. 运行 `node scripts/evaluate-aic-platform.mjs --input <脱敏运行数据> --output artifacts/aic-evaluation/platform-report.json`。
3. 运行影像评测前执行 `freeze_evaluation.py`，明确患者级分区和 `training_overlap`；只有同时提供 `--training-overlap-evidence <json>`（包含 `source`、`reviewedBy`、`checkedAt`、`statement`）时，才允许写入 `CONFIRMED_ABSENT`。再运行 `validate_review_labels.py` 与各基线/消融评测器。
4. 排序运行导出必须保留 image、BGE、size、RRF 和结构化 v4 的候选分数；固定视野、去尺寸、去文本重排和去来源门控等消融通过每个查询的 `ablationRanks` 导出，评测器不从未版本化的本地状态重建排名。
5. 平台评测运行必须携带 `trainingOverlap.status=VALIDATED`、`overlapCount=0` 和双人标注审计。门控消融固定为 `none`、`source_validity`、`source_version`、`claim_level` 四组，并使用同一患者集合。评测器按患者 cluster 做 bootstrap 95% 区间；缺任一组、患者集合不一致或重叠未核验时输出 `UNSCORABLE`。
6. 运行产物只保存结构化指标、版本和 SHA-256，不保存患者原文、原始影像、Prompt 或完整模型响应。
7. 竞赛材料必须同时提交失败案例、`REVIEW_REQUIRED` 案例、数据许可、模型权重来源和局限性。

新增临床指标使用 [扩展输入契约](clinical-metrics-input.schema.json)。真实运行必须有 `clinicalEvaluation` 来源声明和对应的私有审计证据；将演示结果填成 `REAL_MODEL` 不构成验证。当前阻断报告可用下列空队列复现，不加入模拟患者或伪造预测：

```bash
node scripts/evaluate-aic-platform.mjs \
  --input docs/evaluation/aic/platform-evaluation-pending.json \
  --output artifacts/aic-evaluation/platform-report.json
```

新增公式和拒绝条件的回归测试为 `node --test scripts/tests/aic-clinical-metrics.test.mjs`，测试用例均为合成单元数据。置信区间同时记录请求次数、有效次数和统计分母为零的次数。

提交前运行 `node scripts/create-aic-checksums.mjs`，生成 `artifacts/aic-evaluation/checksums.json`，记录评测脚本、算法实现和 AIC 文档的 SHA-256。真实病例、原始影像和患者标签不应放入该清单；数据集和模型权重的摘要应由各自的冻结脚本另行生成。

## CI 门禁

流水线在使用任何评测数据前运行 `node scripts/verify-aic-p0.mjs`。该门禁只读取公开 schema、病例清单、Git 跟踪的源码和 `deploy/.env.aic-evaluation.example`，检查患者级划分、追溯字段、空模板的 `UNSCORABLE` 约束、内部服务鉴权开关和疑似密钥；真实密钥必须由流水线受保护变量注入，不能写入仓库。

门禁通过后再执行后端 Maven 测试、四个前端包的 Vitest/type-check/build、影像 Python pytest、患者泄漏审计和校验清单生成。没有临床标签时门禁只发出 `UNSCORABLE` 警告，不允许用模拟标签或删除缺失行来通过统计检查。
