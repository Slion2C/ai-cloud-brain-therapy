# 前端 Worker 交接文档

> 更新时间：2026-06-22  
> 交接范围：患者端、医生端、检查医生、检验医生、药房、AI、通知、管理端。  
> 后端入口统一为 Gateway：`http://localhost:8080`。

## 1. 联调总入口

所有前端统一通过 Gateway 访问后端，不直接访问各业务服务端口。

| 项目 | 地址 |
||---|---|
| API 入口 | `http://localhost:8080` |
| Knife4j / Swagger | `http://localhost:8080/doc.html` |
| 患者端 | `http://127.0.0.1:5173` |
| 医生端 | `http://127.0.0.1:5174` |
| 管理端 | `http://127.0.0.1:4000` 或 Vite 实际端口 |

后端技术栈口径：

```text
Spring Cloud Gateway
Spring Security + JWT
Spring Data JPA
MySQL cloudbrain / cloudbrain_test
Flyway
Spring AI + RAG + Mock / 规则降级
SSE + WebSocket/STOMP
```

## 2. 统一响应格式

普通接口统一返回：

```json
{
  "code": 200,
  "message": "success",
  "data": {}
}
```

前端处理规则：

- `code === 200`：读取 `data`。
- `401`：清除当前端 token，跳转登录页。
- `403`：提示无权限。
- 其他错误：展示 `message`。

## 3. Token 与角色

请求头：

```http
Authorization: Bearer <token>
```

| 端 | 登录接口 | 建议本地存储 key |
|||---|---|---|
| 患者端 | `POST /api/patient/login` | `patientToken` |
| 医生端 | `POST /api/doctor/login` | `doctorToken` |
| 管理端 | `POST /api/admin/login` | `adminToken` |

演示账号：

| 账号 | 密码 | 角色 |
|||---|---|---|
| `patient001` | `123456` | 患者 |
| `doctor001` | `123456` | 门诊医生，当前绑定张明远 |
| `doctor002` | `123456` | 门诊医生，当前绑定呼吸内科张医生 |
| `exam001` | `123456` | 检查医生 |
| `lab001` | `123456` | 检验医生 |
| `pharmacy001` | `123456` | 药房管理员 |
| `admin` | `123456` | 系统管理员 |
| `ops001` | `123456` | 运维管理员 |
| `audit001` | `123456` | 审计管理员 |

## 4. Gateway 路由关系

| 前端路径 | 目标服务 | 说明 |
|||---|---|---|
| `/api/auth/**` | `auth-service` | 验证码 |
| `/api/patient/login`、`/api/patient/register`、`/api/patient/info` | `auth-service` | 患者认证与资料 |
| `/api/doctor/login` | `auth-service` | 医生登录 |
| `/api/department/**`、`/api/doctor/list`、`/api/doctor/workbench`、`/api/doctor/today-statistics`、`/api/registration/**`、`/api/patient/home/**` | `registration-service` | 科室、医生、挂号、医生工作台 |
| `/api/consultation/**`、`/api/medical-record/**` | `outpatient-service` | 问诊与病历 |
| `/api/prescription/**`、`/api/pharmacy/**` | `prescription-service` | 处方与药房 |
| `/api/exam-item/**`、`/api/lab-item/**`、`/api/exam-order/**`、`/api/lab-order/**`、`/api/exam-result/**`、`/api/lab-result/**` | `inspection-service` | 检查/检验 |
| `/api/ai/**`、`/api/triage/**`、`/api/health-advice/**` | `ai-service` | AI 分诊、健康建议、Function Calling |
| `/api/notifications/**`、`/ws/**` | `notification-service` | 通知、WebSocket |
| `/api/admin/login` | `auth-service` | 管理员登录 |
| `/api/admin/**` | `admin-service` | 管理端 facade 接口 |

## 5. 患者端接口

### 5.1 认证

#### 发送验证码

```http
POST /api/auth/captcha/send
```

请求示例：

```json
{
  "scene": "PATIENT_LOGIN",
  "receiver": "patient001",
  "deviceId": "browser-device-id"
}
```

#### 校验验证码

```http
POST /api/auth/captcha/verify
```

请求示例：

```json
{
  "captchaToken": "captcha-token",
  "captchaCode": "123456"
}
```

#### 患者注册

```http
POST /api/patient/register
```

请求字段：

```json
{
  "username": "patient001",
  "password": "123456",
  "name": "王小明",
  "phone": "13800000000",
  "age": 22,
  "gender": "男",
  "allergyHistory": "青霉素过敏",
  "pastHistory": "无重大既往史",
  "currentMedication": "无"
}
```

#### 患者登录

```http
POST /api/patient/login
```

请求字段：

```json
{
  "username": "patient001",
  "password": "123456",
  "captchaCode": "123456",
  "captchaToken": "captcha-token",
  "deviceId": "browser-device-id"
}
```

说明：

- `rememberPassword` 已废弃，不要再实现自定义记住密码。
- 前端使用浏览器原生 `autocomplete="username"`、`autocomplete="current-password"`。

#### 获取患者信息

```http
GET /api/patient/info
```

### 5.2 患者首页

```http
GET /api/patient/home/summary
```

用途：

- 首页待就诊挂号。
- 最近病历。
- 最近处方。
- 最近检查/检验结果。

### 5.3 AI 问诊与分诊

#### AI 多轮问诊

```http
POST /api/ai/consult/chat
```

请求字段：

```json
{
  "sessionId": "可为空，后端首次返回",
  "message": "我胸闷气短，伴心慌"
}
```

#### AI 多轮问诊流式接口

```http
POST /api/ai/consult/chat/stream
Accept: text/event-stream
```

请求体同 `/api/ai/consult/chat`。

#### 确认分诊

```http
POST /api/triage/consult
```

请求字段：

```json
{
  "draftTriageId": 1
}
```

#### 分诊结果详情

```http
GET /api/triage/result/{triageId}
```

#### 分诊历史

```http
GET /api/triage/history
```

### 5.4 科室、医生与挂号

```http
GET  /api/department/list
GET  /api/doctor/list
GET  /api/registration/queue-estimate
POST /api/registration/create
GET  /api/registration/list
GET  /api/registration/detail/{registrationId}
POST /api/registration/cancel
```

创建挂号请求字段：

```json
{
  "departmentId": 1,
  "doctorId": 1,
  "visitDate": "2026-06-22",
  "timeSlot": "09:00",
  "symptomDescription": "胸闷气短，伴心慌不适",
  "paymentMethod": "MOCK_PAY"
}
```

取消挂号请求字段：

```json
{
  "registrationId": 1
}
```

### 5.5 患者病历、处方、检查/检验结果

```http
GET /api/medical-record/list
GET /api/medical-record/detail/{recordId}
GET /api/prescription/list
GET /api/prescription/detail/{prescriptionId}
GET /api/exam-result/list
GET /api/exam-result/detail/{examId}
GET /api/lab-result/list
GET /api/lab-result/detail/{labId}
```

### 5.6 健康建议

```http
GET  /api/health-advice/latest
POST /api/ai/health-advice/generate
POST /api/ai/health-advice/generate/stream
```

健康建议流式接口使用 SSE 协议，`final` 事件返回完整建议结构。

## 6. 医生端接口

### 6.1 医生登录与工作台

```http
POST /api/doctor/login
GET  /api/doctor/workbench?roleId=doctor
GET  /api/doctor/today-statistics?roleId=doctor
```

医生登录请求字段：

```json
{
  "username": "doctor001",
  "password": "123456"
}
```

`roleId` 可选：

```text
doctor
exam
lab
pharmacy
```

### 6.2 门诊患者队列与详情

```http
GET /api/registration/doctor/list
GET /api/registration/doctor/detail/{registrationId}
```

患者详情会返回本次挂号的 `visitActions`，前端按钮必须按该字段渲染。

典型按钮规则：

| 状态 | 前端行为 |
|---|---|
| `PENDING` | 允许开始问诊 |
| `IN_PROGRESS` 且无正式病历 | 允许继续问诊 |
| `IN_PROGRESS` 且有正式病历 | 允许开检查、开检验、开处方、门诊确认 |
| `IN_PROGRESS` 且已有处方 | 不允许重复开方 |
| `COMPLETED` | 只读，仅允许查看 |

### 6.3 问诊与 AI 病历

```http
POST /api/consultation/save
POST /api/medical-record/generate
POST /api/medical-record/generate/stream
POST /api/medical-record/save
GET  /api/medical-record/doctor/list?patientId=1
GET  /api/medical-record/doctor/detail/{recordId}
```

保存问诊请求字段：

```json
{
  "registrationId": 1,
  "patientId": 1,
  "chiefComplaint": "胸闷气短，伴心慌不适",
  "presentIllness": "近 2 天活动后明显",
  "pastHistory": "无重大既往史",
  "physicalExam": "心率 78 次/分，律齐",
  "initialDiagnosis": "胸闷待查",
  "note": "建议完善心电图"
}
```

生成病历请求字段：

```json
{
  "consultationId": 1
}
```

保存正式病历请求字段：

```json
{
  "consultationId": 1,
  "chiefComplaint": "胸闷气短，伴心慌不适",
  "presentIllness": "近 2 天活动后明显",
  "pastHistory": "无重大既往史",
  "physicalExam": "生命体征平稳",
  "diagnosis": "胸闷待查",
  "treatmentAdvice": "建议完善心电图检查，必要时复诊",
  "aiGenerated": true
}
```

### 6.4 处方与 AI 审核

```http
POST /api/prescription/check
POST /api/prescription/check/stream
POST /api/prescription/create
GET  /api/prescription/doctor/detail/{prescriptionId}
```

处方审核请求字段：

```json
{
  "registrationId": 1,
  "patientId": 1,
  "diagnosis": "胸闷待查",
  "items": [
    {
      "drugName": "阿司匹林肠溶片",
      "specification": "100mg*30片",
      "dosage": "100mg",
      "frequency": "每日 1 次",
      "usageMethod": "口服",
      "quantity": "1",
      "notes": "饭后服用"
    }
  ]
}
```

创建处方请求字段在审核字段基础上补充：

```json
{
  "riskLevel": "低风险",
  "reviewResult": "审核通过",
  "reviewSuggestion": "处方整体合理，请结合患者实际情况确认。",
  "allowSubmit": true,
  "modelUsed": false,
  "mockUsed": true
}
```

前端规则：

- 高风险：禁用确认提交。
- 同一次挂号已有处方：显示查看处方，不显示开具处方。
- 创建处方不自动完成门诊，完成由门诊确认触发。

### 6.5 检查/检验申请

```http
GET  /api/exam-item/list
GET  /api/lab-item/list
POST /api/exam-order/create
POST /api/lab-order/create
GET  /api/exam-order/doctor/list?patientId=1
GET  /api/lab-order/doctor/list?patientId=1
GET  /api/exam-order/doctor/result-list?registrationId=1
GET  /api/lab-order/doctor/result-list?registrationId=1
```

创建检查申请请求字段：

```json
{
  "registrationId": 1,
  "patientId": 1,
  "itemIds": [1, 2],
  "clinicalDiagnosis": "胸闷待查",
  "purpose": "进一步明确病因",
  "remark": "必要时加急"
}
```

创建检验申请请求字段同上，`itemIds` 使用检验项目 ID。

### 6.6 门诊确认

```http
POST /api/registration/doctor/complete
```

请求字段：

```json
{
  "registrationId": 1
}
```

前端规则：

- 仅 `IN_PROGRESS` 且本次已有正式病历时允许门诊确认。
- 确认后状态变为 `COMPLETED`。
- `COMPLETED` 后患者详情只读。

## 7. 检查医生接口

账号：`exam001 / 123456`

```http
GET  /api/exam-order/exam-doctor/list
GET  /api/exam-order/exam-doctor/detail/{orderId}
POST /api/exam-order/exam-doctor/start
POST /api/exam-order/exam-doctor/complete
POST /api/exam-order/exam-doctor/ai-interpret
POST /api/exam-order/exam-doctor/ai-interpret/stream
```

完成检查请求字段：

```json
{
  "orderId": 1,
  "summary": "胸部 CT 未见明显异常",
  "abnormalFlags": "未见明显异常",
  "doctorInterpretation": "建议结合临床症状随访",
  "aiInterpretation": "AI 辅助解释内容，可由医生编辑",
  "remark": "检查完成"
}
```

状态流转：

```text
PENDING -> PROCESSING -> COMPLETED
```

## 8. 检验医生接口

账号：`lab001 / 123456`

```http
GET  /api/lab-order/lab-doctor/list
GET  /api/lab-order/lab-doctor/detail/{orderId}
POST /api/lab-order/lab-doctor/start
POST /api/lab-order/lab-doctor/complete
POST /api/lab-order/lab-doctor/ai-interpret
POST /api/lab-order/lab-doctor/ai-interpret/stream
```

完成检验请求字段：

```json
{
  "orderId": 1,
  "resultSummary": "血常规白细胞轻度升高",
  "abnormalFlags": "白细胞偏高",
  "doctorInterpretation": "提示可能存在感染或炎症反应，建议结合临床症状判断",
  "aiInterpretation": "AI 辅助解释内容，可由医生编辑",
  "remark": "检验完成"
}
```

状态流转：

```text
PENDING -> PROCESSING -> COMPLETED
```

## 9. 药房接口

账号：`pharmacy001 / 123456`

```http
GET  /api/pharmacy/dispense/list
POST /api/pharmacy/dispense/confirm
GET  /api/pharmacy/return/list
POST /api/pharmacy/return/confirm
GET  /api/pharmacy/inventory/list
PUT  /api/pharmacy/inventory/update
GET  /api/pharmacy/transaction/list
```

确认发药请求字段：

```json
{
  "prescriptionId": 1,
  "reason": "确认整张处方发药"
}
```

确认退药请求字段：

```json
{
  "prescriptionId": 1,
  "reason": "患者申请退药"
}
```

库存调整请求字段：

```json
{
  "inventoryId": 1,
  "stockQuantity": 100,
  "warningThreshold": 10,
  "remark": "手工调整库存"
}
```

处方状态：

```text
PENDING_DISPENSE -> DISPENSED -> RETURNED
```

## 10. AI Function Calling 调试接口

```http
POST /api/ai/function-call
```

允许角色：

- 门诊医生
- 管理员

请求字段：

```json
{
  "scene": "TRIAGE",
  "prompt": "患者胸闷气短，推荐科室和医生，并说明依据",
  "contextIds": {
    "patientId": 1,
    "registrationId": 1
  }
}
```

说明：

- 第一版工具为查询型工具。
- 不允许 AI 直接创建挂号、开方、确认门诊、发药。

## 11. 管理端接口

管理端除登录外均需要管理员 token：

```http
Authorization: Bearer <adminToken>
```

### 11.1 管理员登录

```http
POST /api/admin/login
```

请求字段：

```json
{
  "username": "admin",
  "password": "123456"
}
```

### 11.2 患者管理

```http
GET  /api/admin/users/patients
POST /api/admin/patient/save
POST /api/admin/patient/status
```

保存患者请求字段：

```json
{
  "patientId": 1,
  "username": "patient001",
  "password": "123456",
  "name": "王小明",
  "phone": "13800000000",
  "age": 22,
  "gender": "男",
  "allergyHistory": "青霉素过敏",
  "pastHistory": "无重大既往史",
  "currentMedication": "无"
}
```

启停患者请求字段：

```json
{
  "patientId": 1,
  "enabled": true
}
```

### 11.3 医生账号与管理员账号

```http
GET  /api/admin/users/doctors
POST /api/admin/doctor-account/save
POST /api/admin/doctor-account/status
GET  /api/admin/users/admins
```

保存医生账号请求字段：

```json
{
  "doctorAccountId": 1,
  "username": "doctor001",
  "password": "123456",
  "name": "张明远",
  "roleId": "doctor",
  "roleName": "门诊医生",
  "departmentName": "神经内科",
  "title": "主任医师",
  "linkedDoctorId": 1
}
```

启停医生账号请求字段：

```json
{
  "doctorAccountId": 1,
  "enabled": true
}
```

医生 `roleId`：

```text
doctor
exam
lab
pharmacy
```

### 11.4 科室、医生与排班管理

```http
GET  /api/admin/departments
POST /api/admin/department/save
POST /api/admin/department/status
GET  /api/admin/doctors
GET  /api/admin/schedules?doctorId=&dateFrom=&dateTo=
POST /api/admin/schedule/save
POST /api/admin/schedule/status
POST /api/admin/schedule/ai-generate
```

保存科室请求字段：

```json
{
  "departmentId": 1,
  "name": "呼吸内科",
  "description": "呼吸系统相关疾病诊疗"
}
```

科室启停请求字段：

```json
{
  "departmentId": 1,
  "enabled": true
}
```

保存排班请求字段：

```json
{
  "scheduleId": 1,
  "doctorId": 1,
  "scheduleDate": "2026-06-22",
  "timeSlot": "09:00",
  "totalQuota": 30,
  "leftQuota": 30,
  "enabled": true
}
```

排班启停请求字段：

```json
{
  "scheduleId": 1,
  "enabled": true
}
```

AI 生成排班请求字段：

```json
{
  "doctorId": 1,
  "startDate": "2026-06-22",
  "days": 7,
  "totalQuota": 30,
  "timeSlots": ["09:00", "14:00"]
}
```

### 11.5 检查/检验项目与药品库存管理

```http
GET  /api/admin/exam-items
GET  /api/admin/lab-items
GET  /api/admin/drugs
POST /api/admin/drug/save
POST /api/admin/drug/status
```

保存药品/库存请求字段：

```json
{
  "drugId": 1,
  "drugName": "阿司匹林肠溶片",
  "specification": "100mg*30片",
  "stockQuantity": 100,
  "warningThreshold": 10
}
```

药品启停请求字段：

```json
{
  "drugId": 1,
  "enabled": true
}
```

### 11.6 AI 日志、Prompt 与 AI 配置

```http
GET  /api/admin/ai-logs
GET  /api/admin/ai-prompts
POST /api/admin/ai-prompts/save
POST /api/admin/ai-prompts/status
GET  /api/admin/ai-config
POST /api/admin/ai-config/save
```

保存 Prompt 请求字段：

```json
{
  "id": 1,
  "scene": "HEALTH_ADVICE",
  "name": "健康建议 Prompt",
  "templateContent": "请根据患者资料生成健康建议：${content}",
  "version": "v1",
  "enabled": true
}
```

Prompt 启停请求字段：

```json
{
  "id": 1,
  "enabled": true
}
```

保存 AI 配置请求字段：

```json
{
  "rag": {
    "enabled": true,
    "syncOnStartup": false,
    "topK": 5
  },
  "llm": {
    "enabled": true,
    "baseUrl": "https://api.siliconflow.cn/v1",
    "apiKey": "真实 key",
    "model": "Qwen/Qwen2.5-72B-Instruct",
    "timeoutSeconds": 60
  },
  "embedding": {
    "baseUrl": "https://api.siliconflow.cn/v1",
    "apiKey": "真实 key",
    "model": "Qwen/Qwen3-Embedding-8B",
    "timeoutSeconds": 60
  },
  "chroma": {
    "baseUrl": "http://localhost:8000",
    "collectionName": "cloudbrain"
  }
}
```

注意：

- 前端不要回显真实 `apiKey`。
- 后端返回配置时会使用掩码字段。

### 11.7 RAG 文档管理

```http
GET  /api/admin/rag-documents
GET  /api/admin/rag-documents/{documentId}
GET  /api/admin/rag-documents/{documentId}/chunks
POST /api/admin/rag-documents/upload
POST /api/admin/rag-documents/{documentId}/status
POST /api/admin/rag-documents/{documentId}/resync
```

上传 RAG 文档：

```http
Content-Type: multipart/form-data
```

字段：

```text
file      必填，支持 txt / md
title     可选
docType   可选
scene     可选
version   可选
source    可选
keywords  可选
```

文档启停请求字段：

```json
{
  "enabled": true
}
```

切片列表返回字段重点：

```text
chunkId
documentId
chunkIndex
startOffset
endOffset
keywords
content
vectorStatus
vectorSyncedAt
errorMessage
```

### 11.8 疾病规则与检查/检验指标规则

```http
GET  /api/admin/disease-rules?keyword=
POST /api/admin/disease-rule/save
POST /api/admin/disease-rule/status
GET  /api/admin/indicator-rules?resultType=&keyword=
POST /api/admin/indicator-rule/save
POST /api/admin/indicator-rule/status
```

保存疾病规则请求字段：

```json
{
  "id": 1,
  "diseaseName": "呼吸道感染",
  "aliases": "感冒,上呼吸道感染",
  "departmentName": "呼吸内科",
  "symptomKeywords": "咳嗽,发热,咽痛",
  "riskLevel": "中风险",
  "dietAdvice": "清淡饮食，多饮水",
  "lifestyleAdvice": "注意休息，避免熬夜",
  "exerciseAdvice": "急性期减少剧烈运动",
  "medicationNotes": "遵医嘱用药",
  "followUpReminder": "症状加重及时复诊",
  "enabled": true
}
```

保存指标规则请求字段：

```json
{
  "id": 1,
  "resultType": "LAB",
  "itemName": "血常规",
  "indicatorName": "白细胞",
  "normalRange": "4-10 x10^9/L",
  "abnormalKeywords": "白细胞偏高,WBC升高",
  "riskLevel": "中风险",
  "explanation": "提示可能存在感染或炎症反应",
  "suggestion": "建议结合临床症状复查",
  "enabled": true
}
```

规则启停请求字段：

```json
{
  "id": 1,
  "enabled": true
}
```

### 11.9 通知模板与通知审计

```http
GET  /api/admin/notification-templates?keyword=
GET  /api/admin/notification-templates/{id}
POST /api/admin/notification-templates/save
POST /api/admin/notification-templates/status
GET  /api/admin/notification-audit?receiverType=&messageType=&status=&deliveryStatus=&keyword=
```

保存通知模板请求字段：

```json
{
  "id": 1,
  "messageType": "EXAM_RESULT_COMPLETED",
  "receiverType": "PATIENT",
  "sceneName": "检查结果完成通知",
  "titleTemplate": "检查结果已完成",
  "contentTemplate": "${content}",
  "templateEnabled": true,
  "websocketEnabled": true,
  "sseEnabled": true,
  "remark": "患者端检查结果提醒"
}
```

模板状态请求字段：

```json
{
  "id": 1,
  "templateEnabled": true,
  "websocketEnabled": true,
  "sseEnabled": true
}
```

通知审计筛选字段：

```text
receiverType
messageType
status
deliveryStatus
keyword
```

## 12. SSE 流式协议

流式接口统一使用：

```http
POST
Accept: text/event-stream
Authorization: Bearer <token>
```

事件类型：

| event | 含义 |
|---|---|
| `start` | 开始生成 |
| `delta` | 分段文本 |
| `final` | 完整结构化结果 |
| `error` | 错误信息 |
| `done` | 流结束 |

前端实现建议：

- `delta`：用于逐段展示。
- `final`：用于填充最终表单、审核结果或建议卡片。
- `done`：结束 loading。
- 如果连接异常但已收到 `final`，按成功处理。
- 如果连接异常且未收到 `final`，回退同步接口。

当前流式接口：

```http
POST /api/ai/consult/chat/stream
POST /api/medical-record/generate/stream
POST /api/prescription/check/stream
POST /api/exam-order/exam-doctor/ai-interpret/stream
POST /api/lab-order/lab-doctor/ai-interpret/stream
POST /api/ai/health-advice/generate/stream
```

## 13. WebSocket 通知

WebSocket 地址：

```text
ws://localhost:8080/ws/notifications
```

使用 STOMP。

连接时携带：

```http
Authorization: Bearer <token>
```

订阅：

```text
/user/queue/notifications
```

客户端发送：

```text
/app/notifications/read
/app/notifications/ack
/app/notifications/ping
```

REST 兜底：

```http
GET  /api/notifications
POST /api/notifications/{notificationId}/read
GET  /api/notifications/stream
```

前端规则：

- 登录后连接 WebSocket。
- 退出登录时断开。
- 收到通知后按 `id` 去重。
- 收到后发送 ACK。
- WebSocket 断开时不影响主业务，使用 REST 通知列表兜底。

## 14. 状态枚举

挂号状态：

```text
PENDING       待就诊
IN_PROGRESS   就诊中
COMPLETED     已完成
CANCELLED     已取消
```

检查/检验申请状态：

```text
PENDING       待处理
PROCESSING    处理中
COMPLETED     已完成
CANCELLED     已取消
```

处方状态：

```text
PENDING_DISPENSE  待发药
DISPENSED         已发药
RETURNED          已退药
```

通知投递状态：

```text
PENDING
DELIVERED
ACKED
FAILED
```

风险等级：

```text
高风险
中风险
低风险
未评估
```

## 15. 数据库交接口径

前端 worker 不需要直接操作数据库，但需要理解数据归属和状态来源。

数据库：

| 环境 | 数据库 |
||---|---|
| 运行库 | `cloudbrain` |
| 测试库 | `cloudbrain_test` |

Flyway 迁移脚本位置：

```text
backend/admin-service/src/main/resources/db/migration
```

主要表与服务归属：

| 服务 | 表 |
|---|---|
| `auth-service` | `patient`、`doctor_account`、`admin_account` |
| `registration-service` | `department`、`doctor`、`doctor_schedule`、`registration` |
| `outpatient-service` | `consultation_record`、`medical_record` |
| `prescription-service` | `prescription`、`prescription_item`、`pharmacy_inventory`、`pharmacy_transaction` |
| `inspection-service` | `exam_item`、`lab_item`、`exam_order`、`lab_order`、`exam_result`、`lab_result` |
| `ai-service` | `triage_session`、`triage_message`、`triage_result`、`ai_call_log`、`ai_prompt_template`、`rag_knowledge`、`rag_document`、`rag_chunk`、`ai_provider_config`、`disease_rule`、`clinical_indicator_rule` |
| `notification-service` | `notification_message`、`notification_template` |
| `admin-service` | 管理端 facade，不直接拥有跨业务表；Flyway 迁移脚本统一放在 admin-service |

## 16. 前端页面与接口对应

### 患者端

| 页面 | 主要接口 |
|---|---|
| 登录/注册 | `/api/patient/login`、`/api/patient/register`、`/api/auth/captcha/**` |
| 首页 | `/api/patient/home/summary` |
| AI 分诊 | `/api/ai/consult/chat/stream`、`/api/triage/consult`、`/api/triage/result/{triageId}` |
| 挂号 | `/api/department/list`、`/api/doctor/list`、`/api/registration/create` |
| 挂号记录 | `/api/registration/list`、`/api/registration/detail/{registrationId}` |
| 病历 | `/api/medical-record/list`、`/api/medical-record/detail/{recordId}` |
| 处方 | `/api/prescription/list`、`/api/prescription/detail/{prescriptionId}` |
| 检查/检验结果 | `/api/exam-result/list`、`/api/lab-result/list` |
| 健康建议 | `/api/health-advice/latest`、`/api/ai/health-advice/generate/stream` |

### 医生端

| 页面 | 主要接口 |
|---|---|
| 登录 | `/api/doctor/login` |
| 工作台 | `/api/doctor/workbench`、`/api/doctor/today-statistics` |
| 患者列表 | `/api/registration/doctor/list` |
| 患者详情 | `/api/registration/doctor/detail/{registrationId}` |
| 问诊记录 | `/api/consultation/save` |
| AI 病历 | `/api/medical-record/generate/stream`、`/api/medical-record/save` |
| 病历首页 | `/api/medical-record/doctor/list`、`/api/medical-record/doctor/detail/{recordId}` |
| 开具处方 | `/api/prescription/check/stream`、`/api/prescription/create` |
| 检查申请 | `/api/exam-item/list`、`/api/exam-order/create` |
| 检验申请 | `/api/lab-item/list`、`/api/lab-order/create` |
| 门诊确认 | `/api/registration/doctor/complete` |
| 检查结果 | `/api/exam-order/doctor/result-list` |
| 检验结果 | `/api/lab-order/doctor/result-list` |

### 检查/检验/药房角色

| 角色 | 页面 | 主要接口 |
||---|---|---|
| 检查医生 | 检查申请处理 | `/api/exam-order/exam-doctor/list`、`/api/exam-order/exam-doctor/start`、`/api/exam-order/exam-doctor/complete` |
| 检验医生 | 检验申请处理 | `/api/lab-order/lab-doctor/list`、`/api/lab-order/lab-doctor/start`、`/api/lab-order/lab-doctor/complete` |
| 药房管理员 | 发药/退药/库存/流水 | `/api/pharmacy/**` |

### 管理端

| 页面 | 主要接口 |
||---|---|
| 登录 | `/api/admin/login` |
| 首页概览 | `/api/admin/users/patients`、`/api/admin/users/doctors`、`/api/admin/departments`、`/api/admin/drugs`、`/api/admin/ai-logs` |
| 患者管理 | `/api/admin/users/patients`、`/api/admin/patient/save`、`/api/admin/patient/status` |
| 医生账号管理 | `/api/admin/users/doctors`、`/api/admin/doctor-account/save`、`/api/admin/doctor-account/status` |
| 科室管理 | `/api/admin/departments`、`/api/admin/department/save`、`/api/admin/department/status` |
| 排班管理 | `/api/admin/doctors`、`/api/admin/schedules`、`/api/admin/schedule/save`、`/api/admin/schedule/status`、`/api/admin/schedule/ai-generate` |
| 药品/库存管理 | `/api/admin/drugs`、`/api/admin/drug/save`、`/api/admin/drug/status` |
| 检查/检验项目 | `/api/admin/exam-items`、`/api/admin/lab-items` |
| 知识库 Prompt | `/api/admin/ai-prompts`、`/api/admin/ai-prompts/save`、`/api/admin/ai-prompts/status` |
| RAG 文档 | `/api/admin/rag-documents/**` |
| 规则库 | `/api/admin/disease-rules`、`/api/admin/indicator-rules` |
| AI 配置 | `/api/admin/ai-config`、`/api/admin/ai-config/save` |
| 通知模板 | `/api/admin/notification-templates`、`/api/admin/notification-templates/save`、`/api/admin/notification-templates/status` |
| 通知审计 | `/api/admin/notification-audit` |

