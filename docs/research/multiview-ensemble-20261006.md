# 原 MedImageInsight 双视野检索优化实验

实验日期：2026-10-06。

本实验使用远程原程序和原 MedImageInsight 编码器，不接入 RAD-DINO，不修改线上服务、模型权重或活动 FAISS 索引。

## 目的

验证固定物理视野裁剪能否在保持原病灶级 RAG 主线的情况下改善检索：

```text
原 v2 ROI crop + 原 MedImageInsight
固定 FOV 32/64 mm crop + 原 MedImageInsight
```

两套 1024 维向量在同一 2,549 个病灶清单上逐行对齐。患者划分、查询、患者排除规则和原 v2 图像 Top-50 候选池保持不变。

## 比较方法

对冻结向量测试以下研究方法：

1. 原 v2 向量；
2. 向量级混合：`normalize((1-a) * v2 + a * FOV)`；
3. 相似度级晚融合：`(1-a) * sim(v2) + a * sim(FOV)`。

`a` 只在 development 集从 `0, 0.25, 0.5, 0.75, 1` 中选择。test 集只执行一次正式比较。候选仍限制在原 v2 图像 Top-50，未审核/中性 SR 记录不作为负例。

## 远程运行结果

development 选择的配置：

```text
mode = vector
a = 0.5
```

锁定 test 的技术代理结果：

| 指标 | 原 v2 | 选定双视野混合 | 差值 |
|---|---:|---:|---:|
| pool F1@5 | 0.2538 | 0.2574 | +0.0036 |
| pool F2@5 | 0.1864 | 0.1879 | +0.0015 |
| pool P@5 | 0.7212 | 0.7394 | +0.0182 |
| 全 gallery P@5 | 0.7212 | 0.7333 | +0.0121 |
| 直径相近子集 P@5 | 0.7394 | 0.7333 | -0.0061 |

配对 bootstrap 95% CI：

- F1@5 差值：`[-0.0197, 0.0260]`
- F2@5 差值：`[-0.0172, 0.0195]`
- pool P@5 差值：`[-0.0303, 0.0667]`
- 全 gallery P@5 差值：`[-0.0424, 0.0608]`
- 直径相近子集 P@5 差值：`[-0.0667, 0.0545]`

## 结论

双视野混合在本次技术代理 test 上方向为正，但区间跨 0，且直径控制子集略有下降。因此当前证据支持：

- 固定 FOV 是值得保留的研究分支；
- 原 MedImageInsight + FOV 晚融合可以作为候选研究快照；
- 尚不能声称显著优于原方案，也不能据此上线或声称临床检索性能；
- 下一步优先增加独立病灶相关性盲评，而不是继续在同一 SR 代理上搜索更多权重。

RAD-DINO 仍只作为胸片 image-only 编码器的独立研究对照。它不能直接替代当前 CT 编码器，本实验没有使用或下载其权重到远程运行环境。

## 产物

- 评估入口：[evaluate_multiview_embedding_ensemble.py](../../services/lesion-imaging/scripts/evaluate_multiview_embedding_ensemble.py)
- 远程实验目录：`/root/autodl-tmp/cloudbrain-lesion/data/research-multiview-20261006-score/`
- 远程报告：`report.json`
- 远程运行日志：`run.log`

以上产物属于 research-only，不能替换线上 `current` 指针。
