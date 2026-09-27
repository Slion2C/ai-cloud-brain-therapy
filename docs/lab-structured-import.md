# Lab 标准 Excel／CSV 导入

本版接收 LIS 导出的数据经整理后的标准模板。尚未连接真实医院 LIS，不含申请下发、仪器连接、HL7／FHIR、审核回写或归档报告更正流程。五类项目共用导入通路，由订单确定项目，患者不得仅按姓名匹配。

## 文件与模板

支持 `.xlsx`、UTF-8 `.csv`，单文件1字节至10MB、1–200项指标。Excel 仅单工作表，不接受宏、外部链接、公式或错误单元格；旧 `.xls` 不支持。模板单元格预设文本格式，CSV 使用 UTF-8 BOM。未检测指标删除整行，不能补默认结果或参考范围。

从当前订单下载对应模板，保持表头及列顺序，每行重复相同报告元数据：

| 字段 | 填写规则 |
| --- | --- |
| patientId / orderNo / profile | 当前系统患者ID、申请单号、五类配置代码，必须与当前订单完全匹配 |
| sourceSystem / reportId / reportVersion | 来源系统、来源报告编号、正整数版本；来源系统内报告编号须唯一 |
| specimenId / sampleType | 标本编号及类型，必填；一个文件只能有一次采样 |
| collectedAt / timing / method | 真实采样时间、采样条件、检测方法；未知采样时间或方法留空，不伪造 |
| reviewStatus / reviewedAt | 必须为 REVIEWED，并填写来源审核时间；DRAFT、WITHDRAWN、空值等不得导入 |
| sourceCode / name / valueType | 原指标代码、名称、NUMERIC 或 QUALITATIVE；自动映射仅接受当前项目的标准代码 |
| rawValue / unit / referenceText / reportedFlag | 原始结果、原单位、原参考范围及报告异常标记，保留小数、比较符与阳性等级 |

时间使用北京时间 `YYYY-MM-DD HH:mm:ss`，不能在未来；审核时间不早于已知采样时间。timing 使用 `UNKNOWN`、`FASTING`、`RANDOM`、`POSTPRANDIAL_2H`、`OGTT_0H`、`OGTT_1H`、`OGTT_2H`。缺采样时间或血糖条件未知会警示，不进入精确比较。结果缺失保留为缺项，导入后需说明原因并核对。参考范围原文保留，不自动解析或补上下界，需医生核对后录入。

血常规分类百分比与绝对值分开；尿液试纸／镜检与不同计量方式分开；总／直接胆红素分开；尿素／尿素氮分开；eGFR 仅录入已有结果；血糖不同采样条件不混合。模板只提供指标目录，不提供通用医学阈值。

## 操作与版本

下载模板 → 填写并选择文件 → 检查逐行问题 → 明确未知指标映射或保留自定义 → 查看原指标并确认替换 → 逐项核对。原代码和原值不会被映射修改。无法解析的格式直接拒绝；可解析但身份／审核校验失败的文件保留 INVALID 预览。

同一来源报告及版本按内容摘要判重，重复请求返回已导入记录，不重置当前草稿。同版本内容不同、旧于已接收版本、来源报告已关联其他订单均拒绝。已有指标须明确确认替换，医生报告文字保留；所有导入指标初始未核对，患者身份初始未确认。来源审核与本系统确认独立。新版导入使旧确认与非归档 AI 任务失效。已归档订单拒绝覆盖。

V28 新增 `lab_import_batch`，保留原文件、原始解析、来源元数据、文件／内容摘要及操作者审计。原文件以 LONGBLOB 留存，须随数据库备份，不作为图像附件预览。指标来源为 `LIS_IMPORT`，引用为 `lis:{importId}:{row}`，服务端验证患者、订单、已导入状态及原始行。医生更正保留来源及更正前后数据。历史报告可回查导入来源，未映射指标不参与趋势。

## 接口

均位于 `/api/lab-order/lab-doctor`，使用已有 lab 医生权限：

- `GET import-template?profile=…&format=xlsx|csv`：下载模板。
- `POST orders/{id}/imports/preview`：multipart 字段 `file`，返回持久化预览及逐行问题。
- `GET orders/{id}/imports`：最近30条记录，刷新可恢复。
- `GET orders/{id}/imports/{importId}`：来源、原始行、状态及审计。
- `POST orders/{id}/imports/{importId}/confirm`：`{version,replaceConfirmed,mappings:[{row,code}]}`，空 code 表示明确选择自定义。返回 `{importId,duplicate,workspace}`。

结构化解析不调用模型。确认后复用原有 `cloudbrain_lab` RAG、实际引用校验和文本模型。未来真实 LIS 推送／查询需单独配置医院编号与厂商协议，复用导入后的核对与版本流程。

## 部署及验证

打包 admin、inspection、AI 后运行 `python scripts/deploy-exam-local.py`，先执行 V28 再启动新服务。不能仅重启旧镜像。

`python scripts/verify-lab-import.py` 使用独立合成患者及订单，验证五类 CSV／Excel、来源审核、患者归属、重复／冲突版本、并发幂等、替换确认、任务失效、伪造来源拒绝和手工归档，最后清理测试数据。不会调用模型或传输既有患者数据。

后端单测涵盖文件损坏、非UTF-8、行数／大小限制、公式拒绝、缺失时间、未知映射、原值保留和来源更正审计。前端测试涵盖映射与替换确认、错误保留、草稿恢复及外院报告切换。医学效果评价与页面截图验收单独记录，不以解析或组件测试替代。

2026-09-21 本地验证：V28 迁移成功；五类项目均通过真实 CSV／Excel 导入、来源冲突拒绝、并发确认仅写入一次、新版本替换及手工归档。原值包含 `<0.010` 和 `++`，未发生转换；原医生文字保留，旧任务变为 STALE。测试数据已清理。Lab / Exam 后端相关测试20套件、141项通过；Lab 前端12项通过，类型检查和医生端生产构建通过。当前环境无可连接浏览器，桌面／窄屏截图验收尚未完成；真实医院 LIS 和医学效果评价均不属于这些技术测试的结论。
