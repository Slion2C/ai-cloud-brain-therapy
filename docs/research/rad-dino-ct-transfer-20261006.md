# RAD-DINO 到 CT 病灶检索的研究对照

实验日期：2026-10-06。

本实验保留原 MedImageInsight、原患者级划分、原查询集和原线上索引，仅在独立 research 目录中使用官方 `microsoft/rad-dino` 权重做 image-only 编码对照。

## 实验协议

- RAD-DINO revision：`110cbc18d5133582e320b43d53bf5c44e410c936`
- 权重 SHA-256：`dbfb9f54459c38773505de64a6ab7807bdcb392610fe1e697166342e43fb91ae`
- 模型：ViT-B/14、768 维、518 输入
- 公开权重预训练模态：2D 胸部 X 光；模型卡称约 882,775 张公开胸片、选取 35,000 step。**这与论文主实验所述约 838,000 张/60,000 step 的 checkpoint 不同**，不能把本次结果直接归于论文主表的权重。
- 本实验输入：固定物理视野的轴位 CT ROI，32 mm tight 与 64 mm context
- 编码规模：1,764 gallery 病灶 + 100 个固定查询，共 1,864 个病灶
- 查询患者全部排除出 gallery；原 v2 图像 Top-50 用作共同候选池
- 只在 development 集选择 context 权重；test 只执行一次
- LIDC 源 SR 高/低疑似标签仅为技术代理，不是病理或临床相关性标签

## 结果

development 选择：

```text
RAD-DINO tight/context 权重 = 0.5 / 0.5
```

锁定 test：

| 指标 | 原 MedImageInsight | RAD-DINO | 差值 |
|---|---:|---:|---:|
| 固定池 F1@5 | 0.2538 | 0.2542 | +0.0004 |
| 固定池 F2@5 | 0.1864 | 0.1861 | -0.0003 |
| 固定池 P@5 | 0.7212 | 0.7273 | +0.0061 |
| 全 gallery P@5 | 0.7212 | 0.6606 | -0.0606 |
| 直径相近子集 P@5 | 0.7394 | 0.7091 | -0.0303 |

配对 bootstrap 95% CI：

- 固定池 F1@5：`[-0.0229, 0.0240]`
- 固定池 F2@5：`[-0.0178, 0.0173]`
- 固定池 P@5：`[-0.0545, 0.0727]`
- 全 gallery P@5：`[-0.1576, 0.0364]`
- 直径控制 P@5：`[-0.1030, 0.0424]`

## 结论

RAD-DINO 在当前 CT 迁移设置下没有显示可靠提升，且全 gallery 排序明显弱于原 MedImageInsight。最可能的原因是训练域和输入结构不匹配：RAD-DINO 学的是 2D 胸片投影特征，而当前任务需要 3D CT 肺结节的层间结构、HU 纹理和病灶尺度表示。

因此当前方案保持：

```text
MedImageInsight + 原 tight/context 病灶编码 + 现有 FAISS/RRF/证据治理
```

RAD-DINO 不进入生产，不替换线上模型，也不写入活动索引。它仍可作为论文中的 image-only 负对照，支持“胸片自监督编码器不能直接等同于 CT 病灶编码器”的实验结论。

下一步真正值得做的是 CT 域自监督继续预训练或 3D 病灶编码器，而不是继续调 RAD-DINO 的简单 2D 权重。该工作必须使用新的研究快照并重新核查训练/测试患者隔离。

## 产物

- 评估入口：[evaluate_rad_dino_research.py](../../services/lesion-imaging/scripts/evaluate_rad_dino_research.py)
- 远程实验目录：`/root/autodl-tmp/cloudbrain-lesion/data/research-rad-dino-20261006/`
- 远程报告：`report.json`
- 远程日志：`run.log`

全部结果为 research-only，不代表临床检索性能。
