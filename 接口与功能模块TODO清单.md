# 接口与功能模块 TODO 清单

> 更新时间：2026-06-22  
> 说明：本清单按项目计划书、系统设计文档和当前工程状态整理。`[x]` 表示已完成基础能力或已完成当前阶段要求；`[ ]` 表示后续仍需开发、联调或增强。

## 1. 基础架构与工程能力

- [x] Maven 多模块后端工程：`registry-service`、`config-service`、`gateway-service`、8 个业务服务与 `common-service-lib`
- [x] Spring Cloud Gateway 统一入口，前端统一访问 `http://localhost:8080`
- [x] Gateway 本地启动 CORS 与直连路由兜底配置
- [x] `business-service` 已退出父工程构建模块和 Gateway 运行路由，源码仅保留为废弃参考
- [x] Eureka 注册中心基础接入
- [x] Config Server 基础接入，本地 `config-repo` 提供配置
- [x] Config Server 未启动时本地默认 JWT / 内部签名配置兜底
- [x] Gateway JWT 前置鉴权
- [x] Gateway 角色粗粒度路径拦截：患者、门诊医生、检查医生、检验医生、药房、管理员
- [x] Gateway 向下游服务透传可信认证头与内部签名头
- [x] 各业务服务保留 Spring Security / JWT 细粒度校验
- [x] 各业务服务关闭自身 CORS，由 Gateway 统一处理跨域
- [x] MySQL 运行库 `cloudbrain`
- [x] MySQL 测试库 `cloudbrain_test`
- [x] Flyway 数据库版本管理
- [x] JPA `ddl-auto=validate`
- [x] Knife4j / Swagger3 接口文档基础接入
- [x] Docker Compose 提供可选 MySQL 启动方式
- [x] AGENTS.md 协作规范已建立
- [x] 完整业务微服务拆分第一阶段：新增 `common-service-lib` 与 8 个独立业务服务模块骨架
- [x] 认证服务第一阶段拆分：`auth-service` 承接患者、医生、管理员登录、验证码入口
- [x] Gateway 认证路径路由到 `auth-service`
- [x] 完整业务微服务业务迁移：AI、通知、挂号、门诊、处方、检查检验、管理端业务已从 `business-service` 迁移到独立服务
- [x] 服务间 HTTP DTO 调用基础与内部签名校验：`common-service-lib` 统一签名头、`/internal/**` 校验、核心服务最小内部 DTO API
- [x] Typed internal client 基础层：`AuthInternalClient`、`RegistrationInternalClient`、`OutpatientInternalClient`、`PrescriptionInternalClient`、`InspectionInternalClient`、`AiInternalClient`、`NotificationInternalClient`
- [x] `notification-service` 跨域 Repository 兼容包物理清理：仅保留通知、模板、WebSocket/SSE/Redis、JWT 解析和通用配置
- [x] `registration-service` 患者首页摘要跨域读取改造：最近病历、处方、检查/检验摘要已改为 internal DTO Client
- [x] `registration-service`、`outpatient-service`、`prescription-service`、`inspection-service` 无引用管理端复制包物理删除
- [x] `registration-service`、`outpatient-service`、`prescription-service`、`inspection-service` 无引用健康建议复制包物理删除
- [x] `outpatient-service` 跨域 Repository 兼容依赖物理清理：问诊/病历保留本领域 Repository，挂号权限、患者/医生账号、检查结果上下文和 AI 病历生成均改为 internal DTO Client
- [x] `registration-service` 跨域 Repository 兼容依赖物理清理：医生工作台、患者队列、患者详情、门诊确认改为通过 outpatient/prescription/inspection/notification/auth internal DTO Client 聚合，服务扫描和仓储扫描已收窄到挂号、科室、医生领域
- [x] `prescription-service` 跨域 Repository 兼容依赖物理清理：处方、药房保留本领域 Repository，挂号权限、正式病历状态、患者/医生账号、通知创建改为 internal DTO Client，服务扫描和仓储扫描已收窄到处方/药房领域
- [x] `inspection-service` 跨域 Repository 兼容依赖物理清理：检查/检验保留本领域 Repository，患者摘要、挂号权限、AI 解读、通知创建改为 internal DTO Client，服务扫描和仓储扫描已收窄到检查/检验领域
- [x] `ai-service` 跨域 Repository 兼容依赖物理清理：Function Calling、健康建议、分诊医生推荐、病历/处方 AI 内部能力改为 internal DTO Client 或 AI 自有服务，非 AI 领域复制包已物理删除，服务扫描和仓储扫描已收窄到 AI/RAG/Prompt/规则库/triage
- [x] `admin-service` 管理端 facade 跨域 Repository 兼容依赖物理清理：用户、医生、科室、排班、药品、检查/检验项目、Prompt、RAG、规则库、通知模板和通知审计管理操作均改为 internal DTO Client，跨领域复制包已物理删除
- [x] Config Server 远程 Git 仓库化与生产环境配置加密：支持 `CONFIG_PROFILE=native/git`、远程 Git 配置仓库、环境变量敏感配置注入与 Config Server `{cipher}` 加密
- [ ] 数据库回滚脚本与生产发布迁移流程
- [ ] 生产环境密钥轮换与服务间 mTLS

## 2. 患者端模块

### 2.1 患者认证模块

- [x] 患者登录：`POST /api/patient/login`
- [x] 患者注册：`POST /api/patient/register`
- [x] 发送验证码：`POST /api/auth/captcha/send`
- [x] 校验验证码：`POST /api/auth/captcha/verify`
- [x] JWT 登录态维护
- [x] 旧记住密码接口与 `patient_remember_password` 表清理：已删除兼容接口、实体、Repository、Service、Gateway 白名单，并通过 Flyway 删除旧表
- [x] 密码使用 BCrypt 存储
- [x] 患者端登录页接入真实后端
- [x] 记住密码生产级安全方案：避免返回可还原密码，改为更安全的浏览器凭据方案

### 2.2 患者首页与个人信息模块

- [x] 首页概览：`GET /api/patient/home/summary`
- [x] 首页聚合待就诊挂号、最近病历、最近处方、最近检查/检验结果
- [x] 查询个人信息：`GET /api/patient/info`
- [x] 修改个人信息：`PUT /api/patient/info`
- [x] 健康趋势：`GET /api/patient/health-trend`
- [x] 空数据与加载失败状态处理
- [x] 患者端首页导航栏中文乱码修复

### 2.3 AI 智能分诊模块

- [x] 多轮问诊聊天：`POST /api/ai/consult/chat`
- [x] 分诊确认：`POST /api/triage/consult`
- [x] 分诊结果查询：`GET /api/triage/result/{triageId}`
- [x] `sessionId` 标识一次多轮问诊会话
- [x] 固定字段采集：症状、持续时间、年龄、性别、病史、过敏、用药、发热、疼痛等级
- [x] RAG 数据库关键词兜底
- [x] Mock / 规则库降级
- [x] 推荐科室、推荐医生、风险等级、AI 分析依据、注意事项返回
- [x] 前端年龄段、发热按钮输入映射修复
- [ ] 真实 LLM Key 连通与效果验收
- [ ] 真实 Embedding + Chroma 向量召回验收

### 2.4 科室医生与挂号模块

- [x] 科室列表：`GET /api/department/list`
- [x] 医生列表：`GET /api/doctor/list`
- [x] 排队估算：`GET /api/registration/queue-estimate`
- [x] 创建挂号：`POST /api/registration/create`
- [x] 挂号详情：`GET /api/registration/detail/{registrationId}`
- [x] 挂号记录：`GET /api/registration/list`
- [x] 取消挂号：`POST /api/registration/cancel`
- [x] 动态排队估算接入医生叫号间隔规则
- [x] 支付方式仅做模拟展示
- [ ] 地图导航 SDK 接入

### 2.5 患者病历、处方、检查/检验结果模块

- [x] 病历列表与详情：`GET /api/medical-record/list`、`GET /api/medical-record/detail/{recordId}`
- [x] 处方列表与详情：`GET /api/prescription/list`、`GET /api/prescription/detail/{prescriptionId}`
- [x] 检查结果列表与详情：`GET /api/exam-result/list`、`GET /api/exam-result/detail/{examId}`
- [x] 检验结果并入患者端检查/检验结果页展示
- [x] 模拟同步检查结果：`POST /api/exam-result/mock-sync`
- [x] 患者端检查/检验结果从后端真实数据读取
- [ ] 报告 PDF、影像附件、检验附件上传与预览

### 2.6 生活与 Diet 推荐模块

- [x] 最新健康建议：`GET /api/health-advice/latest`
- [x] AI / Mock 生成健康建议：`POST /api/ai/health-advice/generate`
- [x] 饮食建议、生活方式建议、运动建议、用药注意事项、复诊提醒展示
- [x] 页面不提供历史推荐列表
- [x] 管理端健康建议 Prompt 配置
- [x] 更细粒度疾病/检查指标规则库

## 3. 医生端模块

### 3.1 医生认证与工作台模块

- [x] 医生登录：`POST /api/doctor/login`
- [x] 医生工作台：`GET /api/doctor/workbench`
- [x] 今日统计：`GET /api/doctor/today-statistics`
- [x] 医生账号独立于可挂号医生表
- [x] 角色支持：门诊医生、检查医生、检验医生、药房管理员
- [x] 工作台数据从后端接口读取
- [x] `doctor001` 已绑定张明远医生账号
- [x] `doctor002` 已绑定呼吸内科张医生账号
- [ ] 工作台最近患者、待办任务在所有角色下进一步业务化细化

### 3.2 患者队列与患者详情模块

- [x] 医生今日患者队列：`GET /api/registration/doctor/list`
- [x] 医生患者详情聚合：`GET /api/registration/doctor/detail/{registrationId}`
- [x] 患者详情展示患者资料、挂号信息、AI 分诊结果、历史病历、历史处方
- [x] 高风险患者醒目标记
- [x] 当前患者上下文折叠菜单：患者详情、问诊记录、病历首页
- [x] 患者详情按钮按本次就诊阶段渲染
- [ ] 更完整的患者搜索、排序、筛选体验

### 3.3 问诊与 AI 病历模块

- [x] 保存问诊记录：`POST /api/consultation/save`
- [x] 生成 AI / Mock 病历草稿：`POST /api/medical-record/generate`
- [x] 保存正式病历：`POST /api/medical-record/save`
- [x] 保存问诊后挂号状态进入 `IN_PROGRESS`
- [x] 保存正式病历后停留当前页，并提供开具处方入口
- [x] 病历首页移除“返回问诊记录页”按钮
- [ ] 病历修正、作废、版本历史

### 3.4 处方与 AI 审核模块

- [x] 处方审核：`POST /api/prescription/check`
- [x] 创建处方：`POST /api/prescription/create`
- [x] 医生处方详情：`GET /api/prescription/doctor/detail/{prescriptionId}`
- [x] 规则识别青霉素过敏、高风险相互作用
- [x] 同一次挂号只允许一张正式处方
- [x] 处方创建后不自动完成门诊，门诊完成由门诊确认触发
- [ ] 真实药品库、真实相互作用库、药品说明书知识库

### 3.5 检查/检验模块

- [x] 检查/检验基础数据建设：检查项目、检验项目、检查申请、检验申请
- [x] 门诊医生开立检查申请：`POST /api/exam-order/create`
- [x] 门诊医生开立检验申请：`POST /api/lab-order/create`
- [x] 检查医生处理检查申请：`GET /api/exam-order/exam-doctor/list`、`POST /api/exam-order/exam-doctor/start`、`POST /api/exam-order/exam-doctor/complete`
- [x] 检验医生处理检验申请：`GET /api/lab-order/lab-doctor/list`、`POST /api/lab-order/lab-doctor/start`、`POST /api/lab-order/lab-doctor/complete`
- [x] 检查/检验 AI 或规则解读
- [x] 门诊医生检查结果查看：`GET /api/exam-order/doctor/result-list`
- [x] 门诊医生检验结果查看：`GET /api/lab-order/doctor/result-list`
- [x] 患者端检查/检验结果回流
- [ ] 真实影像系统对接
- [ ] 真实 LIS 系统对接
- [ ] 检查/检验报告 PDF 或附件上传

### 3.6 门诊确认模块

- [x] 门诊确认接口：`POST /api/registration/doctor/complete`
- [x] 门诊确认页面改为读取真实挂号队列中的 `IN_PROGRESS` 患者
- [x] 门诊确认后挂号状态变为 `COMPLETED`
- [x] 完成后患者详情进入只读状态
- [ ] 门诊退回、补录、撤销完成流程

### 3.7 药房模块

- [x] 待发药处方查询：`GET /api/pharmacy/dispense/list`
- [x] 确认发药：`POST /api/pharmacy/dispense/confirm`
- [x] 可退药处方查询：`GET /api/pharmacy/return/list`
- [x] 确认退药：`POST /api/pharmacy/return/confirm`
- [x] 库存列表与调整：`GET /api/pharmacy/inventory/list`、`PUT /api/pharmacy/inventory/update`
- [x] 药房流水：`GET /api/pharmacy/transaction/list`
- [x] 发药扣减库存、退药回补库存、库存调整生成流水
- [ ] 批号、效期、厂家、拆零发药管理

## 4. 管理端模块

- [x] 管理员账号初始化：`admin`、`ops001`、`audit001`
- [x] 管理端认证与权限基础预留
- [x] AI 配置、Prompt 模板、AI 调用日志数据表基础
- [x] 管理端登录与真实页面联调
- [x] 用户管理、医生管理、科室管理、排班管理、药品管理
- [x] 知识库管理（Prompt 模板查询）、AI 日志查询、系统配置页面
- [x] 管理端 RAG 文档上传、切片、向量化接口与页面
- [x] 管理端 Embedding 模型配置页面与接口
- [x] 管理端通知模板配置与通知审计查询
- [x] 管理端健康建议 Prompt 配置
- [x] 管理端疾病规则与检查/检验指标规则库维护

## 5. AI / RAG / 通知能力

- [x] RAG 轻量知识表与关键词兜底
- [x] RAG 文档表、切片表和管理端上传维护能力
- [x] Chroma 可选向量检索能力预留
- [x] Spring AI ChatClient / EmbeddingModel 适配层
- [x] Function Calling 查询型工具调用基础能力
- [x] AI 调用日志 `ai_call_log`
- [x] Prompt 模板 `ai_prompt_template`
- [x] 通知消息表 `notification_message`
- [x] SSE 通知兜底保留
- [x] WebSocket 双向实时通知基础能力
- [x] 真实模型 Function Calling 效果验证
- [x] 流式输出 SSE / WebSocket 展示
- [x] AI SSE 流式接口正常关闭与患者端读流兜底
- [x] 医生端 AI 病历 / 处方审核 / 检查检验解读流式读取增加 final 兜底与同步接口回退
- [x] Gateway 放行医生端病历生成 / 处方审核流式接口，修复 `/api/medical-record/generate/stream` 403
- [x] WebSocket 集群广播、消息重试、离线补偿
- [x] 管理端通知模板配置

## 6. 文档与质量

- [x] `MySQL部署说明.md` 已按 MySQL / Flyway / Gateway 架构更新
- [x] `接口与功能模块TODO清单.md` 已修复为可读中文
- [x] `未完成事项.md` 已修复为可读中文
- [x] `AGENTS.md` 已加入任务开始前阅读项目计划书与系统设计文档、任务完成后更新 TODO 与未完成事项的规则
- [x] 后端 `business-service,gateway-service` 回归测试失败项已修复并通过
- [x] 项目内核心文档按当前 Gateway / MySQL / AI / 三端真实联调状态统一更新
- [x] 补充前端 worker 交接文档：患者端、医生端、检查/检验、药房、AI、通知、管理端接口与数据库状态口径
- [x] 补充管理端前端 worker 交接内容：`/api/admin/**` 登录、用户、医生、科室、排班、药品、RAG、Prompt、规则库、通知模板、通知审计
- [ ] 补充完整 Postman / Apifox 集合
- [ ] 补充系统设计文档中的数据库 ER 图、核心类图、时序图最终版
- [ ] 补充完整演示脚本：患者端、医生端、检查医生、检验医生、药房、管理端
- [ ] 补充自动化测试覆盖率说明

