# P2 复现与交接

## 交付范围

计划见 [p2-resilience.md](p2-resilience.md)。P2 使用独立目录绑定 P0/P1，父产物不写入。公开汇总位于 `artifacts/aic-evaluation/p2-20261017/`，包含报告、审核与学科交接、版本和 SHA-256。工程验证不能替代真人临床审核或独立测试。

最终 VM 运行：`/data/aic-p2/aic-p2-20261017-v3/`。已核验父产物 4,436 份、P0 候选 40 份及配对门控决策 160 条。18 个门控探针和 7,900 次适用排名检查通过；4,000 条排名记录保留全部阻断，第二次执行 4,000 份缓存全部命中。专业审核交接仍为 340 个唯一任务、680 份 A/B 分配。

私有归档：`/data/aic-p2/aic-p2-20261017-v3-final-private.tar.gz`，模式 `0600`，SHA-256 为 `4cde9fb570bdcd43587ebd99eda18c2c6f225641f05ecc66262d7afd09e546e6`。归档内包含精确执行 argv、检查缓存、生产配置备份、测试回执及失败尝试摘要。复现还需要原 P0/P1 私有归档，父文件清单及哈希已绑定。完整聚合回执见 [p2-vm-receipt.json](p2-vm-receipt.json)。先前 v1/v2 的启动器及公开字段命名失败均保留，未覆盖旧证据。

## 复现顺序

先使用 `aic-evaluation` Maven profile 构建带分类器的 JAR，普通服务 JAR 不包含评测启动器：

```bash
cd backend
mvn -pl ai-service -am -Paic-evaluation -DskipTests package
```

在 VM 私有环境中，用 `scripts/aic_p2_remote.py backup --root <new-private-directory>` 完成配置备份。冻结命令必须提供 P0/P1 的私有运行和公开包，以及 `{"image":"sha256:<local-image-digest>"}` 格式的运行配置。路径仅在私有清单内保存。

```bash
python3 scripts/run_aic_p2.py freeze --help
python3 scripts/run_aic_p2.py verify --root <private-run>
python3 scripts/run_aic_p2.py safety --root <private-run>
python3 scripts/run_aic_p2.py stress --root <private-run>
python3 scripts/run_aic_p2.py report --root <private-run>
python3 scripts/run_aic_p2.py package --root <private-run> --output <separate-public-directory>
python3 scripts/verify_aic_p2_public.py --directory <separate-public-directory>
```

`safety` 由宿主机编排，Java 进程在禁网、只读根文件系统、非 root、移除 capabilities 的短期容器内执行，不启动 Spring。完成后 `stress/report/package` 可在同样受限的 Python 容器内执行：工具、父运行和 JAR 只读挂载，只有新 P2 运行与公开输出可写。不要挂载 Docker socket。实际 argv 和退出状态保存于 VM 的 `execution.json`。

再次 `stress` 应命中全部排名检查缓存，且重新校验父文件与缓存内容。缓存顺序、排序耗时和失败记录保持一致。输入、JAR 或工具有变动时创建新运行，不覆盖冻结结果。

## 人工审核交接

交付管理员从父 P0 私有目录 `run/reviews/delivery/<domain>/<A|B>/` 分别交付既有盲评包；不得合并 A/B、展示模型结果或打乱已冻结包。原始病例和审核材料不进入公开包。审核者先完成专业角色和凭证登记；处方任务仍需药学及临床协作，未满足时保持待审核。

使用 `scripts/run_aic_p0.py import-review --help` 回收。沿用版本、引用、实际时间、确认和重复导入校验；分歧交第三人仲裁。30 对计划复标必须在实际首次标注满 7 天后，以新盲序发放，不能把计划发放时间当作标注间隔。

影像原 300 对预览任务并不覆盖 P1 原始 100 查询的病灶候选池。固定池需要 5,000 对相应引用的审核，全库参考需求为 176,400 对；抽样审核不能用于全库 Recall/MAP。专业人员仍待确定，不能将交接文件表述为已开展跨学科实证合作。

## 五分钟演示验收

| 时间 | 展示内容 | 可核验产物 | 停止条件 |
|---|---|---|---|
| 0:00–0:40 | 算法问题、适用范围 | 项目总纲、协议 | 不展示未经证实的临床提升 |
| 0:40–1:40 | P0 真实候选和四组门控 | P0 公开报告及运行绑定 | 真人审核缺失时临床指标为空 |
| 1:40–2:40 | 撤销、跨患者、无依据声明 | P2 合成契约探针 | 明确合成测试，不能称真实病例临床安全率 |
| 2:40–3:40 | P1 历史检索和缺失通道 | 方法矩阵、4,000 条记录汇总 | 不展示未审核的有效性排名；不切换生产索引 |
| 3:40–4:20 | 学科角色与双人审核 | 交接数量、角色、回收步骤 | 未完成审核不展示虚构专家结论 |
| 4:20–5:00 | 复现命令、哈希、阻断 | P2 汇总、版本、严格临床门禁 | GPU、独立患者、训练成员证明继续列出 |

演示使用公开聚合或已授权脱敏教学内容，录制前检查地址栏、通知、身份字段和开发环境信息。学生试点、SUS 和学习效果本期不开展；不生成模拟学习增益。
