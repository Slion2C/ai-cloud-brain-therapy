# 胸部 CT 肺结节服务

本服务包含本地 DICOM 网关和远端 GPU 工作节点。原始 DICOM 不上传租用服务器；在线只发送核对过的去标识化体数据、几何矩阵和 ROI 图片。研究辅助用途，不提供自动确诊。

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

在本地单独终端建立 SSH 隧道，主机、端口用 AutoDL 控制台提供的连接信息：

```text
ssh -N -L 18097:127.0.0.1:8097 -p <SSH端口> root@<SSH主机>
```

本地 Python 3.11 环境安装 `requirements.txt`。设置 `LESION_ROLE=gateway`、本地 `LESION_SERVICE_TOKEN`、`LESION_DATA_DIR`、`LESION_GPU_URL=http://127.0.0.1:18097`、`LESION_GPU_TOKEN` 后运行：

```text
python -m uvicorn lesion.app:app --host 127.0.0.1 --port 8096 --workers 1 --no-access-log
```

inspection-service 配置 `LESION_ENABLED=true`、`LESION_GATEWAY_URL=http://127.0.0.1:8096` 和相同的本地网关令牌，执行 V30 数据库迁移后重启。网关端口只绑定本机；浏览器只调用现有鉴权的 Java 接口。

本项目现有本地后端使用 Docker 时，容器内 `127.0.0.1` 不是 Windows 主机。使用仓库的 `deploy/docker-compose.lesion.yml` 作为本地覆盖配置，将网关放在同一内部网络，Java 地址改为 `http://lesion-gateway:8096`。以同一个 Compose 项目名和环境文件启动，避免创建第二套数据库：

```text
docker compose -p <现有项目名> --env-file deploy/.env -f deploy/docker-compose.yml -f deploy/docker-compose.lesion.yml up -d --build lesion-gateway
docker exec -it cloudbrain-lesion-gateway ssh -N -L 18097:127.0.0.1:8097 -p <SSH端口> root@<SSH主机>
```

预检或隔离环境可以用 `CLOUDBRAIN_ENV_FILE` 覆盖主编排的服务环境文件；
正式运行仍应使用现有 `deploy/.env`，不要用示例文件连接已有数据库。
先运行 `pwsh -File services/lesion-imaging/scripts/preflight_gateway.ps1` 检查本地令牌、
SSH 文件和 Compose 配置。`deploy/lesion.env.example` 只列出本功能的变量，须将其
实际值合并进原有 `.env`，不能用它替换原有服务配置。SSH 密钥和 `known_hosts`
保存在 Git 忽略的 `deploy/lesion-secrets/`；已有交互式密码登录不能直接用于
`lesion-tunnel` 的无交互容器。

在现有 `deploy/.env` 配置两个不同的本地网关／GPU令牌，并通过相同覆盖文件重建已打包的 inspection-service。Dockerfile 只用于本地网关，与 AutoDL 的基础镜像选择无关。

## 病例库

用户最终方案的逐项实施及本轮检索规则见
[方案一执行记录](../../docs/lesion-plan1-execution.md)。当前服务新增融合 Top-20 候选、
极小低置信度发现分流和可追溯历史位置统计；报告链路对新增字段的消费仍需联调。

2026-09-26 千例 LIDC 原始 CT、源标注 ROI 和独立研究排序实验见
[扩库记录](../../docs/lesion-lidc-1000-expansion.md)。
新增研究候选保持待医生审核；研究 FAISS 与下述在线活动索引分开保存。

`python -m lesion.cli build-index --manifest reviewed-cases.json --root /root/autodl-tmp/cloudbrain-lesion/data/corpus` 构建完整快照。每条必须有：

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
