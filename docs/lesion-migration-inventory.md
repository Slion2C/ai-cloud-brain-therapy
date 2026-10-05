# 肺结节换机资产清单

复核日期：2026-09-23。

## 已迁移到当前工作区

- 不含凭据的 `services/lesion-imaging` 服务、测试和 AutoDL 启动脚本。
- `docs/lesion-demo-corpus.md`、`docs/lesion-autodl-validation.md`、排序评价说明和模型来源记录。
- Git 忽略目录 `services/lesion-imaging/artifacts/lesion-corpus/` 中的三例派生体数据、去标识元数据、检测结果、`reviewed-cases-3.json`、`verification-3.json`、患者隔离 `evaluation-set.json` 和 `ranking-run-3.json`。
- `ranking-report-3.json`、`ranking-report-3-current.json`：在 AutoDL 验证环境生成的三种排序对比结果。

## AutoDL 上仍存在

- `/root/autodl-tmp/cloudbrain-lesion/models/`：检测器、MedImageInsight 和 BGE 权重以及 `manifest.json`。
- `/root/autodl-tmp/cloudbrain-lesion/data/corpus/`：当前索引快照
  `16fd487145034b15a2d437196cabfe6e`、FAISS 文件和证据目录。
- `/root/cloudbrain-lesion/lesion-imaging/`：远端运行代码副本。

## 需要后续补齐或确认

## 检索迁回本地后的边界

- 本地网关现在负责病灶 ROI 裁剪、MedImageInsight 编码、本地 FAISS、BGE/RRF、患者排除和证据撤销校验；`/retrieve` 不再调用远程 `/gpu/encode` 或 `/gpu/retrieve`。
- 远程节点通过 `LESION_ROLE=library` 在 8098 提供受控 `/library/evidence/{evidenceId}`，只返回已启用证据的历史 ROI；不接受文件路径，也不执行排序。
- `scripts/sync_library_snapshot.py` 仅同步 `records.json`、`index.faiss` 和可选撤销目录，并删除本地记录中的 `roiImage`；因此本地索引是检索副本，远程仍是历史影像库。
- 检测端口 8097 与影像库端口 8098 分离。当前检测仍可由远程 GPU 执行；迁移本地检测模型不属于本次检索迁移。

- 本次 AutoDL 数据盘盘点只发现 `.npy/.json/.npz` 派生文件，未发现原始 CT、DICOM
  SEG/SR ZIP。旧机原目录 `E:\ai云脑诊疗\ai-cloud-brain-therapy` 不在当前挂载范围，
  因此不能假设原始下载包已经迁移；若需可复现来源校验，应从旧机或 TCIA/QIICR 重新取得
  并记录 SHA-256。
- 2026-09-24 从当前网络访问 TCIA NBIA API 超时；新增病例下载和来源核验尚未完成，不能
  使用现有派生数组、模型输出或模拟数据扩充病例库。
- `services/lesion-imaging/artifacts/` 已加入 `.gitignore`，迁移大文件不会污染工作区提交。
- AutoDL 复核时 GPU 空闲、GPU 服务未运行。启动前需重新检查 `.env` 和模型摘要；凭据不能写入
  本清单、代码或交接文档。
