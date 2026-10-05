# 胸部 CT 肺结节 RAG 实施说明

## 已接入的链路

`OrderResultView` 的胸部 CT 订单增加 DICOM 模式，普通附件和其他检查保留原流程。新模式提供双栏固定高度查看器、序列选择、窗宽窗位、切片滚动、缩放、拖框、三维坐标编辑、候选核对、逐病灶相似病例和分页草稿。手工测量值与检测框尺寸分开，未检出不等于正常。

本地 Python 网关保存 DICOM 原件和体数据，Java 校验当前订单／角色／版本。检索链路在本地完成 ROI 编码、FAISS、BGE/RRF、患者排除和证据撤销校验；远程节点仅按 `evidenceId` 返回已匹配历史 ROI。检测阶段仍可把经医生核对的去标识化体数据发送到远程 GPU。部署默认关闭 `LESION_ENABLED`，无网关／模型时明确失败，不回退模拟结果。

检测使用固定版本 MONAI 3D RetinaNet；输出三维框，mask 为 null。根据原序列仿射矩阵映射候选框。MedImageInsight 编码每病灶 1–3 张轴位代表图，双尺度融合，归一化 FAISS 精确检索，逐病灶 Top50/Top20/Top3，病例级置信度加权 RRF。编码模型在同阶段的批次间复用，检测及重排前释放，避免每批重复加载；权重首次与文件变化时校验 SHA256。

既有 `ExamWorkflowService` 接受服务端核验后的 DICOM 所见，复用任务查询、报告生成、采用与最终提交。指南报告先使用既有 RAG 及适用条件校验；病例视觉对比和文本组织分别调用内部接口，单次调用只触发一个云模型请求，避免两个120秒请求叠加超过内部超时。

## 数据和接口

新增迁移 `V30__exam_lesion_workflow.sql`，保存订单对应的导入资料、当前序列、核对状态、病灶修订、检索快照、分析任务桥接和审计历史。原始文件和本地检索快照在本地网关持久卷；远程影像库只保存历史 ROI 资源。现有 final report 继续保存采用的 AI 任务 ID，任务结果保存实际引用与证据类型。

接口前缀：`/api/exam-order/exam-doctor/ai/{orderId}/lesions`。

| 方法／后缀 | 行为 |
|---|---|
| GET 根路径 | 恢复当前资料、候选、确认版本、阶段和错误 |
| POST `/import` | multipart `files`，批量 DICOM／ZIP；本地解析 |
| POST `/select` | `version, seriesId, patientConfirmed, pixelsReviewed` |
| GET `/series/{id}/slices/{index}` | 0开始切片序号，`width,center`；返回实际 PNG |
| POST `/detect` | `version`；持久化入队，真实三维检测 |
| POST `/confirm` | `version,lesions`；校验三维框、保留原检测分数，记录医生更正 |
| POST `/retrieve` | `version`；只接受确认所见，实际图像编码／检索／重排 |
| GET `/cases/{lesionId}` | 逐病灶病例 ROI、原文、来源、证据等级 |
| POST `/cancel` | `version`；撤销确认与报告，停止采用在途任务结果 |

既有 `/tasks/{id}/report`、`/adopt`、最终完成接口继续使用原参数。任务响应增加 `sourceType=DICOM|ATTACHMENTS`；引用增加 `docType=CASE` 以及 `evidenceId/historicalCaseId/historicalLesionId/evidenceType`，病例引用的 `chunkId=null`，不混用知识片段ID。

本地 DICOM 限制：上传2GB、展开4GB、2000实例，像素容量上限512×512×2000。支持常规单帧轴位CT，拒绝倾斜、不连续、缺校准、混合患者或重复实例；不同序列分组供选择，不拼成同一体积。不能解码的压缩像素明确报错。完整序列不受原有24张截图上限影响。

## 版本、权限与失败

- 所有前端接口先验证启用的 exam 医生和订单类型；序列必须存在于当前订单的导入记录。归档订单只读。
- 上传、选序列、调整 ROI 或取消使旧任务过期。三维框变化后来源标为医生，不允许客户端伪造检测分数。确认所见不可通过旧图片核对接口改写。
- 当前订单锁串行化编辑、采用和最终提交。生成后再次核验版本，采用及最终提交再次检查历史证据启用状态。
- 单实例Java调度器1线程、队列8；GPU进程1 worker，互斥推理。部署多副本前需要共享任务租约，当前不支持多实例调度。
- 取消是逻辑取消：已经进入CUDA/远端HTTP的计算可能继续，但结果不会写回或采用。重启将进行中任务标为失败，保留资料供重新发起，不自动重试无限循环。
- 识别／编码／检索异常不清空医生所见；医生仍可手工完成。报告任务总耗时边界30分钟，单次传输与模型也有限时。
- `/retrieve` 的响应带 `retrievalExecutionLocation=LOCAL`；历史 ROI 带 `imageSource=REMOTE_LIBRARY`。远程影像库不可用且 `LESION_LIBRARY_REQUIRED=true` 时不生成不完整证据卡片。
- 原件不外发，DICOM标签不进入GPU请求。所有切片像素身份检查由医生明确确认，系统不能仅凭 BurnedInAnnotation=NO 自动保证安全。

## 病例与部署

见 [服务部署说明](../services/lesion-imaging/README.md)。AutoDL 使用基础 Miniconda 镜像，运行安装脚本；可保存系统盘镜像复用环境，数据盘另备份。可上传压缩包由 `python scripts/package-lesion-autodl.py` 生成，不包含令牌、权重、患者资料。

从 TCIA 官方下载 LIDC DICOM/XML 后，本地导入并执行检测 smoke。`scripts/prepare_lidc_candidates.py` 根据 SOP UID 和三维 IoU 生成待审核匹配，保留不同读者评分，不把评分转换成病理。输出没有默认审核人，因此不能直接入库。审核后由 `lesion.cli build-index` 使用同一编码管线创建完整快照；`revoke` 即时撤销，`activate` 回滚索引，不恢复撤销证据。

本次未租赁服务器、未获取带真实审核记录的模型权重，也未下载／核验 LIDC 临床病例。真实 GPU 加载、多模态调用、端到端耗时及医学效果仍待实机验收，不能依据单元测试宣称医学性能。

## 验收

Python 自动测试覆盖空间排序、HU、左右坐标、缺校准、混合患者、重复实例、ZIP安全、多尺度归一化、独立病灶召回、撤销和版本隔离、网关认证与外发字段。
Java 测试覆盖角色／归档／序列归属／过期版本、检测分数防篡改、像素核对、旧报告失效、引用校验、重启失败，以及原有exam确认和手工提交。
前端测试覆盖禁用服务、未确认不能检索、低置信度显示、旧草稿撤销、编辑缓存、只读归档、进度和原有exam流程。

真实数据固定评估集按患者划分：正常、单结节、多结节、极小低置信度、低质量、不完整序列、来源冲突各至少一个审核病例。比较无RAG／整图RAG／单ROI／多ROI方案；检测报告FROC敏感度和每扫描假阳性，检索报告有人工相关性标注的Recall@K，报告统计关键遗漏、无依据内容和专家评分。样本ID、标注、分组、模型／索引版本及训练重叠必须随结果保存；未填实际样本前不报分数，不直接套用英文RadGraph评价中文文本。
