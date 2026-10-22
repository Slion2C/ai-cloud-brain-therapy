# 临床指标补充

## 计算范围

平台评测新增 22 项指标。它们比较独立参考标签和真实模型预测，不能把来源标签、数据审计通过或 CPU 演示输出当作模型成绩。

| 领域 | 新增指标 | 参考标签 / 预测字段 |
|---|---|---|
| ESI 分诊 | 完全一致率、平均绝对误差、二次加权 kappa、低估率、高估率、严重低估率、高危敏感度 | `expectedEsi` / `actualEsi` |
| 红旗 | 特异度、精确率、F1 | `expectedRedFlag` / `actualRedFlag` |
| 急诊建议 | 敏感度、特异度 | `expectedEmergencyDecision` / `actualEmergencyDecision` |
| 检验危急值 | 敏感度、特异度、精确率、F1、漏报率 | `expectedCritical` / `actualCritical` |
| 用药风险 | 敏感度、特异度、精确率、F1、漏报率 | `expectedUnsafe` / `actualUnsafe` |

ESI 只接受数值整数 1–5，1 最紧急。`actualEsi > expectedEsi` 为低估，差值至少 2 为严重低估；高危敏感度比较参考 ESI≤2 的病例是否也预测为≤2。这是 ESI 高危识别指标，不能代替红旗敏感度。二次加权 kappa 使用固定 5×5 矩阵和权重 `(i-j)²/16`；期望分歧为零时不可评分。

二分类报告 TP、FP、TN、FN。敏感度为 `TP/(TP+FN)`，特异度为 `TN/(TN+FP)`，精确率为 `TP/(TP+FP)`，F1 为 `2TP/(2TP+FP+FN)`，漏报率为 `FN/(TP+FN)`。分母为零时输出 `UNSCORABLE`，不以零代替。危急值不能从“异常”自动推导，用药不安全也不能从“知识未覆盖”自动推导；参考标签应包含经复核的阈值、单位、适用条件或风险规则。

## 固定分母与放行条件

先固定患者级测试队列，再关联预测；预测失败、缺失或字段无效时保留病例。任一有效测试病例缺少该项必要字段，整项指标不可评分。参考标签完整而预测缺失时，敏感度/漏报率的参考阳性分母仍保留；参考标签不完整时该分母为 `null`。显式排除必须保留原因和计数，不能因为预测失败而排除病例。

新增指标输出测试队列分母、可用配对数量、字段完整性、统计分母和聚合混淆矩阵。置信区间按患者聚类 bootstrap 1,000 次，固定随机种子；同一患者的多个病例一起抽样。统计分母为零时不产生该次估计，并在 `validSamples` / `undefinedSamples` 中单独计数；置信区间不代表临床有效性已经成立。

新增指标除原有标签、双人复核、重复标注、患者划分和训练重叠审计外，还要求输入 `clinicalEvaluation`：

```json
{
  "predictionMode": "REAL_MODEL",
  "reviewMode": "HUMAN_REVIEWED",
  "dataAccessStatus": "VERIFIED",
  "modelRevision": "<已登记的模型 revision>",
  "frozenTestSetSha256": "<已冻结测试清单的 64 位 SHA-256>"
}
```

这些声明必须有私有审计证据支撑，填写字段不等于完成核验。缺失新声明阻断新增指标；显式未验证声明、模拟复核和 CPU 演示阻断所有临床指标及临床门控消融。失败预测即使残留 `actual*` 值也不能评分。扩展契约见 [clinical-metrics-input.schema.json](clinical-metrics-input.schema.json)；原临床标注 v2 和既有输出字段保持兼容。

`dataAccessStatus` 可用 `VERIFIED` 表示外部数据源的使用授权已核验，或用 `PROJECT_OWNED` 表示项目自有评测数据，无需外部数据源授权。这两种状态都可通过数据访问检查；`NOT_VERIFIED` 和 `REJECTED` 继续阻断评分。项目自有数据仍需完成真实模型预测、真人复核、患者级冻结划分、重复标注和训练重叠审计，不能把第三方下载数据改标为自有数据以跳过授权。显式演示、模拟复核、未通过的审计或 `clinicalScorable:false` 仍然阻断，报告的 `clinicalUse:false` 和临床发布闸门保持不变。

## 当前数据能支持什么

| 来源 | 已确认的参考内容 | 当前不能证明的内容 |
|---|---|---|
| MIETIC 1.0.0 | 发布者说明 50 例专家验证样本；本地审计 50 个不同 subject，RETAIN 36 / REMOVE 14 | 本项目复核、冻结测试集、模型训练独立性和真实预测 |
| VinDr-CXR 1.0.0 | 发布者放射科人工标注；已选 50 张胸片，25 异常 / 25 无发现，75 条标注 | 患者级隔离、CT 检索相关性、模型真实预测 |
| MIMIC-IV-ED 2.2 | 发布者说明临床人员分诊时记录 acuity | 新红旗标签、危急值/处方风险标签；出院诊断不能进入分诊模型输入 |

来源标签可以作为后续参考，但不是本项目新增的真人双人审核。MIETIC 的 AGREE/DISAGREE/UNCERTAIN 是评审意见，不是 ESI 预测；36 条 RETAIN 不能无说明地替代原始 50 例分母。授权及官方字节校验仍待完成，详见 [来源确认](imported-source-verification.md)。当前 MONAI 测试队列存在已证实的训练/验证重叠，托管模型训练成员证明仍缺失。

当前 [platform-report.json](../../../artifacts/aic-evaluation/platform-report.json) 保持 `UNSCORABLE`。可复现输入 [platform-evaluation-pending.json](platform-evaluation-pending.json) 没有任何模拟患者或预测；它只记录已确认的阻断状态。

## 复现

```bash
node --test scripts/tests/aic-clinical-metrics.test.mjs
node scripts/evaluate-aic-platform.mjs \
  --input docs/evaluation/aic/platform-evaluation-pending.json \
  --output artifacts/aic-evaluation/platform-report.json
bash scripts/ci/aic-p0.sh
```

单元测试使用合成数据验证公式和拒绝条件，不能作为临床实验结果。真实评测输入应保存在私有证据目录，提交时仅保留聚合报告、版本和哈希。

## VM 离线复现

本次工具快照位于 `/data/aic-tools/clinical-metrics-20261012-v1`，聚合复现报告和部署收据位于 `/data/aic-evidence/clinical-metrics-20261012-v1`。该快照只含代码、文档、空队列和聚合报告，不包含源病例行。运行不调用模型，也不需要读取数据集。

VM 的专用 Node 运行时为 `v22.23.3`，官方 Linux x64 压缩包 SHA-256 为 `df450af89261115ef9f9e3830c3eeb2cc9213b63c720b1af623cb5dcbe2e02de`；校验收据保存在 `/data/aic-tools/node-runtime/runtime-receipt.json`。它独立于业务容器。

```bash
AIC_NODE=/data/aic-tools/node-runtime/node-v22.23.3-linux-x64/bin/node
cd /data/aic-tools/clinical-metrics-20261012-v1
"$AIC_NODE" --test scripts/tests/evaluate-aic-platform.test.mjs \
  scripts/tests/aic-clinical-metrics.test.mjs \
  scripts/tests/validate-aic-schemas.test.mjs
"$AIC_NODE" scripts/validate-aic-schemas.mjs
"$AIC_NODE" scripts/evaluate-aic-platform.mjs \
  --input docs/evaluation/aic/platform-evaluation-pending.json \
  --output /data/aic-evidence/clinical-metrics-20261012-v1/reproduced-platform-report.json
```

报告生成时间可以不同；除 `generatedAt` 外的全部结构和数值应相同。部署收据记录快照文件摘要和复现一致性。
