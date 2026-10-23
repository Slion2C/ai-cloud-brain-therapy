# Lab 检验工作区首版

首版为可核对的教学辅助流程。资料抄录、医学评价和医生终审分别处理，不声称具备自动诊断能力。

## 入口与工作流

- `/lab-workbench`：待检验、检验中、已完成及全部；服务端搜索、计数和分页。
- `/lab-orders/:id/result`：采样信息、报告预览、结构化指标、人工核对、AI 草稿和最终报告。
- `/lab-patient-archive`：同一患者 ID 的历史报告、原始附件与单指标趋势。
- `/lab-comparison?previous=…&current=…`：选定两次检验和共同指标后发起 AI 对比。

旧检验列表跳转新工作台，旧共用结果地址按 lab 登录角色跳转。Exam 结果页只请求 Exam，不再先请求 Exam 后回退 Lab。

结构化导入／手工录入 → 保存草稿 → 逐项核对及确认患者身份 → 确认本次数据 → 生成草稿 → 确认保留内容 → 采用及编辑 → 提交。外院报告通过辅助视图上传识别。完全手工完成不触发模型请求。

图片/PDF 单文件 50 MB；明确选择不超过 24 张／页，每批最多 6 张。服务端读取独立 `lab-attachments` 桶内的封存附件并传入真实图片内容。来源格式为 `attachmentId:page`，对比指标来源格式为 `orderId:metricId`。PDF 按页预览、渲染并保留页码。

结果页沿用 Exam 的卡片、字体变量、1.1∶0.9 列宽及 1200px 响应式断点。默认左侧为采样信息、可滚动指标表、异常／待核对筛选及近90天同指标趋势；右侧为确认状态、AI 草稿、医生报告及提交。左侧的“外院报告”视图保留拖拽上传、原页预览和图像识别；切换视图不卸载指标状态。导入确认期间锁定编辑，避免异步结果覆盖未保存的修改。长表格、趋势列表及草稿各自滚动，草稿保留左右翻页。

标准 Excel／CSV 导入使用 V28 迁移，详细模板、接口及版本规则见 [结构化导入说明](lab-structured-import.md)。当前是文件导入，不表示已经连接真实医院 LIS。

## 五类配置

### CBC

白细胞分类百分比与绝对计数分开映射；名称相似不合并。保留 WBC、RBC、HGB、红细胞指数、PLT 等实际结果，不根据单项异常推断病原或血液病。

### Urinalysis

区分试纸与镜检、定性与定量；`/HPF` 与 `/μL` 不直接换算。阴性、弱阳性和阳性等级原样保存，不转换为连续数值。目录之外的定量尿蛋白等先保存为自定义指标，不能错误映射到定性试纸项目。

### Liver

ALT、AST、总胆红素、直接胆红素、白蛋白、总蛋白、ALP、GGT 分别保存，不推断肝炎病因。

### Renal

肌酐、尿素、尿素氮、尿酸分开记录。只抄录已有报告的 eGFR，不自行计算或自动判断慢性肾病分期。

### Glucose

保留空腹、随机、餐后 2 小时或 OGTT 各时间点。采样条件不同或未知时不能生成前后变化结论；单次数值不能自动确诊糖尿病。采样日期输入与未来日期校验使用北京时间。

共同约束：原始结果文本始终保留；`<`、`>` 和定性结果不计算精确差值；系统高低标记仅用于已核对的精确数值、单位和明确闭区间。没有经审核的本实验室危急值规则，不产生危急值判断或通知。

## RAG 与模板

向量集合为 `cloudbrain_lab`，场景为 `LAB_CBC`、`LAB_URINALYSIS`、`LAB_LIVER_FUNCTION`、`LAB_RENAL_FUNCTION`、`LAB_GLUCOSE`。按场景、启用状态、来源和版本过滤后，合并关键词与语义结果，最多 5 个片段。使用真实 chunkId 回查，模板单独加载。无 Exam 或分诊知识兜底。

V27 初始化五类工作流程规则和五份空槽模板，来源明确标记本文件，类型为 `WORKFLOW_POLICY` 和 `REPORT_TEMPLATE`；它们不是临床诊断指南。首版没有伪造来源、默认参考阈值或随访间隔。额外医学建议必须有实际引用的 `GUIDELINE` 片段支持；规则、术语和空模板不能支持这类建议。

经审核的实验室规范应通过管理端导入，填写正确场景、来源、版本、适用人群／标本／方法并启用。历史版本停用后不能进入新的检索结果。`NO_MATCH`、`DISABLED`、`UNAVAILABLE` 状态保留，手工处理始终可用。

公开参考资料已用于核对术语和局限性，尚未作为本实验室诊断规范启用：

- MedlinePlus [Complete Blood Count](https://medlineplus.gov/lab-tests/complete-blood-count-cbc/)：CBC 与分类计数的范围，单一结果需结合临床。
- MedlinePlus [Liver Function Tests](https://medlineplus.gov/lab-tests/liver-function-tests/)：项目组成与解释背景。
- MedlinePlus [Creatinine Test](https://medlineplus.gov/lab-tests/creatinine-test/)：肌酐检查背景，未引入 eGFR 计算公式。
- MedlinePlus [Blood Glucose Test](https://medlineplus.gov/lab-tests/blood-glucose-test/)：不同采样条件和准备要求。
- MedlinePlus [How to Understand Your Lab Results](https://medlineplus.gov/lab-tests/how-to-understand-your-lab-results/)：使用报告自身的参考范围、单位和实验室条件。

以上为公开教育资料，访问日期 2026-09-21；不替代经审核的临床规范或本实验室规则。

### Templates

结果摘要：[已确认指标]；异常解读：[有依据的事实]；建议：[适用规范和完整条件]；局限：[采样／单位／方法／参考范围缺口]；引用：[实际来源和版本]。空槽不补正常或估算值。

## 版本与归档

V26 添加 profile code、工作草稿、Lab 独立附件、持久化任务及结果快照；V27 添加确认历史及初始流程知识。指标以结构化 JSON 保存，最终报告保留不可变快照和采用任务 ID，兼容原摘要字段。

订单行锁、工作草稿版本和任务版本共同防止覆盖与重复完成。资料、指标、采样或范围变化使旧任务失效；最终提交在事务内再次校验任务归属、确认、采用及指纹。确认历史保存医生、时间、版本及数据快照；任务审计保留输入数据、确认、编辑、取消、采用和最终归档动作。

异步队列 2 个工作线程、8 个排队位置。失败、取消及服务重启中断不保存模拟报告。取消后即使上游模型稍后返回，也不会将结果置为成功。

手工草稿保存到服务端，未同步数据按医生／订单保存在 sessionStorage。服务器版本较新时明确选择本地稿或服务器稿，不静默覆盖。退出登录和提交成功清理本地稿；采用撤销会恢复采用前内容。旧完成接口要求 `dataVersion`，旧 `aiInterpretation` 文本被拒绝，旧 AI 解读接口退出工作流。

趋势按采样时间排列，只连接相同标准代码、标本、单位、采样条件和已知方法的记录。方法不同／未知仅并列展示，缺采样时间不进入精确趋势。历史自由文本报告标记未结构化，不能伪装成趋势数据。查看历史或生成比较不修改已完成报告。

## API

前缀：`/api/lab-order/lab-doctor`，需要有效 lab 医生角色。

| 方法 / 路径 | 用途 |
| --- | --- |
| GET `workbench` | status、keyword、page、size，返回分页订单和计数 |
| GET `catalog/{profile}` | 标准指标目录，无默认参考区间 |
| GET `orders/{id}` | 订单、工作草稿、附件及最终结果 |
| POST `orders/{id}/start` | 开始待检验订单 |
| POST `orders/{id}/draft` | `{version,data}`，保存结构化及手工内容 |
| POST `orders/{id}/confirm` | `{version}`，逐项核对后确认数据 |
| POST `orders/{id}/attachments` | 上传签名，限 mime 和大小 |
| POST `orders/{id}/attachments/{aid}/confirm` | 核验并封存上传对象 |
| GET / DELETE `orders/{id}/attachments/{aid}/preview` / `…/{aid}` | 来源预览／删除，核验订单与患者归属 |
| POST `orders/{id}/tasks` | ANALYSIS / REPORT / COMPARISON，含 version 和明确选择 |
| GET `orders/{id}/tasks` / `tasks/{id}` | 刷新恢复任务；返回阶段、版本及服务器已等待秒数 |
| POST `tasks/{id}/confirm` / `edit` / `cancel` / `apply` | 核对、撤销、取消及采用 |
| GET `patients` / `patients/{id}/results` | 患者及历史分页，30/90/180/365/0 天 |
| GET `orders/{id}/related` / `compare` / `patients/{id}/trend` | 关联候选、可比性、指标趋势 |
| POST `orders/{id}/complete` | `{version,acceptedDraftId,draftVersion,acceptedComparisonId,comparisonVersion}` |

对比创建必须包含 `correspondenceConfirmed:true`、previousOrderId 和共同指标 codes；服务器独立校验同患者、同项目、真实采样先后及可比性。不能仅凭前端勾选跳过校验。

## 本地部署与复验

在 backend 目录打可执行包：

```powershell
mvn -pl inspection-service,ai-service,admin-service -am package spring-boot:repackage '-Dtest=Lab*,Exam*' '-Dsurefire.failIfNoSpecifiedTests=false' -q
```

在仓库根目录：

```powershell
python scripts/deploy-exam-local.py
python scripts/verify-lab-workflow.py
python scripts/verify-lab-workflow.py --synthetic
python scripts/verify-lab-workflow.py --with-model
python scripts/verify-lab-import.py
python scripts/generate-lab-evaluation.py --output ../lab-evaluation-fixtures
```

部署脚本先运行 admin 的 V26–V28 Flyway 迁移，再更新 inspection 和 AI。前端开发入口 `http://127.0.0.1:5174/lab-workbench`。只编译源码或重启旧 Docker 镜像不会加载新控制器。

曾出现工作台 500：旧 inspection 镜像没有新控制器，`NoResourceFoundException` 被通用异常处理误报成 500。已补真正的 404 处理，并同步新镜像和迁移。另有三条旧测试订单关联已删除的医生，列表保留并标记缺失，禁止未经关联修复的最终提交；不会自动换成其他医生。

联调另发现任务读取的并发竞争：先加载任务实体，再等待订单锁，会缓存后台线程更新前的实体版本，锁升级时触发乐观锁异常。现改为先读取不可变的订单关联字段，锁定订单后才加载任务实体及最新版本；已补锁顺序回归测试并通过实际异步识别、报告、对比链路。

### 2026-09-21 实测记录

- 用户报告的 5174 前端代理工作台接口已返回 HTTP 200，四种状态的列表总数与计数一致。
- Lab / Exam 后端相关测试共 18 个套件、126 项通过；前端相关组件、组合函数及草稿恢复共 90 项通过，类型检查及医生端／管理端生产构建通过。
- `verify-lab-workflow.py --with-model` 完整通过：五类项目、10 份结构化归档、纯手工不调用 AI、旧版本拒绝、跨患者附件拦截、25 页 PDF 超限拒绝、页码预览、确认后采用、重复采用幂等、并发完成只成功一次。
- 真实硅基流动模型仅处理合成资料：单页识别约 8.1 秒，RAG 报告约 6.1 秒，前后对比约 4.1 秒。这是一次轮询观测耗时，不是性能保证或医学评价。
- 未提供参考范围时，模型允许返回空的异常解读；保留真实摘要和局限，不再把合法空字符串误报成格式错误，也不补造正常结论。
- 临时患者、订单、附件、任务及通知在测试结束后清理；既有患者资料未发送至模型。

## 验收边界

合成脚本使用独立临时患者，执行五类手工提交、确认版本、历史、趋势、并发完成及错误归属校验；可选真实模型模式仅发送合成报告，完成后清理。固定生成器提供五类 × 正常样式／异常样式／低质量／缺项／来源冲突共 25 张测试图，以及 3 页和 25 页 PDF。这里的“正常样式”只表示无打印异常标记，不代表医学正常。

技术验证与医学评价分开：这些合成样例用于小数、单位、来源、缺失、比较符、流程和引用测试；临床识别正确性、关键遗漏、诊断一致性仍需医生用经审核样例逐项评价。未通过医学效果评价前，不发布诊断准确率。浏览器截图验收受当前环境无可连接浏览器限制，不能将组件测试当作视觉验收通过。
