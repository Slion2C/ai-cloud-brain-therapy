# AutoDL 肺结节服务部署与实测记录

2026-09-26 当前稳定实例、千例 CT 完整性检查及离线研究实验状态见
[LIDC 千例扩库记录](lesion-lidc-1000-expansion.md)。下文保留历史镜像和三例部署记录，
不代表这些在线服务与快照已在新实例恢复。

日期：2026-09-22，换机复核：2026-09-23。已打通本地 DICOM 网关、SSH 隧道和 AutoDL GPU 推理；这是技术通路验证，尚未完成医学效果评价。

2026-09-24 在恢复的影像镜像上重新运行三例真实验证：GPU 服务通过 `screen` 常驻于
`127.0.0.1:8097`，RTX 4090 空闲显存约 493 MiB；三例均使用当前快照重新完成编码、FAISS
检索、患者排除和 BGE 重排。结果保存在 Git 忽略目录的
`verification-3-current.json` 和 `ranking-report-3-current.json`。

## 已部署环境

- Ubuntu 22.04、RTX 4090 24GB、120GB 内存、50GB 数据盘。
- Conda 环境 `cloudbrain-lesion`，Python 3.11.16、PyTorch 2.4.0+cu121、MONAI 1.4.0、Transformers 4.51.3。`pip check` 通过。
- 代码：`/root/cloudbrain-lesion/lesion-imaging`；模型和运行资料：`/root/autodl-tmp/cloudbrain-lesion`。
- GPU 服务仅监听 `127.0.0.1:8097`。本地容器 `cloudbrain-lesion-gateway` 通过 `cloudbrain-lesion-tunnel` 访问，浏览器仍走 Java 鉴权接口。
- 专用 SSH 密钥仅允许转发 GPU 端口；登录密码没有写入部署文件。服务令牌与私钥均位于 Git 忽略的配置中。
- 三个模型固定版本及条款出处见 [模型来源记录](../services/lesion-imaging/MODEL-SOURCES.md)。完整实际依赖见 `services/lesion-imaging/requirements-tested-autodl.txt`。

## 换机复核

2026-09-23 使用本轮提供的 SSH 连接信息登录成功。AutoDL 实例为 RTX 4090，数据盘仍有
`/root/autodl-tmp/cloudbrain-lesion`、三例演示体数据和索引快照
`16fd487145034b15a2d437196cabfe6e`；GPU 当时 0 MiB、0% 利用率。GPU 服务进程当前未运行，
端口没有重新绑定，因此没有在未确认令牌的情况下启动服务。需要真实 HTTP 复核时，先在远端
通过 `.env` 启动一次服务，再使用本地 SSH 隧道执行既有验证脚本；凭据只保留在忽略配置中。

## 公开 CT 实测

使用 TCIA **LIDC-IDRI-0001** 的 133 张单帧 CT。原始体数据为 `512×512×133`，间距 `0.703125×0.703125×2.5 mm`。原始 ZIP 包含额外的下载清单，严格 DICOM 导入时只选取其中 133 个 DICOM 实例。

数据来源：[LIDC-IDRI](https://doi.org/10.7937/K9/TCIA.2015.LO9QL9SX)，NBIA 返回许可为 [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)。参考：Armato III SG et al., Medical Physics 38, 915–931 (2011), [doi:10.1118/1.3528204](https://doi.org/10.1118/1.3528204)。

检查全部切片预览未见烧录身份文字；只把体素与空间矩阵发往 GPU。没有发送本系统患者资料，也没有创建或修改患者订单、采用报告或将此样本加入检索库。

| GPU 独立进程测量 | 耗时 | PyTorch 峰值分配显存 |
| --- | ---: | ---: |
| 加载检测器、预处理及三维检测 | 12.16 秒 | 0.60 GiB |
| 加载编码器、首个候选的多切片双尺度编码 | 12.33 秒 | 2.54 GiB |
| 加载 BGE、一次文本重排序 | 3.60 秒 | 2.31 GiB |

返回 8 个候选框，`mask=null`；编码为有限且归一化的 1024 维向量。数量不代表真实病灶数，检测分数不代表恶性概率。上表包含加载开销，不等于热启动吞吐，显存值也不等于 `nvidia-smi` 中包含 CUDA 上下文的总占用。

另一次经过本地网关与 SSH 的 HTTP 实测：

- 本地上传与 DICOM 解析：2.57 秒。
- 去标识化体数据传输与检测：51.71 秒，其中 GPU 服务内检测 13.84 秒。
- 首个候选编码与传输：15.12 秒；检索请求与返回：1.21 秒。
- 完整测试约 70.67 秒。压缩体数据约 42.3 MB，网络传输是当前主要开销，不能将 GPU 的 12 秒宣称为页面端到端耗时。
- 空病例库返回 `NO_MATCH`，没有伪造病例、分数或引用。实际重排序模型通过独立调用验证；空库检索本身不会运行重排序。

## 联调与修正

- 修正小 ROI 只补边不放大的问题：改为等比例缩放到画布边界后补边。预处理版本升级为 `ct-nodule-roi-v2-axial3-lung1500-600-margin10mm-w06-fit512`，旧索引需重建。
- 补齐 MedImageInsight 的 `tenacity` 等依赖。
- 打包统一 LF，启动时兼容 Windows `.env` 的 CRLF，避免隐藏回车导致服务令牌不匹配。
- 25 项 Python 测试、80 项相关 Java 测试通过；远端 `pip check` 和本地／远端鉴权健康检查通过。
- 本地 AI 与 inspection 已启动；原有 Exam 资料／任务／预览及 Lab 工作台回归检查通过。非胸部 CT 调用病灶接口被正确拒绝。
- 当前数据库没有胸部 CT 订单，因此没有对真实订单执行导入、医生确认、采用和提交的端到端测试；这些约束已有单元测试覆盖。

部署期间工作区出现另一项设备管理改动及待迁移表字段。为保留原运行行为，inspection 部署包基于原运行包，仅合入病灶流程、ExamWorkflowService、入口扫描及其共享 AI 契约和配置；没有应用无关迁移。合入清单位于忽略提交的 `artifacts/lesion-deploy/inspection-overlay-entries.txt`。后续全量构建部署时需与其他改动的数据库迁移一起协调，不能将这份增量部署包视为整个工作区的构建。

本地旧镜像保留为 `cloudbrain-ai:before-lesion-20260922` 和 `cloudbrain-inspection:before-lesion-20260922`。当前 V30 表已存在，本次没有修改业务数据库结构。

## 启停与剩余工作

远端执行 `bash /root/cloudbrain-lesion/lesion-imaging/scripts/start-gpu.sh` 启动；当前进程通过 nohup 常驻，日志在 `/root/autodl-tmp/cloudbrain-gpu-service.log`。重启或关机再开机后需重新启动该进程。已启动时不要重复绑定端口。

本地以原 Compose 项目名启动：

```text
docker compose -p deploy --env-file deploy/.env -f deploy/docker-compose.yml -f deploy/docker-compose.lesion.yml --profile remote-gpu up -d --no-build lesion-gateway lesion-tunnel
```

GPU 节点保存镜像包含系统盘环境与代码，不包含数据盘上的权重、索引和资料，需要单独备份。

已建立一个小规模公开演示病例：TCIA LIDC-IDRI-0001。其完整 CT、QIICR SEG 与同病灶来源记录保存在本地忽略目录 `services/lesion-imaging/artifacts/lesion-corpus/`，浏览页为 `index.html`。该病例已用三维检测框与 SEG 标注做空间匹配（3D IoU 约 0.407），叠加图经技术核对后才进入索引；`clinicalReviewStatus=NOT_CLINICALLY_REVIEWED`，不表示临床医师签审。LIDC-IDRI-0001 先前也用于通路 smoke test，因此不能作为独立医学评价。

AutoDL 已激活病例索引快照 `16fd487145034b15a2d437196cabfe6e`。三例实际验证结果保存在
`verification-3.json`：1024 维 MedImageInsight 向量可检索到三例，查询患者被排除后返回另外两例；
患者隔离校验通过。结果仍只是技术检索与排序输出，不能说明跨病例相关性。换机只迁移了公开病例
资产和不含凭据的源码，模型权重仍在 AutoDL 数据盘。

2026-09-24 重跑的三例结果仍为 `MATCHED`，每例排除自身患者后保留 2 个候选。纯图像、BGE
和 RRF 联合排序均没有可评分的跨患者正例：当前评价集唯一正例是同一病例身份，而查询患者已
按设计排除，所以 `scorableQueryCount=0`、Recall@K 和 MRR 为 `null`。这验证了隔离逻辑，
不构成检索性能结论。

MONAI 的 LUNA/LIDC 训练来源和 MedImageInsight 的 LIDC 训练数据与此演示存在重叠，不能作为独立临床评价。检测 FROC、检索 Recall@K 和医生报告审核评价仍待开展。
