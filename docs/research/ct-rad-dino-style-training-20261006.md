# CT 病灶 RAD-DINO 风格自监督训练

实验日期：2026-10-06。

本实验借鉴 RAD-DINO 的教师-学生自监督训练机制，但不把胸部 X 光权重直接当成 CT 编码器。公开 RAD-DINO 权重只作为初始化，随后在当前项目的 CT 病灶裁剪上进行 CT 域自蒸馏。

## 方法

- 学生网络和教师网络使用同一个 DINOv2 ViT-B/14 主干初始化。
- 教师不反向传播，通过学生参数的指数移动平均更新。
- 每个 CT 病灶裁剪生成 2 个 global views 和若干 local views；global 使用 `tight/context` 固定视野裁剪，训练增强包括随机裁剪、水平翻转、亮度/对比度扰动和高斯模糊。
- 教师只看 global views，学生看全部 views；使用带中心化和温度参数的 DINO 交叉熵进行自蒸馏。
- 训练只使用 `gallery` 患者；development/test 病例不参与权重更新。
- 评估时使用冻结中心轴 CT 表示，对 tight/context 视图权重只在 development 集选择，test 集只运行一次。

这保留了项目的病灶级 RAG 主线：检测/医生确认 ROI -> 病灶级图像编码 -> 跨患者检索。变化只发生在研究编码器，不修改 MedImageInsight、FAISS 活动索引、RRF 或医生端。

## 当前运行配置

```text
初始化：microsoft/rad-dino revision 110cbc18...
初始化模态：2D chest X-ray
训练模态：2D central axial CT lesion crops
训练样本：gallery 患者的 tight/context 裁剪
global size：224
local size：98
local crops：2（首轮资源受限配置）
batch size：4
epochs：3
AMP：bfloat16
teacher momentum：0.996 -> cosine schedule to 1.0
student temperature：0.1
teacher temperature：0.04
center momentum：0.9
```

训练实际使用 602 个 gallery 患者、1,764 个病灶和 8,350 个 CT 裁剪样本，完成 6,261 步。训练 loss 从 7.826 降到 1.948；该数值只说明自蒸馏运行完成，不是检索性能指标。

代码入口：[train_ct_dino.py](../../services/lesion-imaging/scripts/train_ct_dino.py)；固定协议评估入口：[evaluate_ct_dino.py](../../services/lesion-imaging/scripts/evaluate_ct_dino.py)。

## 结果口径

比较使用同一 100 个固定查询、同一患者隔离、同一原 MedImageInsight Top-50 候选池和同一源 SR 技术代理标签。输出 F1@5、F2@5、P@5 及配对 bootstrap 置信区间。

这些标签不是临床相关性、病理真值或全库召回率。只有在 test 结果锁定后，才能判断 CT 自监督表示是否值得进入下一轮研究快照；无论结果如何，当前生产编码器和索引保持不变。

## 本轮 test 结果

development 选择 `context weight = 0.75`，然后锁定 test：

| 指标 | 原 MedImageInsight | CT-RAD-DINO 风格 | 差值 |
|---|---:|---:|---:|
| 固定 Top-50 池 F1@5 | 0.2538 | 0.2767 | +0.0230 |
| 固定 Top-50 池 F2@5 | 0.1864 | 0.2037 | +0.0173 |
| 固定 Top-50 池 P@5 | 0.7212 | 0.7758 | +0.0545 |
| 全 gallery P@5 | 0.7212 | 0.6364 | -0.0848 |
| 直径控制 P@5 | 0.7394 | 0.7333 | -0.0061 |

配对 bootstrap 95% CI：固定池 F1 `[-0.0060, 0.0520]`、固定池 F2 `[-0.0056, 0.0400]`、固定池 P `[-0.0061, 0.1152]`、全库 P `[-0.1879, 0.0182]`。所有区间都跨 0，因此本轮不能声称统计可靠提升。

解释：模型在原 MedImageInsight 产生的 Top-50 候选池内对源 SR 代理标签的重排更好，但它没有改善独立全 gallery 的前 5 排名，反而下降。这可能说明自监督表示学到了局部 CT 外观或候选池特征，但全库区分能力仍不足。因此该模型保留为研究对照，不进入生产。

## 第二阶段继续训练

在第一阶段学生主干上继续训练 3 轮，将 local crops 从 2 增加到 4，并重新保存学生和 EMA 教师主干。旧快照没有教师主干，因此本阶段启动时明确重置了教师 EMA、教师头和中心向量；这不是无缝恢复，报告中记录了该状态。

第二阶段 test 结果：

| 指标 | 原 MedImageInsight | 第一阶段 | 第二阶段 |
|---|---:|---:|---:|
| 固定 Top-50 池 F1@5 | 0.2538 | 0.2767 | 0.2782 |
| 固定 Top-50 池 F2@5 | 0.1864 | 0.2037 | 0.2051 |
| 固定 Top-50 池 P@5 | 0.7212 | 0.7758 | 0.7758 |
| 全 gallery P@5 | 0.7212 | 0.6364 | 0.6424 |
| 直径控制 P@5 | 0.7394 | 0.7333 | 0.6788 |

第二阶段相对原方案的固定池 F1/F2 差值 95% CI 分别为 `[0.0013, 0.0516]` 和 `[0.0013, 0.0392]`，但全 gallery P@5 差值 CI 为 `[-0.1758, 0.0182]`，直径控制 P@5 差值 CI 为 `[-0.1394, 0.0182]`。**重要：第二阶段配置是在看过第一阶段 test 结果后确定的，同一个 test 被重复使用。**这些 CI 仅描述本轮样本的探索性差异，不能作为独立确认性显著性证据；必须另设未接触患者级 holdout 才能检验第二阶段是否真正优于原方案。因此继续训练没有解决全库泛化问题，第二阶段仍只保留为 research-only。

## 研究限制

### 新患者级 holdout

为避免继续查看原 100 个查询后调参，先冻结了 145 个此前未作为查询的患者：development 74 个患者、test 71 个患者。由于源 SR 代理标签或长径字段缺失，最终可计分查询为 development 39 个、test 48 个；未计分查询没有被当作负例。gallery 仍为 602 个患者、1,764 个病灶，训练没有读取新 development/test 患者。

阶段三加入相邻切片作为第二个 global view，但仍是单张 2D 中心轴编码。阶段四进一步把前/当前/后相邻轴位切片组成 3 通道 2.5D 输入，继续使用 DINO 学生/EMA 教师训练；从阶段三主干恢复，学习率 `3e-6`、local crops `4`、2 epochs、4,174 steps，恢复时重置优化器动量。该模型只构建研究快照，未修改活动索引。

阶段四纯 CT-DINO 在新 holdout 上的结果：

| 划分 | 指标 | 原 MedImageInsight | 阶段四 2.5D CT-DINO |
|---|---|---:|---:|
| development | 固定池 F1@5 | 0.2666 | 0.2778 |
| development | 固定池 F2@5 | 0.1951 | 0.2074 |
| development | 全库 P@5 | 0.7641 | 0.6923 |
| test | 固定池 F1@5 | 0.2634 | 0.2456 |
| test | 固定池 F2@5 | 0.1917 | 0.1788 |
| test | 全库 P@5 | 0.7958 | 0.7167 |

因此，2.5D CT-DINO 本身没有全面超过原编码器，不能单独作为最终胜者。

### 最终锁定的结构化融合

在同一个新 development 上，以有限网格选择动态通道融合，固定原图像通道始终参与；DINO、结构化属性、长径权重分别为 `[0.0, 0.5, 0.25]`。缺失属性不作为不匹配，只有可用字段才参与该查询/候选通道。development 选择后只在新 test 执行一次。

| 指标 | 原 MedImageInsight | 锁定结构化融合 | 差值 |
|---|---:|---:|---:|
| 固定 Top-50 池 F1@5 | 0.2634 | 0.2773 | +0.0140 |
| 固定 Top-50 池 F2@5 | 0.1917 | 0.2032 | +0.0115 |
| 固定 Top-50 池 P@5 | 0.7958 | 0.8208 | +0.0250 |
| 全 gallery P@5 | 0.7958 | 0.8333 | +0.0375 |
| 直径控制 P@5 | 0.7875 | 0.8208 | +0.0333 |

这满足当前冻结技术 proxy 的“均值五项均超过”验收。配对 bootstrap 95% CI 依次为：F1 `[-0.0108, 0.0400]`、F2 `[-0.0079, 0.0320]`、固定池 P `[-0.0292, 0.0833]`、全库 P `[-0.0250, 0.1000]`、直径控制 P `[-0.0292, 0.1000]`；全部跨 0。因此结论是**当前样本上的探索性均值提升**，不是统计显著提升，也不是临床性能或 SoTA 结论。并且最终 development 选择的 DINO 权重为 0，当前提升主要来自结构化属性/长径通道，不能归因于 2.5D CT-DINO 单独贡献。

对应脚本：[evaluate_ct_dino_structured_fusion.py](../../services/lesion-imaging/scripts/evaluate_ct_dino_structured_fusion.py)；阶段四训练脚本：[train_ct_dino.py](../../services/lesion-imaging/scripts/train_ct_dino.py)。

当前实现是 2.5D 相邻切片通道编码器，不能等同于完整 3D CT 编码器。所有快照仍为 research-only，不能把源 SR 代理 F1/F2/P@5 写成临床 Recall、病理准确率或 SoTA 临床性能。

远程产物：

- 第一阶段：`/root/autodl-tmp/cloudbrain-lesion/data/research-ct-dino-20261006/`
- 第二阶段：`/root/autodl-tmp/cloudbrain-lesion/data/research-ct-dino-phase2-20261006/`
- 第三阶段：`/root/autodl-tmp/cloudbrain-lesion/data/research-ct-dino-phase3-20261006/`
- 阶段四 2.5D：`/root/autodl-tmp/cloudbrain-lesion/data/research-ct-dino-phase4-stack-20261006/`

本地同步的阶段四报告位于 `services/lesion-imaging/artifacts/ct-rad-dino-phase4-stack-20261006/`；权重未进入仓库。最终 test 报告为 `structured-fusion-test.json`，development 选择报告为 `structured-fusion-development.json`。
