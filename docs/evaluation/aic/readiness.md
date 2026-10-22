# AIC 评测准备报告

`aic-source-access-v1` 和 `aic-task-compatibility-v1` 是评测开始前的两个声明登记表。登记表不包含患者记录，也不能把公开数据发布方的标签变成本项目的真人双人复核。

当前示例保持 PhysioNet 资质、培训和 DUA 为 `PENDING`，因此不会读取数据文件。外部来源只有取得授权并完成官方文件哈希核验后，才可以为明确选择的来源传入 `--verify-source` 和私有 `--source-root`。项目自有、已脱敏且由项目方控制的评测数据可在临床评测输入中声明 `dataAccessStatus=PROJECT_OWNED`，不需要外部来源授权；该声明不能替代双人临床复核、患者级冻结测试集或训练成员/无重叠证明，也不能把第三方数据改标为项目自有数据。脚本会先完成外部授权，再访问列出的文件；不会枚举或读取其他路径。

```bash
python scripts/prepare_aic_readiness.py \
  --source-access-registry docs/evaluation/aic/source-access-registry.example.json \
  --task-inputs docs/evaluation/aic/task-compatibility-input.example.json \
  --output artifacts/aic-evaluation/readiness-report.json
```

如果所有来源仍为 `PENDING`，报告状态为 `PREPARATION_BLOCKED`。即使来源已授权，任务语义匹配也只会得到 `READY_FOR_LABEL_REVIEW`；`clinicalMetricsEligible` 仍为 `false`，直到患者级冻结测试集、项目双人审核、真实模型预测和训练重叠证明全部完成。

当前产品字段不能替代不同任务的参考标签：分诊 `acuity` 不能当作 ESI，检验异常不能当作危急值，知识覆盖不能当作用药不安全，VinDr 胸片标签不能当作 CT 病灶相关性。缺少这些字段时必须保持 `UNSCORABLE`。

冻结队列完成后，现有产品或远程模型的结构化输出通过离线适配器接入，不在适配器内调用模型：

```bash
python scripts/adapt_aic_predictions.py \
  --cohort <private-cohort.json> \
  --predictions <private-predictions.json> \
  --private-output <private-canonical-predictions.json> \
  --report artifacts/aic-evaluation/prediction-adapter-report.json
```

适配器保留缺失和失败病例的固定分母，只接受明确的 `actual*` 字段；`LOCAL_CPU_DEMO`、`AI_SIMULATED`、未知训练重叠或未完成标签不会被升级为临床成绩。
