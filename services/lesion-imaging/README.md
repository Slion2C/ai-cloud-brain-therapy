# 胸部 CT 肺结节服务

## 双环境执行模式

网关支持通过 `LESION_EXECUTION_MODE` 显式选择执行环境：

| 值 | 用途 | 约束 |
| --- | --- | --- |
| `local`（Azure VM 默认） | 轻量 CPU 演示适配器和脱敏演示索引 | 结果必须标记 `demoOnly=true`，不能作为临床性能结论 |
| `remote` | 通过本机 SSH 隧道调用已审核的 GPU 研究主机 | 只允许 `127.0.0.1`/`localhost`/`host.docker.internal` 或 HTTPS；需要独立 GPU 令牌 |

Compose 的 `remote-gpu` profile 只建立 SSH 本地转发，不发布远程主机端口。检测和检索是两条接口：`local` 时两者都走 CPU 演示；`remote` 时检测走研究 GPU。`LESION_ALLOW_REMOTE_RETRIEVAL` 未开启时，检索位置是 `REMOTE_RETRIEVAL_DISABLED`，不会改走演示索引。`LESION_REMOTE_GPU_HOST_STATUS=UNAVAILABLE` 时，两条接口都在网络请求前失败，`/health` 的 `executionMode` 为 `REMOTE_GPU_UNAVAILABLE`，`demoOnly` 保持 false。未设置该变量时仍按 `AVAILABLE` 处理。默认配置使用 `local`；切换前应保存模型、索引和配置版本收据。

演示模式的路径由 `LESION_DEMO_MANIFEST` 和 `LESION_DEMO_INDEX_DIR` 指定。演示清单与索引只能放置脱敏、非临床真值的固定资产，并通过 SHA-256 收据记录版本。患者端不会读取执行模式；医生工作区可以展示 `DEMO_ONLY` 或 `RESEARCH_ONLY` 标记。

## 远程检测模型提供方（provider）契约

GPU 节点用 `LESION_REMOTE_MODEL_PROVIDER` 选择 `/gpu/detect` 实际运行的 3D 检测器：

| 值 | 行为 | 结果元数据 |
| --- | --- | --- |
| `monai`（默认） | 沿用已审核的 MONAI bundle，行为不变 | 保持现有输出 |
| `custom` | 通过适配器边界调用外部 3D 检测器 | `executionMode=REMOTE_GPU`、`researchOnly=true`/`researchStatus=RESEARCH_ONLY`、`clinicalStatus=UNSCORABLE` |

`custom` 是契约门控的外部模型：仓库只实现适配器边界和确定性校验，不猜测模型运行时。清单在
`manifest.json` 中增加 `providers.custom` 条目：

```json
{
  "providers": {
    "custom": {
      "kind": "custom-lung-nodule-3d",
      "revision": "custom-detector-<版本号>",
      "directory": "/root/autodl-tmp/cloudbrain-lesion/models/custom",
      "sha256": { "model.bin": "<64 位十六进制 SHA-256>" },
      "config": { "inputShape": [512, 512, 200] }
    }
  }
}
```

契约校验规则：`kind` 必须为 `custom-lung-nodule-3d`；`revision` 必须是非空安全版本串；
`sha256` 必须是非空 `{文件名: 64 位十六进制摘要}` 对象；`config` 必须是非空 JSON 对象。
缺失或格式非法直接拒绝该路径，不回退到 MONAI 或演示模型。

真实运行时通过 `LESION_CUSTOM_DETECTOR_ADAPTER=module:factory` 注册，工厂签名为
`factory(entry, volume, affine_lps) -> {"lesions": [...], "warnings": [...]}`，返回结果与
MONAI 检测器同构，再走既有解剖过滤和候选保留流程。未注册适配器时 `/gpu/detect` 显式失败；
每次调用前用声明摘要校验权重文件，摘要不符即拒绝推理。

远程主机前置条件：`providers.custom` 指向的权重目录、适配器模块及其运行时依赖必须由受控部署
渠道安装到 GPU 节点；仓库不提交权重、密钥或适配器实现。

本服务包含本地 DICOM 网关、**本地检索运行时**和远程影像库。默认 `legacy` 配置下，原始 DICOM 留在本地；远程节点只按 `evidenceId` 提供历史病灶图像，不能执行编码、FAISS、BGE 或 RRF。显式启用 `remote` 研究 profile 后，经过白名单过滤的几何/数值字段和图像向量才可通过 SSH 隧道送往远程检索，患者与订单标识、自由文本和主体排除列表始终不发送，结果必须人工复核。检测器仍可暂时使用远程 GPU，直到本地检测模型完成迁移。研究辅助用途，不提供自动确诊。

## 当前部署边界

```text
本地网关
  DICOM、ROI 裁剪、MedImageInsight 编码、FAISS、BGE/RRF、证据撤销
       | 仅按 evidenceId 读取返回候选的历史 ROI
远程影像库 / remote 研究节点
  records.json 中的受控 ROI 资源和撤销状态；默认不接收 /retrieve
  remote profile 只接收白名单几何/数值字段与图像向量，不接收身份字段或自由文本
```

本地检索需要在本机安装模型运行时：

```text
python -m pip install -r requirements-local-retrieval.txt
```

设置本地 `LESION_MODEL_MANIFEST`、`LESION_CORPUS_DIR` 和 `LESION_MODEL_DEVICE`。本地快照由
`scripts/sync_library_snapshot.py` 从远程影像库同步；同步脚本会删除本地 `roiImage` 字段，医生页面需要显示的历史 ROI 再通过远程 `/library/evidence/{evidenceId}` 读取。生产环境设置
`LESION_LIBRARY_REQUIRED=true`，影像库不可用时直接失败，不返回伪造图片。

## AutoDL 镜像与安装

选择 **基础镜像 → Miniconda → Ubuntu 22.04**，新建单卡 RTX 4090/4090D 24GB 实例。Python 优先 3.11；脚本另建固定环境，不依赖基础镜像 Python。建议 32GB 以上内存、100GB 以上持久化数据盘。平台不支持导入自定义镜像，这里不使用 Docker 导入。

在 JupyterLab 将部署压缩包上传到 `/root/autodl-tmp/`，打开终端：

```bash
cd /root/autodl-tmp
unzip cloudbrain-lesion-autodl.zip
cd lesion-imaging
bash scripts/setup-autodl.sh
```

环境位于系统盘，权重、数据、索引位于数据盘。配置完成后关机 → 更多操作 → 保存镜像，可复用系统环境；保存镜像不包含数据盘，数据盘需单独备份。不需要创建自定义镜像或部署本地大型生成模型。

## 权重获取与真实验证

检测器：[MONAI lung_nodule_ct_detection](https://huggingface.co/MONAI/lung_nodule_ct_detection)，Apache 2.0，模型声明为非诊断用途。
图像编码：[Microsoft 官方示例](https://github.com/microsoft/healthcareai-examples)；当前适配器针对 [MedImageInsights 社区打包](https://huggingface.co/lion-ai/MedImageInsights) 的接口。社区许可证不代替上游权重条款。运行前需核验原始条款与用途并填写记录。
重排序：[BAAI/bge-reranker-v2-m3](https://huggingface.co/BAAI/bge-reranker-v2-m3)。具体提交版本写死在下载脚本；运行时摘要校验，拒绝自动漂移。

```bash
eval "$(conda shell.bash hook)"
conda activate cloudbrain-lesion
python scripts/prepare_models.py --root /root/autodl-tmp/cloudbrain-lesion/models \
  --reviewed-by '实际核验人' --encoder-terms-source '实际核验的上游条款地址' --accept-research-terms
```

占位文字必须换成真实审核信息。脚本只在主动执行时下载权重，API 不自动下载。社区模型 Python 3.11 兼容性、模型显存与实际吞吐仍需在实例验证；错误明确返回，不产生假向量或假检测框。

本地网关导入公开脱敏 CT 后，将其 `volume.npy` 和 `metadata.json` 中仅 `affineLps/spacing/shape` 的去标识化版本用于真实 GPU smoke：

```bash
export LESION_MODEL_MANIFEST=/root/autodl-tmp/cloudbrain-lesion/models/manifest.json
python -m lesion.cli smoke --volume /path/to/volume.npy --metadata /path/to/safe-metadata.json --output /path/to/smoke.json
```

## 启动与连接

复制 `.env.example` 为 `.env`，生成并填入至少32字符随机令牌（不要截图或提交令牌）：

```bash
python -c 'import secrets; print(secrets.token_urlsafe(48))'
bash scripts/start-gpu.sh
```

在本地单独终端建立 SSH 隧道，主机、端口用 AutoDL 控制台提供的连接信息。检测端口和影像库端口分别转发：

```text
ssh -N -L 18097:127.0.0.1:8097 -L 18098:127.0.0.1:8098 -p <SSH端口> root@<SSH主机>
```

本地 Python 3.11 环境安装 `requirements-local-retrieval.txt`。设置 `LESION_ROLE=gateway`、本地 `LESION_SERVICE_TOKEN`、`LESION_DATA_DIR`、`LESION_CORPUS_DIR`、`LESION_MODEL_MANIFEST`、`LESION_MODEL_DEVICE=auto`、检测用 `LESION_GPU_URL=http://127.0.0.1:18097` / `LESION_GPU_TOKEN`，以及影像库用 `LESION_LIBRARY_URL=http://127.0.0.1:18098` / `LESION_LIBRARY_TOKEN` 后运行：

研究性编码器适配器通过 `LESION_ENCODER_ADAPTER` 显式启用。适配器必须声明同一基础
MedImageInsight revision；启用后 `encoderVersion` 会变成基础版本加 adapter revision，旧
向量索引会因版本不匹配而拒绝复用，必须在隔离的 `research-v2` 目录重建。空配置保持
冻结基础编码器 baseline。训练入口为 `scripts/train_encoder_adapter.py`，只接受固定
gallery 患者和公开源属性技术标签；`scripts/evaluate_encoder_adapter.py` 的输出是属性
代理比较，不是临床 Recall、病理准确率或 SoTA 结论。

```text
python -m uvicorn lesion.app:app --host 127.0.0.1 --port 8096 --workers 1 --no-access-log
```

远程 `scripts/start-gpu.sh` 设置 `LESION_LIBRARY_ENABLED=true` 后会在 8097 提供检测、在 8098 提供影像库；两个进程都只监听远程回环地址。远程影像库接口只接受合法 `evidenceId`，不会接受任意文件路径。

首次同步本地检索快照：

```text
python scripts/sync_library_snapshot.py --source root@<SSH主机> --port <SSH端口> \
  --identity-file deploy/lesion-secrets/id_ed25519 \
  --known-hosts deploy/lesion-secrets/known_hosts \
  --remote-root /root/autodl-tmp/cloudbrain-lesion/data/corpus \
  --local-root <本地LESION_CORPUS_DIR> --copy-catalog
```

交互式 SSH 密码不能用于自动同步；应使用受保护的密钥和固定 `known_hosts`。同步的是本地检索需要的快照，不是患者原始 DICOM。

inspection-service 配置 `LESION_ENABLED=true`、`LESION_GATEWAY_URL=http://127.0.0.1:8096` 和相同的本地网关令牌，执行 V30 数据库迁移后重启。网关端口只绑定本机；浏览器只调用现有鉴权的 Java 接口。

本项目现有本地后端使用 Docker 时，容器内 `127.0.0.1` 不是 Windows 主机。使用仓库的 `deploy/docker-compose.lesion.yml` 作为本地覆盖配置，将网关放在同一内部网络，Java 地址改为 `http://lesion-gateway:8096`。以同一个 Compose 项目名和环境文件启动，避免创建第二套数据库：

```text
docker compose -p <现有项目名> --env-file deploy/.env -f deploy/docker-compose.yml -f deploy/docker-compose.lesion.yml up -d --build lesion-gateway
docker exec -it cloudbrain-lesion-gateway ssh -N -L 18097:127.0.0.1:8097 -L 18098:127.0.0.1:8098 -p <SSH端口> root@<SSH主机>
```

预检或隔离环境可以用 `CLOUDBRAIN_ENV_FILE` 覆盖主编排的服务环境文件；
正式运行仍应使用现有 `deploy/.env`，不要用示例文件连接已有数据库。
证据包只读挂载：`deploy/docker-compose.lesion.yml` 使用宿主机路径 `AIC_EVIDENCE_HOST_DIR`
（默认 `/data/aic-evidence/aic-public-20261010-v1-repro/artifacts/aic-evaluation`）以 `:ro`
挂载到容器固定 `/evidence`（即同步包里的 `artifacts/aic-evaluation`）；容器内 `AIC_EVIDENCE_DIR=/evidence`。
网关 `/health` 只读该目录四份聚合报告（freeze/overlap/simulated/checksums）并返回不含患者 ID/路径/密钥的
`evaluationEvidence` 摘要，读取失败不阻塞启动。当前冻结包的 `clinicalScorable=false`，因此该状态只用于
评测追踪和运行审计，不会把模拟标签或重叠队列转换成线上临床声明。

先运行 `pwsh -File services/lesion-imaging/scripts/preflight_gateway.ps1` 检查本地令牌、
SSH 文件和 Compose 配置。`deploy/lesion.env.example` 只列出本功能的变量，须将其
实际值合并进原有 `.env`，不能用它替换原有服务配置。SSH 密钥和 `known_hosts`
保存在 Git 忽略的 `deploy/lesion-secrets/`；已有交互式密码登录不能直接用于
`lesion-tunnel` 的无交互容器。

在现有 `deploy/.env` 配置两个不同的本地网关／GPU令牌，并通过相同覆盖文件重建已打包的 inspection-service。Dockerfile 只用于本地网关，与 AutoDL 的基础镜像选择无关。

## 病例库与 AIC 评审口径

线上活动索引当前使用 `PIPELINE_VERSION=ct-nodule-roi-v2-axial3-lung1500-600-margin10mm-w06-fit512`，生产入口调用 `crops()`。该流程会将 tight/context ROI 缩放到固定画布，保留检索通路但会损失绝对尺寸信息。

`FOV_PIPELINE_VERSION=ct-nodule-roi-v3-axial3-lung1500-600-fov32-64mm-w06-512` 的固定物理视野裁剪、CT-DINO、RAD-DINO 和 strict-image learned fusion 均写入隔离研究快照，不能覆盖 active index，也不能在答辩中作为线上效果。只有完成独立患者级相关性标注、训练重叠证明和预注册阈值评测后，才可考虑切换生产索引。

当前 AIC 主线是声明级证据门控与人工确认；影像结果只作为辅助研究分支。所有 proxyHit、source-SR suspicion 和技术 smoke 指标必须标注 `technicalOnly`，不得写成临床 Recall、病理准确率或 SOTA。

## 病例库

用户最终方案的逐项实施及本轮检索规则见
[方案一执行记录](../../docs/lesion-plan1-execution.md)。当前服务使用
`confidence-structured-rrf-textgated-v4`：图像 Top-50 为固定候选池，长径、解剖和形态字段按可用通道加权 RRF，真实病灶文本才启用 BGE；缺少属性不作为负例。
候选存在但通道冲突、间隔不足或置信度不足时返回 `REVIEW_REQUIRED`，不生成确定性诊断结论。

2026-09-26 千例 LIDC 原始 CT、源标注 ROI 和独立研究排序实验见
[扩库记录](../../docs/lesion-lidc-1000-expansion.md)。
新增研究候选保持待医生审核；研究 FAISS 与下述在线活动索引分开保存。

`python -m lesion.cli build-index --manifest reviewed-cases.json --root /root/autodl-tmp/cloudbrain-lesion/data/corpus` 构建完整快照。每条必须有：

研究算法验证必须写入隔离目录，不改线上活动索引：

`python -m lesion.cli build-index --manifest reviewed-cases.json --root /root/autodl-tmp/cloudbrain-lesion/data/corpus --research-v2`

该命令只使用 `root/research-v2/current`，快照记录编码器、预处理、`rrfK=60`、通道权重和 v4 版本；线上网关仍指向原 `root/current`。

若已经有固定 gallery 的基础向量和适配器，可直接构建适配后的研究快照（不重新编码 CT）：

`PYTHONPATH=. python scripts/build_encoder_adapter_index.py --embeddings /path/all-staged-embeddings.npy --metadata /path/candidate-manifest.json --adapter /path/encoder-adapter.npz --output-root /root/autodl-tmp/cloudbrain-lesion/data/corpus/research-v2`

该脚本只写 `research-v2` 的 `current`、FAISS 和撤销目录，自动排除 development/test；适配器版本会写入快照的 `encoder` 字段。不要把 `--output-root` 指向线上 `data/corpus` 根目录，也不要用适配器向量覆盖 baseline 快照。

如果 full-strength 适配器在 Top-10 出现回落，可先用 development 集选择 residual 强度，再重建隔离索引：

`PYTHONPATH=. python scripts/select_encoder_adapter_strength.py --embeddings /path/all-staged-embeddings.npy --metadata /path/candidate-manifest.json --adapter /path/encoder-adapter.npz --output-adapter /path/encoder-adapter-selected.npz --output-report /path/adapter-strength-selection.json`

该选择只使用 development，默认以 `0.5*Top1 + 0.3*Top5 + 0.2*Top10` 评分，test 只在选择后运行一次。当前研究产物选定强度为 `0.8`；full-strength 仍保留为对照。

另有 `scripts/train_encoder_adapter_hard_negative.py` 作为多正例全 gallery hard-negative 对照。当前数据上它没有提高 Top-1，因此不作为默认适配器，只保留训练脚本和实验记录。

学习型融合的研究入口是 `scripts/train_learned_fusion.py`。默认 `--feature-set strict-image`，只输入 baseline/adapter 相似度和 Top-1/Top-2 图像分差；因此不会把与代理标签同源的 `attributeMatchRate` 或 `queryAttributeCompleteness` 用作评估特征。原五维模型只能通过显式的 `--feature-set full-proxy --allow-circular-proxy` 生成，并标记为无效循环代理对照。运行时只有配置 `LESION_LEARNED_FUSION_MODEL` 才启用严格模型对应的 `learned-feature-fusion-v2-strict-image`；必须同时配置匹配 revision 的 adapter 和含 `baseline.index.faiss` 的 research-v2 快照，默认仍为固定 RRF。

旧五维循环代理 test `proxyHit@1/5/10` 的 `0.9840/1.0000/1.0000` 已撤销，不能解释为独立检索性能。重新审计后患者级 gallery/development/test 交集为空，case/evidence、tracking、SEG/SR、源序列、源切片 UID 与已记录哈希也未跨分区重复；异常高分来自标签同源特征。严格图像特征 test 的 `proxyHit@1/5/10` 为 `0.5615/0.8850/0.9679`，与 adapter 对照同一量级；这些仍只是公开源属性代理指标，不是临床 Recall、病理准确率或 SoTA 结论。缺少查询属性时医生端仍须显示 `REVIEW_REQUIRED` 分流。技术烟测可运行 `scripts/smoke_learned_fusion.py`，它只读固定 research-v2 快照和 development 查询。

```json
{
  "evidenceId": "dataset-case-lesion-v1",
  "caseId": "case-id",
  "historicalLesionId": "nodule-id",
  "subjectId": "public-subject-id",
  "split": "retrieval",
  "association": "LESION",
  "evidenceType": "RADIOLOGIST_RATING",
  "source": "https://www.cancerimagingarchive.net/collection/lidc-idri/",
  "version": "原始标注版本",
  "excerpt": "仅填写真实原始证据文字，不由模型补写病理",
  "reviewedBy": "核验人",
  "matchedBy": "检测框与该病灶标注的匹配核验记录",
  "volumePath": "/path/to/deidentified-volume.npy",
  "metadataPath": "/path/to/safe-metadata.json",
  "box": [10, 20, 30, 20, 30, 40]
}
```

支持 `RADIOLOGIST_RATING/REPORT_DIAGNOSIS/FOLLOW_UP/PATHOLOGY`，不接受患者级确诊套给所有结节；禁止训练/测试患者进入检索集。`revoke --root ... --evidence-id ...` 即时撤销，`activate --root ... --snapshot ...` 回滚已存在快照，回滚不恢复撤销证据。

仓库不提交病例大文件和模型权重。当前技术演示资产需单独迁移到 `artifacts/lesion-corpus/`（Git 忽略），包括三例 LIDC-IDRI CT、SEG/SR 来源记录、检测结果、完整 manifest 和评价集。新快照包含完整目标病例集，不是增量追加。运行中的服务不会自动把本系统患者档案入库。

## 测试与边界

`python -m pytest -q` 验证确定性算法、DICOM 几何、权限与资料边界。测试中的合成 CT／固定向量只作为断言输入，产品代码没有模拟结果分支。

评估计划的可执行入口如下：

```bash
PYTHONPATH=. python scripts/run_technical_validation.py \
  --ranking-diagnostics <ranking-diagnostics.json> \
  --ranking-queue <relevance-review-queue.json> \
  --ranking-gallery <research-gallery.json> \
  --output technical-validation.json
```

`scripts/freeze_evaluation.py` 固化患者级分区、模型/预处理版本、候选 ID 和输入 SHA-256；
`scripts/validate_review_labels.py` 拒绝把 PENDING 或 DISPUTED 配对当作负例；
`scripts/evaluate_froc.py` 按 LUNA16 的中心距离规则输出 FROC/CPM，而不是用 IoU 覆盖率冒充
检测敏感度。完整链路验收仍需在隔离环境运行 DICOM 导入、像素核对、检测、检索、证据校验、
报告复核和提交，当前 Python 测试只验证网关安全边界与失败处理，不生成医学结论。

真实 GPU 测试、模型医学评价和独立数据集评估必须另行记录。MONAI 使用 LUNA/LIDC 数据训练，不能把同库结果声称为独立验证。`scripts/evaluate_rankings.py` 比较纯图像、BGE 和联合 RRF，但跨患者相关性标签必须由合资格审核者提供。首版轴位单帧 CT，截面偏斜、缺少校准、无法解码或不连续序列拒绝。未检出结节不代表正常。
