# 跨视野候选准备协议

本协议准备一个新候选，修正 v1 只学习同图增强一致性的训练目标。已封存的准备运行
保持原状；执行运行通过 `freeze-execution` 引用其绑定、完整快照和逐字相同的配对清单，
同时冻结当前训练器和三模型评测器。准备完成不代表训练或效果验收完成。

## 数据与隔离

新运行引用原训练、稳健性、区域对照和来源审计的不可变快照。训练只使用原训练分区，
原 100 query 和全部 332 holdout 病例均不进入训练。
对于未解决近重复疑点，不判定其真伪，保守隔离所有相关训练患者及其全部病例。
预期隔离 1 名患者、15 例；剩余 481 名患者、1,417 例、3,349 个同切片 tight/context 对。
实际数量以私有冻结清单为准，原始答案、结果及旧评测分母不改变。

每对只保存病例、患者、证据标识、切片、来源切片哈希、两张图的路径及文件哈希，
以及 tight 在 context 中的登记几何范围。标签、属性和报告字段不进入训练配对清单。
引用与父 cohort 授权、撤销状态及来源行哈希一致。源图、权重、工具或清单改变时阻断。

## 单候选训练配置

- 固定 RAD-DINO 初始化，不接着 v1 检查点训练；种子 42。
- 每个源切片组成一对；两张 224×224 global 视图分别来自 tight/context。共享水平翻转，
  亮度和对比度独立在 0.82–1.18，概率 0.5 的高斯模糊半径为 0.1–1.2。
- 保留完整输入视野，只进行 resize；不随机裁剪。两张 98×98 local 视图也分别由完整
  tight/context 下采样得到，避免裁掉共同可见内容。几何范围只表示登记来源中的共同
  内容，不是新的病灶标注，也未通过原始 CT 重建证明全部像素正确。
- 沿用 DINO 自蒸馏与 EMA teacher，batch 4、bf16、AdamW，学习率 1e-5、权重衰减
  1e-4、输出维度 8192、梯度裁剪 3、teacher 动量从 0.996 余弦增长、center 动量 0.9，
  student/teacher 温度为 0.1/0.04。固定 5,061 步，不按旧留出集选择检查点。
- 每 500 步保存检查点。训练进程上限 1,800 秒，训练循环 1,740 秒后停止并留存结果，
  为最终写盘保留时间；未达固定步数时标为未完成。中断、超时不自动重试或重置预算。
- 训练使用单进程加载器，记录种子、epoch 和固定配对索引；不访问新数据、不租用算力。

原累计 GPU 记录为 1,188.03 秒；剩余额度为 13,211.97 秒，继续受原四小时总额限制。
计划训练占用至多 1,800 秒，至少保留 900 秒用于后续技术复评；超时或未知状态保留
调用数未知和预算占用记录。本次准备及 CPU 张量加载验证新增模型调用为零。

## 配套评测与目前未完成项

后续评测必须使用同一冻结 332 例和候选池，对初始化、v1、新候选分别报告同图、
跨视野、跨切片指标；42 例缺失跨切片对继续保留完整分母与空的完整指标。
患者 bootstrap 固定种子 42、2,000 次，没有多重比较校正。

表示质量需要同时报告有效秩、方差、向量范数和非匹配相似度，沿用既有部分收缩提示
规则，不以同图分数解除风险。旧留出已暴露，全部结论保持探索性，不用于独立验证。

区域复核预先固定中心 `(80,80)` 和偏置位置 `(8,8)` 的 64×64 方块，在 224×224 图上
两区域面积相同且不重叠。准备的控制函数包含同源自拼接、异患者供体、硬边界和半径
8 像素的软边界。不能将中心/偏置分别称为病灶/背景；软边界仍会改变边界影响范围。
执行协议另冻结 16 个视图：原图、既有 mild、context、邻切片、两种等面积区域及其
轻微光度增强、四种异患者拼接、四种同源自拼接。区域增强先保留区域，再调整亮度
1.08 和对比度 0.94，不翻转区域；同图 mild 沿用旧协议的翻转和光度增强。
所有模型使用同一 332 例 gallery、供体排列和视图配置。主要排名为 query→gallery
单方向 Top-1/5/10、MRR；表示质量另列范数、方差、有效秩与正负相似度，不混入
旧的双方向同图分数。跨切片完整指标为空时，只另列可用子集的描述性结果。
所有 CUDA 输出必须有限、非零且为 768 维；无效输出使本次评测失败，不能删行。

训练派发前必须通过加载器及受哈希绑定的评测输入核验。评测最多 900 秒，不自动
重试已派发的训练或评测；保留未知调用数和失败分母。评测核验初始化、v1 与新候选
的检查点绑定和训练完成状态；训练前后复核所有封存来源。塌缩候选标为拒绝，部分
收缩另列提示，均不自动进入生产或用于选择模型。

此外，隔离改变了训练数据，配对和增强也同时改变；与 v1 的差异不能单独归因为
“跨视野目标的因果收益”。没有真人相关性标签或独立队列时，不生成临床结论。

## 显式续训

若一次固定预算派发结束时仍未到达 5,061 步，只能从已登记的未完成检查点创建新的 sibling 执行运行。新运行必须验证父运行绑定、父检查点 SHA-256、训练报告、冻结配对、原始依赖和父运行工具副本；父运行保持只读。累计 GPU 预算从父 `cumulativeGpuSeconds` 继续，不能重置，并为评测保留 900 秒。

续训会恢复 student/teacher、head、优化器、center 和已保存的 Python/NumPy/Torch RNG。原训练没有保存 DataLoader generator 状态，所以续训不承诺逐位相同的数据顺序；报告会显式标记这一点。续训仍只使用相同冻结训练配对和固定 5,061 步终点，不读取 query/holdout，也不根据 holdout 选择检查点。续训自身未完成时保留失败状态，不再静默派发第二次恢复。

```text
python scripts/run_aic_p1_crossfov.py freeze-resume --source-run PRIVATE/aic-p1-selfsup-20261018-crossfov-execution-v1 --root PRIVATE/aic-p1-selfsup-20261018-crossfov-resume-v1 --run-id aic-p1-selfsup-20261018-crossfov-resume-v1 --checkpoint-sha256 a0ae10575e1a3a83ebe3b3081d52447d42fb99bb4b51cf3c6fad78bfae24c99a
python scripts/run_aic_p1_crossfov.py validate --root PRIVATE/aic-p1-selfsup-20261018-crossfov-resume-v1
python scripts/run_aic_p1_crossfov.py train --root PRIVATE/aic-p1-selfsup-20261018-crossfov-resume-v1
```

续训与后续复评仍是技术性探索证据，临床状态继续为 `UNSCORABLE`。

## 操作入口

```text
python scripts/run_aic_p1_crossfov.py prepare --source-run PRIVATE/TRAINING --robustness-run PRIVATE/ROBUSTNESS --controls-run PRIVATE/CONTROLS --source-audit-run PRIVATE/SOURCE_AUDIT --manifest PRIVATE/candidate-manifest.json --root PRIVATE/NEW_RUN --run-id aic-p1-selfsup-NEW-crossfov-preparation-v1
python scripts/run_aic_p1_crossfov.py validate --root PRIVATE/NEW_RUN
python scripts/run_aic_p1_crossfov.py package --root PRIVATE/NEW_RUN --output PRIVATE/NEW_PUBLIC_DIRECTORY
python scripts/run_aic_p1_crossfov.py verify-public --root PRIVATE/NEW_PUBLIC_DIRECTORY
python scripts/run_aic_p1_crossfov.py freeze-execution --preparation-run PRIVATE/SEALED_PREPARATION --root PRIVATE/NEW_EXECUTION --run-id aic-p1-selfsup-NEW-crossfov-execution-v1
python scripts/run_aic_p1_crossfov.py validate --root PRIVATE/NEW_EXECUTION
python scripts/run_aic_p1_crossfov.py train --root PRIVATE/NEW_EXECUTION
python scripts/run_aic_p1_crossfov.py evaluate --root PRIVATE/NEW_EXECUTION
python scripts/run_aic_p1_crossfov.py package --root PRIVATE/NEW_EXECUTION --output PRIVATE/NEW_EXECUTION_PUBLIC
```

`validate` 核对 CUDA 可见性、CPU 视图张量和 batch 拼接，不执行模型推理。
准备公开包保持 `PREPARED_NOT_DISPATCHED`。新执行公开包单独记录实际训练与复评状态。
原始影像、映射和隔离名单只留在 VM 私有目录。临床状态继续为 `UNSCORABLE`，
独立队列、训练成员证明、原始来源核实与真人相关性审核仍是外部缺口。
