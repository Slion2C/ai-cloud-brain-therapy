# 公开数据冻结与 AI 模拟复核

本轮使用公开去标识数据，冻结名为 `aic-public-20261010-v1`，随机种子为 42。原始数据、身份映射、逐例标注、ROI 图片、完整请求和响应只保存在 VM 私有目录；仓库仅提交脚本、哈希和聚合结果。

## 数据范围和固定分母

| 来源 | 患者数 | train / development / test | 来源记录 |
|---|---:|---|---|
| MIMIC-IV Demo + ED Demo 2.2，共用患者空间 | 100 | 50 / 22 / 28 | 分诊 222；检验 107,727；处方 9,973 组 |
| LIDC-IDRI，保留原 gallery / development / test | 300 | 210 / 45 / 45 | 773 个有来源属性的 ROI，覆盖 273 人 |
| 合计 | 400 | 260 / 67 / 73 | 不因标签或 ROI 缺失删除患者 |

MIMIC 的 64 名急诊患者中，20 人分配到测试集，有 50 次分诊记录。住院和急诊同一患者不能跨区。处方从 18,087 条源记录按患者、住院和相同起止时间分组；分组不能证明全部并用药物或过敏、肾功能信息齐备。

15 次分诊缺少 acuity，9,588 条检验缺少结果，均保留 `SOURCE_LABEL_MISSING`。空检验 flag 不等于正常；分诊 acuity 不等于红旗标签；LIDC 读者恶性评分不等于病理诊断，也不等于病例相关性金标。27 名 LIDC 患者没有进入当前 ROI 包，仍保留原分区。拥有 ROI 的患者分区为 192 / 41 / 40。

## 冻结凭据

VM 数据包：`/data/aic-evidence/aic-public-20261010-v1`。目录权限为 0700，数据文件为 0600。

| 内容 | SHA-256 |
|---|---|
| 冻结 manifest 文件 | `943cf1f211b9b254ae2b99dea1aa4262ce84fa9ede029356f14f8ff1f9ddf139` |
| 患者划分规范化摘要 | `dcb57b7a7cfa8fd72561e65a3c3991975fbd7d91faf8bfd969f1d9e7367fa432` |
| 数据包内容指纹 | `a0119fccd06f0c47b5e55de10fe548c38bfcf8f19c580826127f0017e61271e8` |
| 输出文件名与逐文件 SHA 的规范化摘要 | `ea40bf0f9eec095ee270feb79c9e2353c195d55f7a23937288ee04378a3b208c` |

同名冻结重跑必须校验一致后直接复用；来源变化、文件缺失、工作包篡改必须失败。更换队列应使用新冻结名，不能覆盖旧测试集。

本次冻结包约 95 MB，复用现有 362 MB ROI 暂存区和 4.9 MB MIMIC 表，不再复制完整 CT。核查时 VM 根盘约剩 30 GB，数据盘约剩 32 GB。

## 模拟复核的解释边界

按稳定顺序从测试患者选择 20 例分诊、10 例检验、10 例处方，每个领域内一人一例；再从影像 test 查询与 gallery 候选生成 300 个跨患者 ROI 对。该影像包用于标注流程验证，并非具有完整候选集合的检索性能基准。不能从这 300 对直接宣称 Recall@K 提升。

复核角色 A、B 分别调用同一模型，互不读取对方结果；有分歧再调用角色 C。三者均为 AI 模拟，具有相关误差，不能称为三名专家或报告为真人观察者一致性。标签固定为 `AI_SIMULATED`、`humanReviewed=false`、`clinicalMetricsEligible=false`。7 天后的重复评审只登记待执行计划，不提前生成结果。

调用只使用允许的临床字段及公开 ROI，不发送原始患者 ID、来源行定位或原标签。模型信息、提示词摘要、输入摘要、时间、请求标识、用量、失败和不确定结果保留用于审计。若缺少病史、单位、参考范围或足够影像信息，应弃答；不能通过补造资料满足覆盖数量。

AI 模拟标签不能填入真人临床标签文件以解除发布门禁。红旗正负各 10 例、处方安全类别覆盖等目标，应按实际输出核查；未覆盖项目继续列为不足，不能根据想要的指标倒推标签。

### 本轮抽查发现的限制

文本模拟复核中，分诊为 5 例 `TRUE`、3 例 `FALSE`、12 例 `UNKNOWN`，没有满足红旗正负各 10 例的覆盖目标；检验为 5 例 `ABNORMAL`、4 例 `NORMAL`、1 例 `UNKNOWN`，未覆盖危急值；10 例处方均因资料不足返回 `INSUFFICIENT_INFORMATION`。这些结果原样保留，不改标签或挑换病例来补足目标。

影像抽查发现部分很小的 ROI 放大后较模糊。一个双角色一致返回 `0` 的样本，其理由同时表示没有可清晰比较的结构，说明“无相似性”和“无法评估”可能被混淆。保留这类原始 AI 结果作为待复核候选及失败案例，不能将其当作专业影像人员确认过的相关性标签。全部影像仍需媒体质量和医学相关性复核；当前模拟的 `success` 只表示请求与格式通过，不表示标签事实正确。没有据测试输出修改标签、重选患者或报告独立性能提升。

完整队列已完成 340 项。影像标签为 `0` 233 对、`1` 13 对、`2` 53 对、`UNKNOWN` 1 对；39 名查询患者与 122 名候选患者参与。两个角色在 18 项上存在分歧（影像 17、分诊 1），均保留 AI 仲裁结果；不能将其表述为真人临床仲裁。

提交的 `ai-simulated-review-report.json` 为缓存回放：`thisRunRequestCount=0`、`thisRunTokens=0`，`cumulativeRequestCount=713` 与 `totalTokens=889850` 为历史累计（含首次完整执行与 15 次重试），340 项不能解读为本轮新发请求；影像 `0` 标签 233 对为保留失败案例（低分辨率 ROI 被标 0 而非 UNKNOWN），未重训、未改标签。

实际累计调用 713 次，其中 7 次 HTTP 500、8 次超时，15 次请求失败均经重试成功，最终病例任务失败为 0。供应商返回的累计 token 用量为 889,850，失败且没有返回用量的请求不推测其计费用量。30 项重复评审均为 `PENDING`，最早到期为 2026-10-17 14:54:57 UTC。

首次完整执行为 2026-10-10 15:04:19 至 15:20:58 UTC，使用脚本 SHA `3320b005d8f3636ad000a16d054289f113c7e7d96ad4a8311eae7c311bf761d4`（视觉试调用已先缓存 2 次请求）。执行版本及原汇总保存在私有 `execution-tools/` 和 `api-execution-aggregate.json`。随后仅修正汇总语义和默认文件权限，提示词与输入不变；通过全部缓存再次生成提交报告，用于验证续跑不重发请求。提交报告的 `startedAt/completedAt` 对应这次缓存验证，原调用时间仍保存在请求审计记录中。

## 训练重叠结论

MONAI 官方 LUNA16 fold0 清单与现有 300 人队列存在训练 193 人、验证 24 人交集。其中测试区分别为 29 人和 7 人，开发区分别为 24 人和 5 人。原分区不更改；本队列不能支持该模型的独立测试声明。

冻结报告 `public-evidence-freeze-report.json` 内嵌的队列级 `trainingOverlap=UNKNOWN`（未提供模型训练清单/训练队列时 fail-closed）与独立 `training-overlap-report.json` 的 LUNA16 fold0 审计是两个不同口径：前者是整队列训练重叠声明审计，后者是 MONAI fold0 与本地 300 人队列的逐患者/逐系列交集审计；二者并列不代表相互矛盾。

MedImageInsight 原论文明确列出 LIDC-IDRI 和 MIMIC-CXR 预训练数据，记为 `KNOWN_DATASET_REUSE`；具体患者交集未公开。Qwen/BGE 和托管 API 没有足够逐患者训练清单，继续记为 `UNKNOWN`。没有命中某个公开 fold 的患者也不能据此记为“无预训练重叠”。

官方链接、模型卡 revision 和下载快照 SHA 见 [source-evidence.json](source-evidence.json)，使用限制见 [data-model-registry.md](data-model-registry.md)。API 模型名称和上游仓库 revision 不能替代实际托管权重 SHA。

## VM 复现命令

在项目目录执行，先复验来源和冻结包：

```bash
umask 077
python3 scripts/prepare_aic_evidence.py \
  --sources-root /data/aic-datasets \
  --out-root /data/aic-evidence \
  --freeze-name aic-public-20261010-v1 --seed 42 \
  --git-safe-out /data/aic-evidence/aic-public-20261010-v1-report.json
```

模拟请求的输出和缓存放在输入冻结目录之外。先不加 `--execute` 验证输入；下列示例只选择一例分诊做格式检查。移除 `--limit` 并指定全部领域后才运行完整队列。

```bash
python3 scripts/run_aic_simulated_review.py \
  --workpackages /data/aic-evidence/aic-public-20261010-v1/blind-workpackages \
  --lidc-manifest /data/aic-datasets/lidc-staging-300/candidate-manifest.json \
  --images-root /data/aic-datasets/lidc-staging-300 \
  --domains triage --limit 1 \
  --out /data/aic-evidence/aic-ai-simulation-20261010-v1 \
  --cache /data/aic-evidence/aic-ai-simulation-cache-20261010-v1
```

密钥仅从指定环境变量或现有 `cloudbrain-ai` 容器配置读取，不写入命令行、报告或 Git。添加 `--execute` 会真实调用已配置供应商。

训练重叠审计同时匹配官方系列清单与患者清单，避免同一患者另一系列掩盖交集：

```bash
python3 scripts/audit_aic_training_overlap.py \
  --luna-fold0 /data/aic-evidence/sources-20261010/LUNA16_datasplit/dataset_fold0.json \
  --patient-fold0 /data/aic-evidence/sources-20261010/dicom_original/dataset_fold0.json \
  --lidc-catalog artifacts/aic-evaluation/dataset-staging/lidc-catalog-300.json \
  --patient-splits /data/aic-datasets/lidc-staging-300/patient-splits.json \
  --model monai-luna16-fold0 \
  --revision 9d6622fda0e52be0a4155fed2e0afb9c17bcd80b \
  --proof-sha 0b7cfeae77cffdf02dad4fe194f5a23895390e6b0ae29c66df04f17730329a68 \
  --proof-file /data/aic-evidence/sources-20261010/luna-folds.zip \
  --private-out /data/aic-evidence/sources-20261010/private-overlap \
  --output /data/aic-evidence/training-overlap-report.json
```

审计同时检查压缩包 SHA 和两个清单与压缩包成员的字节一致性。原始患者交集只进入私有输出，提交报告仅包含聚合计数和哈希。

## 验证范围

本轮新增数据准备、训练重叠审计和模拟复核脚本共通过 57 项 Python 单元测试；现有评测器和 schema 的 11 项 Node 回归测试通过，schema 和密钥静态检查通过。临床发布门禁按预期失败，维持 `UNSCORABLE`。这些测试验证软件行为和数据完整性，不验证模型的医学正确性。

提交目录的源码校验将已声明的文本类型统一为 LF 换行，记录 `textLineEndings=LF`，与 Git 和 Linux CI 一致；冻结数据、官方压缩包、影像和数据包指纹继续按原始字节核对，不进行文本归一化。

本轮仅增加评测工具、私有证据和提交材料，没有修改患者或医生端业务逻辑，也没有重启线上容器。输入冻结包与复核输出为不同目录；完整队列使用 `--domains triage lab prescription imaging --workers 16 --execute`，删除示例中的 `--limit 1`。默认并发为 2，`--workers` 可取 1 至 16；并发数不改变病例选择或提示词。
