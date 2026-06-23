# 前端 Worker 交接文档

> 更新时间：2026-06-23  
> 交接对象：负责患者端、医生端、管理端页面与接口联调的前端 worker。  
> 后端统一入口：`http://localhost:8080`。  
> 本文按角色大类分为：患者端、医生端、管理端。医生端内部包含门诊医生、检查医生、检验医生、药房管理员四种登录角色。

## 1. 联调总入口

| 项目 | 地址 |
|---|---|
| API Gateway | `http://localhost:8080` |
| Knife4j / Swagger | `http://localhost:8080/doc.html` |
| 患者端 | `http://127.0.0.1:5173` |
| 医生端 | `http://127.0.0.1:5174` |
| 管理端 | `http://127.0.0.1:5175` 或 Vite 实际端口 |

所有前端请求都走 Gateway，不直连后端微服务端口。

## 2. 统一响应与错误处理

普通 JSON 接口统一响应：

```json
{
  "code": 200,
  "message": "success",
  "data": {}
}
```

前端只消费 `data`。建议处理规则：

| HTTP / code | 前端处理 |
|---|---|
| `200` | 使用 `data` 渲染 |
| `400` | 表单参数错误，展示 `message` |
| `401` | token 失效或未登录，清理当前端登录态并跳转登录页 |
| `403` | 角色不允许访问，展示无权限 |
| `404` | 数据不存在，展示空态 |
| `409` | 状态冲突，例如重复开方、已完成后再次操作 |
| `500` | 后端异常，展示通用错误并保留重试按钮 |

需要登录的接口统一请求头：

```http
Authorization: Bearer <token>
```

## 3. Token、账号与角色

| 端 | 登录接口 | 本地存储建议 key |
|---|---|---|
| 患者端 | `POST /api/patient/login` | `patientToken` |
| 医生端 | `POST /api/doctor/login` | `doctorToken` |
| 管理端 | `POST /api/admin/login` | `adminToken` |

演示账号：

| 账号 | 密码 | 角色 |
|---|---|---|
| `patient001` | `123456` | 患者 |
| `doctor001` | `123456` | 门诊医生，当前绑定张明远 |
| `doctor002` | `123456` | 门诊医生，当前绑定呼吸内科张医生 |
| `exam001` | `123456` | 检查医生 |
| `lab001` | `123456` | 检验医生 |
| `pharmacy001` | `123456` | 药房管理员 |
| `admin` | `123456` | 系统管理员 |
| `ops001` | `123456` | 运维管理员 |
| `audit001` | `123456` | 审计管理员 |

## 4. SSE 流式协议

流式接口统一使用 `POST + fetch`，不要用原生 `EventSource`，因为需要携带 JWT Header。

```http
POST <stream-api>
Accept: text/event-stream
Authorization: Bearer <token>
```

事件类型：

| event | 含义 | 前端处理 |
|---|---|---|
| `start` | 开始生成 | 开启 loading |
| `delta` | 分段文本 | 追加显示 |
| `final` | 完整结构化结果 | 填充最终表单、审核结果或建议卡片 |
| `error` | 错误信息 | 展示错误，可回退同步接口 |
| `done` | 流结束 | 关闭 loading |

如果连接异常但已经收到 `final`，按成功处理；如果未收到 `final`，回退同步接口或提示重试。

## 5. WebSocket 通知

WebSocket 地址：

```text
ws://localhost:8080/ws/notifications
```

使用 STOMP。连接时携带：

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

前端规则：

- 登录后连接 WebSocket，退出登录时断开。
- 收到通知后按 `id` 或 `eventId` 去重。
- 收到通知后发送 ACK。
- WebSocket 失败不影响主流程，使用 REST 通知列表兜底。

## 6. 患者端 API

患者端统一使用 `patientToken`。无 token 的接口只有注册、登录和验证码。

### 6.1 POST /api/auth/captcha/send

- 用途：发送验证码，患者登录页使用。
- Token：不需要。
- 请求字段：

```json
{
  "phone": "13800000000"
}
```

- 响应字段 `data`：

```json
{
  "captchaToken": "CAPTCHA-xxx",
  "expiresInSeconds": 300,
  "mockCode": "123456"
}
```

### 6.2 POST /api/auth/captcha/verify

- 用途：校验验证码。
- Token：不需要。
- 请求字段：

```json
{
  "captchaToken": "CAPTCHA-xxx",
  "code": "123456"
}
```

- 响应字段 `data`：

```json
{
  "verified": true
}
```

### 6.3 POST /api/patient/register

- 用途：患者注册。
- Token：不需要。
- 请求字段：

```json
{
  "username": "13800000000",
  "password": "123456",
  "name": "王小明",
  "phone": "13800000000",
  "gender": "男",
  "age": 22,
  "allergyHistory": "青霉素过敏",
  "pastHistory": "无重大既往史",
  "currentMedication": "无"
}
```

- 响应字段 `data`：

```json
{
  "patientId": 1,
  "username": "13800000000",
  "name": "王小明",
  "enabled": true
}
```

### 6.4 POST /api/patient/login

- 用途：患者登录。
- Token：不需要。
- 请求字段：

```json
{
  "username": "patient001",
  "password": "123456",
  "captchaToken": "CAPTCHA-xxx",
  "captchaCode": "123456"
}
```

- 响应字段 `data`：

```json
{
  "token": "patient-jwt",
  "patient": {
    "id": 1,
    "username": "patient001",
    "name": "王小明",
    "gender": "男",
    "age": 22,
    "phone": "138****5678",
    "allergyHistory": "青霉素过敏",
    "pastHistory": "无重大既往史",
    "currentMedication": "无"
  }
}
```

### 6.5 GET /api/patient/info

- 用途：获取当前患者资料。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
{
  "id": 1,
  "username": "patient001",
  "name": "王小明",
  "gender": "男",
  "age": 22,
  "phone": "138****5678",
  "allergyHistory": "青霉素过敏",
  "pastHistory": "无重大既往史",
  "currentMedication": "无"
}
```

### 6.6 PUT /api/patient/info

- 用途：修改当前患者资料。
- Token：`patientToken`。
- 请求字段：

```json
{
  "name": "王小明",
  "gender": "男",
  "age": 22,
  "phone": "13800000000",
  "allergyHistory": "青霉素过敏",
  "pastHistory": "无重大既往史",
  "currentMedication": "无"
}
```

- 响应字段 `data`：

```json
{
  "id": 1,
  "name": "王小明",
  "phone": "13800000000",
  "allergyHistory": "青霉素过敏",
  "pastHistory": "无重大既往史",
  "currentMedication": "无"
}
```

### 6.7 GET /api/patient/home/summary

- 用途：患者首页聚合摘要。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
{
  "patientName": "王小明",
  "pendingRegistrationCount": 1,
  "latestRegistration": {
    "registrationId": 1,
    "departmentName": "呼吸内科",
    "doctorName": "张医生",
    "queueNo": "A001",
    "status": "PENDING",
    "statusText": "待就诊"
  },
  "latestMedicalRecord": {
    "recordId": 1,
    "diagnosis": "胸闷待查",
    "visitTime": "2026-06-23 10:00"
  },
  "latestPrescription": {
    "prescriptionId": 1,
    "prescriptionNo": "RX202606230001",
    "status": "PENDING_DISPENSE"
  }
}
```

### 6.8 GET /api/patient/health-trend

- 用途：患者健康趋势。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "date": "2026-06-23",
    "metricName": "血压",
    "metricValue": "120/80",
    "unit": "mmHg",
    "status": "NORMAL"
  }
]
```

### 6.9 POST /api/ai/consult/chat

- 用途：AI 分诊同步接口。
- Token：`patientToken`。
- 请求字段：

```json
{
  "sessionId": "triage-session-1",
  "message": "胸闷气短 2 天，伴心悸",
  "answers": [
    {
      "question": "是否发热？",
      "answer": "无发热"
    }
  ]
}
```

- 响应字段 `data`：

```json
{
  "reply": "建议优先选择呼吸内科或心内科进一步评估。",
  "draftTriageId": 1,
  "recommendedDepartment": "呼吸内科",
  "recommendedDoctor": "张医生",
  "riskLevel": "中风险",
  "evidence": "命中胸闷、气短关键词",
  "modelUsed": false,
  "mockUsed": true,
  "ragHit": true
}
```

### 6.10 POST /api/ai/consult/chat/stream

- 用途：AI 分诊流式接口。
- Token：`patientToken`。
- 请求字段：同 `POST /api/ai/consult/chat`。
- 响应字段：SSE 事件；`final` 事件的 `data` 字段如下。

```json
{
  "reply": "建议优先选择呼吸内科进一步评估。",
  "draftTriageId": 1,
  "recommendedDepartment": "呼吸内科",
  "recommendedDoctor": "张医生",
  "riskLevel": "中风险",
  "modelUsed": false,
  "mockUsed": true
}
```

### 6.11 POST /api/triage/consult

- 用途：确认 AI 分诊草稿，生成正式分诊结果。
- Token：`patientToken`。
- 请求字段：

```json
{
  "draftTriageId": 1
}
```

- 响应字段 `data`：

```json
{
  "triageId": 1,
  "patientId": 1,
  "departmentName": "呼吸内科",
  "doctorName": "张医生",
  "riskLevel": "中风险",
  "chiefComplaint": "胸闷气短 2 天",
  "confirmed": true
}
```

### 6.12 GET /api/triage/result/{triageId}

- 用途：查询分诊结果详情。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：

```text
triageId: 分诊结果 ID
```

- Query 参数：无。
- 响应字段 `data`：

```json
{
  "triageId": 1,
  "chiefComplaint": "胸闷气短 2 天",
  "recommendedDepartment": "呼吸内科",
  "recommendedDoctor": "张医生",
  "riskLevel": "中风险",
  "basis": "胸闷、气短、心悸",
  "attention": "如胸痛加重或呼吸困难，请及时急诊。"
}
```

### 6.13 GET /api/department/list

- 用途：挂号页科室列表。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "id": 1,
    "name": "呼吸内科",
    "description": "呼吸系统相关疾病诊疗",
    "enabled": true
  }
]
```

### 6.14 GET /api/doctor/list

- 用途：挂号页医生列表。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
departmentId: 可选，科室 ID
```

- 响应字段 `data`：

```json
[
  {
    "doctorId": 1,
    "name": "张医生",
    "departmentId": 1,
    "departmentName": "呼吸内科",
    "title": "副主任医师",
    "specialty": "呼吸系统疾病",
    "available": true,
    "queueCount": 3,
    "estimatedWaitMinutes": 30,
    "timeSlots": ["09:30", "10:00"]
  }
]
```

### 6.15 GET /api/registration/queue-estimate

- 用途：挂号前排队估算。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
doctorId: 医生 ID
visitDate: 就诊日期，如 2026-06-23
timeSlot: 就诊时间段，如 09:30
```

- 响应字段 `data`：

```json
{
  "doctorId": 1,
  "queueCount": 3,
  "estimatedWaitMinutes": 30,
  "available": true
}
```

### 6.16 POST /api/registration/create

- 用途：创建挂号。
- Token：`patientToken`。
- 请求字段：

```json
{
  "doctorId": 1,
  "departmentId": 1,
  "visitDate": "2026-06-23",
  "visitTime": "09:30",
  "paymentMethod": "SELF_PAY",
  "triageId": 1
}
```

- 响应字段 `data`：

```json
{
  "registrationId": 1,
  "registrationNo": "REG202606230001D01",
  "patientId": 1,
  "patientName": "王小明",
  "doctorId": 1,
  "doctorName": "张医生",
  "departmentName": "呼吸内科",
  "queueNo": "A001",
  "status": "PENDING",
  "statusText": "待就诊",
  "visitDate": "2026-06-23",
  "visitTime": "09:30"
}
```

### 6.17 GET /api/registration/detail/{registrationId}

- 用途：患者端挂号详情。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：

```text
registrationId: 挂号 ID
```

- Query 参数：无。
- 响应字段 `data`：

```json
{
  "registrationId": 1,
  "registrationNo": "REG202606230001D01",
  "departmentName": "呼吸内科",
  "doctorName": "张医生",
  "queueNo": "A001",
  "status": "PENDING",
  "statusText": "待就诊",
  "visitDate": "2026-06-23",
  "visitTime": "09:30",
  "clinicRoom": "门诊楼 3 层 301 诊室"
}
```

### 6.18 GET /api/registration/list

- 用途：患者端挂号记录列表。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "registrationId": 1,
    "registrationNo": "REG202606230001D01",
    "departmentName": "呼吸内科",
    "doctorName": "张医生",
    "queueNo": "A001",
    "status": "PENDING",
    "statusText": "待就诊",
    "visitDate": "2026-06-23",
    "visitTime": "09:30"
  }
]
```

### 6.19 POST /api/registration/cancel

- 用途：取消挂号。
- Token：`patientToken`。
- 请求字段：

```json
{
  "registrationId": 1
}
```

- 响应字段 `data`：

```json
{
  "registrationId": 1,
  "status": "CANCELLED",
  "statusText": "已取消"
}
```

### 6.20 GET /api/medical-record/list

- 用途：患者端病历列表。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "recordId": 1,
    "registrationId": 1,
    "chiefComplaint": "胸闷气短",
    "diagnosis": "胸闷待查",
    "doctorName": "张明远",
    "departmentName": "神经内科",
    "visitTime": "2026-06-23 10:00",
    "aiGenerated": true,
    "doctorConfirmed": true
  }
]
```

### 6.21 GET /api/medical-record/detail/{recordId}

- 用途：患者端病历详情。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：

```text
recordId: 病历 ID
```

- Query 参数：无。
- 响应字段 `data`：

```json
{
  "recordId": 1,
  "registrationId": 1,
  "chiefComplaint": "胸闷气短",
  "presentIllness": "活动后胸闷，休息后缓解",
  "pastHistory": "无重大既往史",
  "physicalExam": "生命体征平稳",
  "diagnosis": "胸闷待查",
  "treatmentAdvice": "建议完善检查并随访",
  "doctorName": "张明远",
  "departmentName": "神经内科",
  "aiGenerated": true,
  "doctorConfirmed": true
}
```

### 6.22 GET /api/prescription/list

- 用途：患者端处方列表。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "prescriptionId": 1,
    "prescriptionNo": "RX202606230001",
    "registrationId": 1,
    "diagnosis": "胸闷待查",
    "status": "PENDING_DISPENSE",
    "statusText": "待发药",
    "doctorName": "张明远",
    "createdAt": "2026-06-23 10:20",
    "items": []
  }
]
```

### 6.23 GET /api/prescription/detail/{prescriptionId}

- 用途：患者端处方详情。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：

```text
prescriptionId: 处方 ID
```

- Query 参数：无。
- 响应字段 `data`：

```json
{
  "prescriptionId": 1,
  "prescriptionNo": "RX202606230001",
  "diagnosis": "胸闷待查",
  "status": "PENDING_DISPENSE",
  "statusText": "待发药",
  "items": [
    {
      "drugName": "阿司匹林肠溶片",
      "specification": "100mg*30片",
      "dosage": "100mg",
      "frequency": "每日 1 次",
      "usageMethod": "口服",
      "quantity": "1"
    }
  ]
}
```

### 6.24 GET /api/exam-result/list

- 用途：患者端检查结果列表。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "resultId": 1,
    "type": "EXAM",
    "itemName": "胸部 CT",
    "resultSummary": "胸部 CT 未见明显异常",
    "abnormalFlags": "未见明显异常",
    "doctorInterpretation": "建议结合临床症状随访",
    "aiInterpretation": "AI 辅助解释内容",
    "createdAt": "2026-06-23 11:00"
  }
]
```

### 6.25 GET /api/exam-result/detail/{examId}

- 用途：患者端检查结果详情。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：

```text
examId: 检查结果 ID
```

- Query 参数：无。
- 响应字段 `data`：

```json
{
  "resultId": 1,
  "examNo": "EXR202606230001",
  "itemName": "胸部 CT",
  "resultSummary": "胸部 CT 未见明显异常",
  "abnormalFlags": "未见明显异常",
  "doctorInterpretation": "建议结合临床症状随访",
  "aiInterpretation": "AI 辅助解释内容",
  "createdAt": "2026-06-23 11:00"
}
```

### 6.26 GET /api/lab-result/list

- 用途：患者端检验结果列表。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "resultId": 1,
    "type": "LAB",
    "itemName": "血常规",
    "resultSummary": "白细胞轻度升高",
    "abnormalFlags": "白细胞偏高",
    "doctorInterpretation": "提示可能存在感染或炎症反应",
    "aiInterpretation": "AI 辅助解释内容",
    "createdAt": "2026-06-23 11:30"
  }
]
```

### 6.27 GET /api/lab-result/detail/{labId}

- 用途：患者端检验结果详情。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：

```text
labId: 检验结果 ID
```

- Query 参数：无。
- 响应字段 `data`：

```json
{
  "resultId": 1,
  "labNo": "LAB202606230001",
  "itemName": "血常规",
  "sampleType": "静脉血",
  "resultSummary": "白细胞轻度升高",
  "abnormalFlags": "白细胞偏高",
  "doctorInterpretation": "提示可能存在感染或炎症反应",
  "aiInterpretation": "AI 辅助解释内容",
  "createdAt": "2026-06-23 11:30"
}
```

### 6.28 GET /api/health-advice/latest

- 用途：患者端生活方式建议页加载最新建议。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
{
  "dietAdvice": "清淡饮食，避免高盐高脂。",
  "exerciseAdvice": "症状稳定后进行低强度有氧运动。",
  "lifestyleAdvice": "规律作息，避免熬夜。",
  "followUpReminder": "胸闷加重时及时复诊。",
  "modelUsed": false,
  "mockUsed": true
}
```

### 6.29 POST /api/ai/health-advice/generate/stream

- 用途：患者端流式生成健康建议。
- Token：`patientToken`。
- 请求字段：

```json
{
  "focus": "饮食和运动建议"
}
```

- 响应字段：SSE 事件；`final` 事件 `data` 字段同 `GET /api/health-advice/latest`。

### 6.30 POST /api/ai/health-advice/generate

- 用途：患者端同步生成健康建议。
- Token：`patientToken`。
- 请求字段：

```json
{
  "focus": "饮食和运动建议"
}
```

- 响应字段 `data`：同 `GET /api/health-advice/latest`。

### 6.31 GET /api/notifications

- 用途：患者端通知列表与未读数。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
{
  "unreadCount": 2,
  "items": [
    {
      "id": 1,
      "eventId": "NOTIFY-xxx",
      "messageType": "EXAM_RESULT_COMPLETED",
      "title": "检查结果已完成",
      "content": "胸部 CT 结果已完成",
      "read": false,
      "deliveryStatus": "DELIVERED",
      "createdAt": "2026-06-23 12:00"
    }
  ]
}
```

### 6.32 POST /api/notifications/{id}/read

- 用途：患者端标记通知已读。
- Token：`patientToken`。
- 请求字段：无。
- 路径参数：

```text
id: 通知 ID
```

- Query 参数：无。
- 响应字段 `data`：

```json
{
  "id": 1,
  "read": true,
  "unreadCount": 1
}
```

## 7. 医生端 API

医生端统一使用 `doctorToken`。同一个前端应用根据登录后返回的 `roleId` 展示不同菜单。

| roleId | 角色 | 页面范围 |
|---|---|---|
| `doctor` | 门诊医生 | 工作台、患者队列、问诊、病历、处方、检查/检验开单、门诊确认 |
| `exam` | 检查医生 | 检查申请处理、检查结果录入 |
| `lab` | 检验医生 | 检验申请处理、检验结果录入 |
| `pharmacy` | 药房管理员 | 发药、退药、库存、流水 |

### 7.1 POST /api/doctor/login

- 用途：医生端统一登录。
- Token：不需要。
- 请求字段：

```json
{
  "username": "doctor001",
  "password": "123456"
}
```

- 响应字段 `data`：

```json
{
  "token": "doctor-jwt",
  "doctor": {
    "id": 1,
    "username": "doctor001",
    "name": "张明远",
    "roleId": "doctor",
    "roleName": "门诊医生",
    "departmentName": "神经内科",
    "title": "主任医师",
    "linkedDoctorId": 1,
    "enabled": true
  }
}
```

### 7.2 GET /api/doctor/workbench

- 用途：医生端工作台，门诊医生、检查医生、检验医生、药房角色共用。
- Token：`doctorToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
roleId: 可选，doctor / exam / lab / pharmacy
```

- 响应字段 `data`：

```json
{
  "stats": {
    "pendingCount": 8,
    "completedCount": 3,
    "highRiskCount": 1,
    "pendingPrescriptionReviewCount": 2
  },
  "recentPatients": [
    {
      "registrationId": 1,
      "patientName": "王小明",
      "age": 22,
      "gender": "男",
      "riskLevel": "中风险",
      "chiefComplaint": "胸闷气短 2 天",
      "status": "PENDING"
    }
  ],
  "tasks": []
}
```

### 7.3 GET /api/doctor/today-statistics

- 用途：今日统计。
- Token：`doctorToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
{
  "pendingCount": 8,
  "inProgressCount": 2,
  "completedCount": 3,
  "highRiskCount": 1
}
```

### 7.4 GET /api/registration/doctor/list

- 用途：门诊医生今日患者队列。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "registrationId": 1,
    "patientId": 1,
    "patientName": "王小明",
    "age": 22,
    "gender": "男",
    "chiefComplaint": "胸闷气短 2 天",
    "riskLevel": "中风险",
    "queueNo": "A001",
    "status": "PENDING",
    "statusText": "待就诊",
    "triageId": 1
  }
]
```

### 7.5 GET /api/registration/doctor/detail/{registrationId}

- 用途：门诊医生患者详情聚合。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：无。
- 路径参数：

```text
registrationId: 挂号 ID
```

- Query 参数：无。
- 响应字段 `data`：

```json
{
  "patient": {
    "patientId": 1,
    "name": "王小明",
    "age": 22,
    "gender": "男",
    "phone": "138****5678",
    "allergyHistory": "青霉素过敏",
    "pastHistory": "无重大既往史",
    "currentMedication": "无"
  },
  "registration": {
    "registrationId": 1,
    "registrationNo": "REG202606230001D01",
    "departmentName": "呼吸内科",
    "doctorName": "张医生",
    "queueNo": "A001",
    "status": "IN_PROGRESS",
    "statusText": "就诊中",
    "visitDate": "2026-06-23",
    "visitTime": "09:30"
  },
  "triageResult": {
    "triageId": 1,
    "riskLevel": "中风险",
    "recommendedDepartment": "呼吸内科",
    "basis": "胸闷、气短"
  },
  "visitActions": {
    "canStartConsultation": false,
    "canCreateExamOrder": true,
    "canCreateLabOrder": true,
    "canCreatePrescription": true,
    "canConfirmVisit": true,
    "readonly": false,
    "currentMedicalRecordId": 1,
    "currentPrescriptionId": null
  },
  "medicalRecords": [],
  "prescriptions": []
}
```

### 7.6 POST /api/consultation/save

- 用途：保存问诊记录。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：

```json
{
  "registrationId": 1,
  "patientId": 1,
  "chiefComplaint": "胸闷气短 2 天",
  "presentIllness": "活动后胸闷，休息后缓解",
  "pastHistory": "无重大既往史",
  "physicalExam": "心率 78 次/分",
  "initialDiagnosis": "胸闷待查",
  "note": "建议完善检查"
}
```

- 响应字段 `data`：

```json
{
  "consultationId": 1,
  "registrationId": 1,
  "registrationStatus": "IN_PROGRESS"
}
```

### 7.7 POST /api/medical-record/generate

- 用途：同步生成 AI / Mock 病历草稿。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：

```json
{
  "consultationId": 1,
  "registrationId": 1,
  "patientId": 1
}
```

- 响应字段 `data`：

```json
{
  "consultationId": 1,
  "chiefComplaint": "胸闷气短 2 天",
  "presentIllness": "活动后胸闷，休息后缓解。",
  "pastHistory": "无重大既往史",
  "physicalExam": "心率 78 次/分，律齐。",
  "diagnosis": "胸闷待查",
  "treatmentAdvice": "建议完善心电图检查，规律作息。",
  "modelUsed": false,
  "mockUsed": true
}
```

### 7.8 POST /api/medical-record/generate/stream

- 用途：流式生成 AI / Mock 病历草稿。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：同 `POST /api/medical-record/generate`。
- 响应字段：SSE 事件；`final` 事件 `data` 字段同同步生成接口。

### 7.9 POST /api/medical-record/save

- 用途：保存正式病历。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：

```json
{
  "consultationId": 1,
  "registrationId": 1,
  "patientId": 1,
  "chiefComplaint": "胸闷气短",
  "presentIllness": "近 2 天活动后明显",
  "pastHistory": "无重大既往史",
  "physicalExam": "生命体征平稳",
  "diagnosis": "胸闷待查",
  "treatmentAdvice": "建议完善检查并随访",
  "aiGenerated": true
}
```

- 响应字段 `data`：

```json
{
  "recordId": 1,
  "registrationId": 1,
  "patientId": 1,
  "aiGenerated": true,
  "doctorConfirmed": true,
  "registrationStatus": "IN_PROGRESS"
}
```

### 7.10 GET /api/medical-record/doctor/list

- 用途：门诊医生查看患者病历列表。
- Token：`doctorToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
patientId: 患者 ID
```

- 响应字段 `data`：

```json
[
  {
    "recordId": 1,
    "registrationId": 1,
    "chiefComplaint": "胸闷气短",
    "diagnosis": "胸闷待查",
    "doctorName": "张明远",
    "departmentName": "神经内科",
    "visitTime": "2026-06-23 10:00"
  }
]
```

### 7.11 GET /api/medical-record/doctor/detail/{recordId}

- 用途：门诊医生查看病历详情。
- Token：`doctorToken`。
- 请求字段：无。
- 路径参数：

```text
recordId: 病历 ID
```

- Query 参数：无。
- 响应字段 `data`：同患者端 `GET /api/medical-record/detail/{recordId}`。

### 7.12 POST /api/prescription/check

- 用途：处方 AI / 规则审核。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：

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

- 响应字段 `data`：

```json
{
  "riskLevel": "低风险",
  "reviewResult": "审核通过",
  "reviewSuggestion": "处方整体合理，请结合患者实际情况确认。",
  "interactions": [],
  "allergyRisks": [],
  "modelUsed": false,
  "mockUsed": true,
  "allowSubmit": true
}
```

### 7.13 POST /api/prescription/check/stream

- 用途：处方审核流式解释。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：同 `POST /api/prescription/check`。
- 响应字段：SSE 事件；`final` 事件 `data` 字段同同步审核接口。

### 7.14 POST /api/prescription/create

- 用途：确认创建正式处方。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：

```json
{
  "registrationId": 1,
  "patientId": 1,
  "diagnosis": "胸闷待查",
  "riskLevel": "低风险",
  "reviewResult": "审核通过",
  "reviewSuggestion": "处方整体合理，请结合患者实际情况确认。",
  "allowSubmit": true,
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

- 响应字段 `data`：

```json
{
  "prescriptionId": 1,
  "prescriptionNo": "RX202606230001",
  "registrationId": 1,
  "patientId": 1,
  "diagnosis": "胸闷待查",
  "status": "PENDING_DISPENSE",
  "statusText": "待发药",
  "items": [
    {
      "itemId": 1,
      "drugName": "阿司匹林肠溶片",
      "specification": "100mg*30片",
      "dosage": "100mg",
      "frequency": "每日 1 次",
      "usageMethod": "口服",
      "quantity": "1"
    }
  ]
}
```

### 7.15 GET /api/prescription/doctor/detail/{prescriptionId}

- 用途：医生端查看本次处方详情。
- Token：`doctorToken`。
- 请求字段：无。
- 路径参数：

```text
prescriptionId: 处方 ID
```

- Query 参数：无。
- 响应字段 `data`：同 `POST /api/prescription/create` 响应。

### 7.16 GET /api/exam-item/list

- 用途：检查申请页加载检查项目。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "itemId": 1,
    "itemName": "胸部 CT",
    "category": "影像检查",
    "price": 260,
    "enabled": true
  }
]
```

### 7.17 GET /api/lab-item/list

- 用途：检验申请页加载检验项目。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "itemId": 1,
    "itemName": "血常规",
    "sampleType": "静脉血",
    "price": 35,
    "enabled": true
  }
]
```

### 7.18 POST /api/exam-order/create

- 用途：门诊医生开立检查申请。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：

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

- 响应字段 `data`：

```json
[
  {
    "orderId": 1,
    "orderNo": "EXO202606230001",
    "patientId": 1,
    "patientName": "王小明",
    "itemId": 1,
    "itemName": "心电图",
    "clinicalDiagnosis": "胸闷待查",
    "purpose": "进一步明确病因",
    "status": "PENDING",
    "statusText": "待处理",
    "createdAt": "2026-06-23 10:30"
  }
]
```

### 7.19 POST /api/lab-order/create

- 用途：门诊医生开立检验申请。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：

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

- 响应字段 `data`：

```json
[
  {
    "orderId": 1,
    "orderNo": "LABO202606230001",
    "patientId": 1,
    "patientName": "王小明",
    "itemId": 1,
    "itemName": "血常规",
    "sampleType": "静脉血",
    "clinicalDiagnosis": "胸闷待查",
    "purpose": "进一步明确病因",
    "status": "PENDING",
    "statusText": "待处理",
    "createdAt": "2026-06-23 10:35"
  }
]
```

### 7.20 GET /api/exam-order/doctor/list

- 用途：门诊医生查看自己开立的检查申请。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
patientId: 可选，患者 ID
registrationId: 可选，挂号 ID
```

- 响应字段 `data`：

```json
[
  {
    "orderId": 1,
    "orderNo": "EXO202606230001",
    "patientName": "王小明",
    "itemName": "胸部 CT",
    "clinicalDiagnosis": "胸闷待查",
    "status": "PENDING",
    "statusText": "待处理",
    "createdAt": "2026-06-23 10:30"
  }
]
```

### 7.21 GET /api/lab-order/doctor/list

- 用途：门诊医生查看自己开立的检验申请。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
patientId: 可选，患者 ID
registrationId: 可选，挂号 ID
```

- 响应字段 `data`：

```json
[
  {
    "orderId": 1,
    "orderNo": "LABO202606230001",
    "patientName": "王小明",
    "itemName": "血常规",
    "sampleType": "静脉血",
    "clinicalDiagnosis": "胸闷待查",
    "status": "PENDING",
    "statusText": "待处理",
    "createdAt": "2026-06-23 10:35"
  }
]
```

### 7.22 GET /api/exam-order/doctor/result-list

- 用途：门诊医生查看检查结果回流。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
patientId: 可选，患者 ID
registrationId: 可选，挂号 ID
```

- 响应字段 `data`：

```json
[
  {
    "orderId": 1,
    "orderNo": "EXO202606230001",
    "patientName": "王小明",
    "itemName": "胸部 CT",
    "clinicalDiagnosis": "胸闷待查",
    "status": "COMPLETED",
    "resultSummary": "胸部 CT 未见明显异常",
    "abnormalFlags": "未见明显异常",
    "doctorInterpretation": "建议结合临床症状随访",
    "aiInterpretation": "AI 辅助解释内容",
    "completedAt": "2026-06-23 11:00"
  }
]
```

### 7.23 GET /api/lab-order/doctor/result-list

- 用途：门诊医生查看检验结果回流。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
patientId: 可选，患者 ID
registrationId: 可选，挂号 ID
```

- 响应字段 `data`：

```json
[
  {
    "orderId": 1,
    "orderNo": "LABO202606230001",
    "patientName": "王小明",
    "itemName": "血常规",
    "sampleType": "静脉血",
    "clinicalDiagnosis": "胸闷待查",
    "status": "COMPLETED",
    "resultSummary": "白细胞轻度升高",
    "abnormalFlags": "白细胞偏高",
    "doctorInterpretation": "提示可能存在感染或炎症反应",
    "aiInterpretation": "AI 辅助解释内容",
    "completedAt": "2026-06-23 11:30"
  }
]
```

### 7.24 POST /api/registration/doctor/complete

- 用途：门诊确认，结束本次门诊。
- Token：`doctorToken`，要求 `roleId=doctor`。
- 请求字段：

```json
{
  "registrationId": 1
}
```

- 响应字段 `data`：

```json
{
  "registrationId": 1,
  "status": "COMPLETED",
  "statusText": "已完成",
  "completedAt": "2026-06-23 11:20"
}
```

### 7.25 GET /api/exam-order/exam-doctor/list

- 用途：检查医生查看检查申请。
- Token：`doctorToken`，要求 `roleId=exam`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
status: 可选，PENDING / PROCESSING / COMPLETED
keyword: 可选，患者姓名、申请单号或项目名称
```

- 响应字段 `data`：

```json
[
  {
    "orderId": 1,
    "orderNo": "EXO202606230001",
    "patientId": 1,
    "patientName": "王小明",
    "examItemName": "胸部 CT",
    "departmentName": "呼吸内科",
    "clinicalDiagnosis": "胸闷待查",
    "purpose": "进一步明确病因",
    "status": "PENDING",
    "statusText": "待检查",
    "createdAt": "2026-06-23 10:30"
  }
]
```

### 7.26 GET /api/exam-order/exam-doctor/detail/{orderId}

- 用途：检查医生查看检查申请详情。
- Token：`doctorToken`，要求 `roleId=exam`。
- 请求字段：无。
- 路径参数：

```text
orderId: 检查申请 ID
```

- Query 参数：无。
- 响应字段 `data`：

```json
{
  "orderId": 1,
  "orderNo": "EXO202606230001",
  "patientName": "王小明",
  "examItemName": "胸部 CT",
  "departmentName": "呼吸内科",
  "doctorName": "张医生",
  "clinicalDiagnosis": "胸闷待查",
  "purpose": "进一步明确病因",
  "remark": "必要时加急",
  "status": "PENDING"
}
```

### 7.27 POST /api/exam-order/exam-doctor/start

- 用途：检查医生开始检查。
- Token：`doctorToken`，要求 `roleId=exam`。
- 请求字段：

```json
{
  "orderId": 1
}
```

- 响应字段 `data`：

```json
{
  "orderId": 1,
  "status": "PROCESSING",
  "statusText": "检查中"
}
```

### 7.28 POST /api/exam-order/exam-doctor/ai-interpret

- 用途：检查结果 AI / 规则解读。
- Token：`doctorToken`，要求 `roleId=exam`。
- 请求字段：

```json
{
  "orderId": 1,
  "summary": "胸部 CT 未见明显异常",
  "abnormalFlags": "未见明显异常",
  "doctorInterpretation": "建议结合临床症状随访"
}
```

- 响应字段 `data`：

```json
{
  "aiInterpretation": "AI 辅助解释内容",
  "modelUsed": false,
  "mockUsed": true
}
```

### 7.29 POST /api/exam-order/exam-doctor/ai-interpret/stream

- 用途：检查结果流式 AI / 规则解读。
- Token：`doctorToken`，要求 `roleId=exam`。
- 请求字段：同 `POST /api/exam-order/exam-doctor/ai-interpret`。
- 响应字段：SSE 事件；`final` 事件 `data` 字段同同步解读接口。

### 7.30 POST /api/exam-order/exam-doctor/complete

- 用途：检查医生录入结果并完成申请。
- Token：`doctorToken`，要求 `roleId=exam`。
- 请求字段：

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

- 响应字段 `data`：

```json
{
  "orderId": 1,
  "resultId": 1,
  "status": "COMPLETED",
  "statusText": "已完成"
}
```

### 7.31 GET /api/lab-order/lab-doctor/list

- 用途：检验医生查看检验申请。
- Token：`doctorToken`，要求 `roleId=lab`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
status: 可选，PENDING / PROCESSING / COMPLETED
keyword: 可选，患者姓名、申请单号或项目名称
```

- 响应字段 `data`：

```json
[
  {
    "orderId": 1,
    "orderNo": "LABO202606230001",
    "patientId": 1,
    "patientName": "王小明",
    "labItemName": "血常规",
    "sampleType": "静脉血",
    "departmentName": "呼吸内科",
    "clinicalDiagnosis": "胸闷待查",
    "purpose": "进一步明确病因",
    "status": "PENDING",
    "statusText": "待检验",
    "createdAt": "2026-06-23 10:35"
  }
]
```

### 7.32 GET /api/lab-order/lab-doctor/detail/{orderId}

- 用途：检验医生查看检验申请详情。
- Token：`doctorToken`，要求 `roleId=lab`。
- 请求字段：无。
- 路径参数：

```text
orderId: 检验申请 ID
```

- Query 参数：无。
- 响应字段 `data`：

```json
{
  "orderId": 1,
  "orderNo": "LABO202606230001",
  "patientName": "王小明",
  "labItemName": "血常规",
  "sampleType": "静脉血",
  "departmentName": "呼吸内科",
  "doctorName": "张医生",
  "clinicalDiagnosis": "胸闷待查",
  "purpose": "进一步明确病因",
  "remark": "必要时加急",
  "status": "PENDING"
}
```

### 7.33 POST /api/lab-order/lab-doctor/start

- 用途：检验医生开始检验。
- Token：`doctorToken`，要求 `roleId=lab`。
- 请求字段：

```json
{
  "orderId": 1
}
```

- 响应字段 `data`：

```json
{
  "orderId": 1,
  "status": "PROCESSING",
  "statusText": "检验中"
}
```

### 7.34 POST /api/lab-order/lab-doctor/ai-interpret

- 用途：检验结果 AI / 规则解读。
- Token：`doctorToken`，要求 `roleId=lab`。
- 请求字段：

```json
{
  "orderId": 1,
  "resultSummary": "血常规白细胞轻度升高",
  "abnormalFlags": "白细胞偏高",
  "doctorInterpretation": "提示可能存在感染或炎症反应"
}
```

- 响应字段 `data`：

```json
{
  "aiInterpretation": "AI 辅助解释内容",
  "modelUsed": false,
  "mockUsed": true
}
```

### 7.35 POST /api/lab-order/lab-doctor/ai-interpret/stream

- 用途：检验结果流式 AI / 规则解读。
- Token：`doctorToken`，要求 `roleId=lab`。
- 请求字段：同 `POST /api/lab-order/lab-doctor/ai-interpret`。
- 响应字段：SSE 事件；`final` 事件 `data` 字段同同步解读接口。

### 7.36 POST /api/lab-order/lab-doctor/complete

- 用途：检验医生录入结果并完成申请。
- Token：`doctorToken`，要求 `roleId=lab`。
- 请求字段：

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

- 响应字段 `data`：

```json
{
  "orderId": 1,
  "resultId": 1,
  "status": "COMPLETED",
  "statusText": "已完成"
}
```

### 7.37 GET /api/pharmacy/dispense/list

- 用途：药房待发药处方查询。
- Token：`doctorToken`，要求 `roleId=pharmacy`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
outpatientNo: 可选，门诊号
prescriptionNo: 可选，处方号
patientName: 可选，患者姓名
```

- 响应字段 `data`：

```json
[
  {
    "prescriptionId": 1,
    "prescriptionNo": "RX202606230001",
    "patientName": "王小明",
    "diagnosis": "胸闷待查",
    "status": "PENDING_DISPENSE",
    "items": [
      {
        "drugName": "阿司匹林肠溶片",
        "specification": "100mg*30片",
        "quantity": "1",
        "stockEnough": true
      }
    ]
  }
]
```

### 7.38 POST /api/pharmacy/dispense/confirm

- 用途：确认整张处方发药。
- Token：`doctorToken`，要求 `roleId=pharmacy`。
- 请求字段：

```json
{
  "prescriptionId": 1,
  "reason": "确认整张处方发药"
}
```

- 响应字段 `data`：

```json
{
  "prescriptionId": 1,
  "status": "DISPENSED",
  "statusText": "已发药"
}
```

### 7.39 GET /api/pharmacy/return/list

- 用途：药房可退药处方查询。
- Token：`doctorToken`，要求 `roleId=pharmacy`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
outpatientNo: 可选，门诊号
prescriptionNo: 可选，处方号
patientName: 可选，患者姓名
```

- 响应字段 `data`：

```json
[
  {
    "prescriptionId": 1,
    "prescriptionNo": "RX202606230001",
    "patientName": "王小明",
    "status": "DISPENSED",
    "items": []
  }
]
```

### 7.40 POST /api/pharmacy/return/confirm

- 用途：确认整张处方退药。
- Token：`doctorToken`，要求 `roleId=pharmacy`。
- 请求字段：

```json
{
  "prescriptionId": 1,
  "reason": "患者申请退药"
}
```

- 响应字段 `data`：

```json
{
  "prescriptionId": 1,
  "status": "RETURNED",
  "statusText": "已退药"
}
```

### 7.41 GET /api/pharmacy/inventory/list

- 用途：药房库存列表。
- Token：`doctorToken`，要求 `roleId=pharmacy`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "inventoryId": 1,
    "drugName": "阿司匹林肠溶片",
    "specification": "100mg*30片",
    "stockQuantity": 100,
    "warningThreshold": 10,
    "enabled": true,
    "warning": false
  }
]
```

### 7.42 PUT /api/pharmacy/inventory/update

- 用途：药房库存手工调整。
- Token：`doctorToken`，要求 `roleId=pharmacy`。
- 请求字段：

```json
{
  "inventoryId": 1,
  "stockQuantity": 100,
  "warningThreshold": 10,
  "remark": "手工调整库存"
}
```

- 响应字段 `data`：

```json
{
  "inventoryId": 1,
  "drugName": "阿司匹林肠溶片",
  "stockQuantity": 100,
  "warningThreshold": 10,
  "enabled": true
}
```

### 7.43 GET /api/pharmacy/transaction/list

- 用途：药房交易流水。
- Token：`doctorToken`，要求 `roleId=pharmacy`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
transactionType: 可选，DISPENSE / RETURN / ADJUST
```

- 响应字段 `data`：

```json
[
  {
    "transactionId": 1,
    "transactionType": "DISPENSE",
    "prescriptionId": 1,
    "patientName": "王小明",
    "drugName": "阿司匹林肠溶片",
    "specification": "100mg*30片",
    "quantity": 1,
    "beforeStock": 100,
    "afterStock": 99,
    "operatorName": "药房管理员",
    "createdAt": "2026-06-23 12:00"
  }
]
```

### 7.44 POST /api/ai/function-call

- 用途：医生端 Function Calling 调试，仅查询型工具。
- Token：`doctorToken`，允许门诊医生。
- 请求字段：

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

- 响应字段 `data`：

```json
{
  "content": "建议优先考虑呼吸内科。",
  "toolCallingMode": "REAL_MODEL_TOOL_CALL",
  "toolCallUsed": true,
  "toolCalls": [
    {
      "toolName": "DepartmentDoctorToolService",
      "arguments": {},
      "resultSummary": "命中呼吸内科医生"
    }
  ],
  "modelUsed": true,
  "mockUsed": false,
  "errorMessage": ""
}
```

### 7.45 GET /api/notifications

- 用途：医生端通知列表与未读数。
- Token：`doctorToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：同患者端 `GET /api/notifications`。

### 7.46 POST /api/notifications/{id}/read

- 用途：医生端标记通知已读。
- Token：`doctorToken`。
- 请求字段：无。
- 路径参数：

```text
id: 通知 ID
```

- Query 参数：无。
- 响应字段 `data`：同患者端 `POST /api/notifications/{id}/read`。

## 8. 管理端 API

管理端统一使用 `adminToken`。除登录外都需要管理员 token。

### 8.1 POST /api/admin/login

- 用途：管理员登录。
- Token：不需要。
- 请求字段：

```json
{
  "username": "admin",
  "password": "123456"
}
```

- 响应字段 `data`：

```json
{
  "token": "admin-jwt",
  "admin": {
    "id": 1,
    "username": "admin",
    "name": "系统管理员",
    "roleId": "admin",
    "enabled": true
  }
}
```

### 8.2 GET /api/admin/users/patients

- 用途：患者管理列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "patientId": 1,
    "username": "patient001",
    "name": "王小明",
    "phone": "13800000000",
    "age": 22,
    "gender": "男",
    "enabled": true
  }
]
```

### 8.3 POST /api/admin/patient/save

- 用途：新增或编辑患者。
- Token：`adminToken`。
- 请求字段：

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

- 响应字段 `data`：

```json
{
  "patientId": 1,
  "username": "patient001",
  "name": "王小明",
  "enabled": true
}
```

### 8.4 POST /api/admin/patient/status

- 用途：启用或停用患者。
- Token：`adminToken`。
- 请求字段：

```json
{
  "patientId": 1,
  "enabled": true
}
```

- 响应字段 `data`：

```json
{
  "patientId": 1,
  "enabled": true
}
```

### 8.5 GET /api/admin/users/doctors

- 用途：医生账号列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "doctorAccountId": 1,
    "username": "doctor001",
    "name": "张明远",
    "roleId": "doctor",
    "roleName": "门诊医生",
    "departmentName": "神经内科",
    "title": "主任医师",
    "linkedDoctorId": 1,
    "enabled": true
  }
]
```

### 8.6 POST /api/admin/doctor-account/save

- 用途：新增或编辑医生端账号。
- Token：`adminToken`。
- 请求字段：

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

- 响应字段 `data`：

```json
{
  "doctorAccountId": 1,
  "username": "doctor001",
  "roleId": "doctor",
  "enabled": true
}
```

### 8.7 POST /api/admin/doctor-account/status

- 用途：启用或停用医生端账号。
- Token：`adminToken`。
- 请求字段：

```json
{
  "doctorAccountId": 1,
  "enabled": true
}
```

- 响应字段 `data`：

```json
{
  "doctorAccountId": 1,
  "enabled": true
}
```

### 8.8 GET /api/admin/users/admins

- 用途：管理员账号列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "adminId": 1,
    "username": "admin",
    "name": "系统管理员",
    "roleId": "admin",
    "enabled": true
  }
]
```

### 8.9 GET /api/admin/departments

- 用途：科室管理列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "departmentId": 1,
    "name": "呼吸内科",
    "description": "呼吸系统相关疾病诊疗",
    "enabled": true
  }
]
```

### 8.10 POST /api/admin/department/save

- 用途：新增或编辑科室。
- Token：`adminToken`。
- 请求字段：

```json
{
  "departmentId": 1,
  "name": "呼吸内科",
  "description": "呼吸系统相关疾病诊疗"
}
```

- 响应字段 `data`：

```json
{
  "departmentId": 1,
  "name": "呼吸内科",
  "enabled": true
}
```

### 8.11 POST /api/admin/department/status

- 用途：启用或停用科室。
- Token：`adminToken`。
- 请求字段：

```json
{
  "departmentId": 1,
  "enabled": true
}
```

- 响应字段 `data`：

```json
{
  "departmentId": 1,
  "enabled": true
}
```

### 8.12 GET /api/admin/doctors

- 用途：可挂号医生列表，用于排班选择。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "doctorId": 1,
    "name": "张医生",
    "departmentId": 1,
    "departmentName": "呼吸内科",
    "title": "副主任医师",
    "specialty": "呼吸系统疾病",
    "enabled": true
  }
]
```

### 8.13 GET /api/admin/schedules

- 用途：排班列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
doctorId: 可选，医生 ID
dateFrom: 可选，开始日期
dateTo: 可选，结束日期
```

- 响应字段 `data`：

```json
[
  {
    "scheduleId": 1,
    "doctorId": 1,
    "doctorName": "张医生",
    "scheduleDate": "2026-06-23",
    "timeSlot": "09:30",
    "totalQuota": 30,
    "leftQuota": 20,
    "enabled": true
  }
]
```

### 8.14 POST /api/admin/schedule/save

- 用途：保存排班。
- Token：`adminToken`。
- 请求字段：

```json
{
  "scheduleId": 1,
  "doctorId": 1,
  "scheduleDate": "2026-06-23",
  "timeSlot": "09:30",
  "totalQuota": 30,
  "leftQuota": 30,
  "enabled": true
}
```

- 响应字段 `data`：

```json
{
  "scheduleId": 1,
  "doctorId": 1,
  "scheduleDate": "2026-06-23",
  "timeSlot": "09:30",
  "enabled": true
}
```

### 8.15 POST /api/admin/schedule/status

- 用途：启用或停用排班。
- Token：`adminToken`。
- 请求字段：

```json
{
  "scheduleId": 1,
  "enabled": true
}
```

- 响应字段 `data`：

```json
{
  "scheduleId": 1,
  "enabled": true
}
```

### 8.16 POST /api/admin/schedule/ai-generate

- 用途：AI / 规则生成排班建议。
- Token：`adminToken`。
- 请求字段：

```json
{
  "doctorId": 1,
  "startDate": "2026-06-23",
  "days": 7,
  "totalQuota": 30,
  "timeSlots": ["09:30", "14:00"]
}
```

- 响应字段 `data`：

```json
[
  {
    "doctorId": 1,
    "scheduleDate": "2026-06-23",
    "timeSlot": "09:30",
    "totalQuota": 30,
    "suggestionReason": "按常规门诊容量生成"
  }
]
```

### 8.17 GET /api/admin/drugs

- 用途：药品 / 库存管理列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "drugId": 1,
    "drugName": "阿司匹林肠溶片",
    "specification": "100mg*30片",
    "stockQuantity": 100,
    "warningThreshold": 10,
    "enabled": true
  }
]
```

### 8.18 POST /api/admin/drug/save

- 用途：保存药品 / 库存。
- Token：`adminToken`。
- 请求字段：

```json
{
  "drugId": 1,
  "drugName": "阿司匹林肠溶片",
  "specification": "100mg*30片",
  "stockQuantity": 100,
  "warningThreshold": 10
}
```

- 响应字段 `data`：

```json
{
  "drugId": 1,
  "drugName": "阿司匹林肠溶片",
  "enabled": true
}
```

### 8.19 POST /api/admin/drug/status

- 用途：启用或停用药品。
- Token：`adminToken`。
- 请求字段：

```json
{
  "drugId": 1,
  "enabled": true
}
```

- 响应字段 `data`：

```json
{
  "drugId": 1,
  "enabled": true
}
```

### 8.20 GET /api/admin/exam-items

- 用途：检查项目管理列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "itemId": 1,
    "itemName": "胸部 CT",
    "category": "影像检查",
    "price": 260,
    "enabled": true
  }
]
```

### 8.21 GET /api/admin/lab-items

- 用途：检验项目管理列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "itemId": 1,
    "itemName": "血常规",
    "sampleType": "静脉血",
    "price": 35,
    "enabled": true
  }
]
```

### 8.22 GET /api/admin/ai-logs

- 用途：AI 调用日志列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "id": 1,
    "scene": "TRIAGE",
    "modelName": "Qwen/Qwen2.5-72B-Instruct",
    "modelUsed": true,
    "mockUsed": false,
    "success": true,
    "durationMs": 1200,
    "createdAt": "2026-06-23 12:00"
  }
]
```

### 8.23 GET /api/admin/ai-prompts

- 用途：Prompt 模板列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "id": 1,
    "scene": "HEALTH_ADVICE",
    "name": "健康建议 Prompt",
    "templateContent": "请根据患者资料生成健康建议：${content}",
    "version": "v1",
    "enabled": true
  }
]
```

### 8.24 POST /api/admin/ai-prompts/save

- 用途：保存 Prompt 模板。
- Token：`adminToken`。
- 请求字段：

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

- 响应字段 `data`：

```json
{
  "id": 1,
  "scene": "HEALTH_ADVICE",
  "enabled": true
}
```

### 8.25 POST /api/admin/ai-prompts/status

- 用途：启用或停用 Prompt 模板。
- Token：`adminToken`。
- 请求字段：

```json
{
  "id": 1,
  "enabled": true
}
```

- 响应字段 `data`：

```json
{
  "id": 1,
  "enabled": true
}
```

### 8.26 GET /api/admin/rag-documents

- 用途：RAG 文档列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "id": 1,
    "title": "呼吸内科知识库",
    "docType": "MD",
    "scene": "TRIAGE",
    "version": "v1",
    "chunkCount": 12,
    "enabled": true,
    "vectorStatus": "SYNCED",
    "vectorSyncedAt": "2026-06-23 12:10",
    "errorMessage": ""
  }
]
```

### 8.27 GET /api/admin/rag-documents/{documentId}

- 用途：RAG 文档详情。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：

```text
documentId: RAG 文档 ID
```

- Query 参数：无。
- 响应字段 `data`：

```json
{
  "id": 1,
  "title": "呼吸内科知识库",
  "originalFileName": "respiratory.md",
  "fileSize": 2048,
  "docType": "MD",
  "scene": "TRIAGE",
  "version": "v1",
  "source": "管理端上传",
  "keywords": "胸闷,气短",
  "chunkCount": 12,
  "enabled": true,
  "vectorStatus": "SYNCED"
}
```

### 8.28 GET /api/admin/rag-documents/{documentId}/chunks

- 用途：查看 RAG 文档切片。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：

```text
documentId: RAG 文档 ID
```

- Query 参数：无。
- 响应字段 `data`：

```json
[
  {
    "chunkId": 1,
    "documentId": 1,
    "chunkIndex": 0,
    "startOffset": 0,
    "endOffset": 800,
    "keywords": "胸闷,气短",
    "content": "切片内容摘要...",
    "vectorStatus": "SYNCED",
    "vectorSyncedAt": "2026-06-23 12:10",
    "errorMessage": ""
  }
]
```

### 8.29 POST /api/admin/rag-documents/upload

- 用途：上传 TXT / MD 文档并切片、向量化。
- Token：`adminToken`。
- 请求字段：`multipart/form-data`。

```text
file: 必填，txt / md
title: 可选
docType: 可选
scene: 可选
version: 可选
source: 可选
keywords: 可选
```

- 响应字段 `data`：

```json
{
  "id": 1,
  "title": "呼吸内科知识库",
  "chunkCount": 12,
  "enabled": true,
  "vectorStatus": "SYNCED"
}
```

### 8.30 POST /api/admin/rag-documents/{documentId}/status

- 用途：启用或停用 RAG 文档。
- Token：`adminToken`。
- 路径参数：

```text
documentId: RAG 文档 ID
```

- 请求字段：

```json
{
  "enabled": true
}
```

- 响应字段 `data`：

```json
{
  "id": 1,
  "enabled": true
}
```

### 8.31 POST /api/admin/rag-documents/{documentId}/resync

- 用途：重新向量化 RAG 文档。
- Token：`adminToken`。
- 路径参数：

```text
documentId: RAG 文档 ID
```

- 请求字段：无。
- 响应字段 `data`：

```json
{
  "id": 1,
  "vectorStatus": "SYNCING",
  "message": "已触发重新向量化"
}
```

### 8.32 GET /api/admin/ai-config

- 用途：读取 AI 配置。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：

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
    "apiKeyMasked": "sk-***",
    "model": "Qwen/Qwen2.5-72B-Instruct",
    "timeoutSeconds": 60
  },
  "embedding": {
    "baseUrl": "https://api.siliconflow.cn/v1",
    "apiKeyMasked": "sk-***",
    "model": "Qwen/Qwen3-Embedding-8B",
    "timeoutSeconds": 60
  },
  "chroma": {
    "baseUrl": "http://localhost:8000",
    "collectionName": "cloudbrain"
  }
}
```

### 8.33 POST /api/admin/ai-config/save

- 用途：保存 AI 配置。
- Token：`adminToken`。
- 请求字段：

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

- 响应字段 `data`：同 `GET /api/admin/ai-config`，真实 `apiKey` 不回显。

### 8.34 GET /api/admin/disease-rules

- 用途：疾病规则列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
keyword: 可选，疾病名 / 科室 / 关键词
```

- 响应字段 `data`：

```json
[
  {
    "id": 1,
    "diseaseName": "呼吸道感染",
    "aliases": "感冒,上呼吸道感染",
    "departmentName": "呼吸内科",
    "riskLevel": "中风险",
    "enabled": true
  }
]
```

### 8.35 POST /api/admin/disease-rule/save

- 用途：保存疾病规则。
- Token：`adminToken`。
- 请求字段：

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

- 响应字段 `data`：

```json
{
  "id": 1,
  "diseaseName": "呼吸道感染",
  "enabled": true
}
```

### 8.36 POST /api/admin/disease-rule/status

- 用途：启用或停用疾病规则。
- Token：`adminToken`。
- 请求字段：

```json
{
  "id": 1,
  "enabled": true
}
```

- 响应字段 `data`：

```json
{
  "id": 1,
  "enabled": true
}
```

### 8.37 GET /api/admin/indicator-rules

- 用途：检查/检验指标规则列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
resultType: 可选，EXAM / LAB
keyword: 可选，项目名 / 指标名 / 关键词
```

- 响应字段 `data`：

```json
[
  {
    "id": 1,
    "resultType": "LAB",
    "itemName": "血常规",
    "indicatorName": "白细胞",
    "riskLevel": "中风险",
    "enabled": true
  }
]
```

### 8.38 POST /api/admin/indicator-rule/save

- 用途：保存检查/检验指标规则。
- Token：`adminToken`。
- 请求字段：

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

- 响应字段 `data`：

```json
{
  "id": 1,
  "resultType": "LAB",
  "enabled": true
}
```

### 8.39 POST /api/admin/indicator-rule/status

- 用途：启用或停用检查/检验指标规则。
- Token：`adminToken`。
- 请求字段：

```json
{
  "id": 1,
  "enabled": true
}
```

- 响应字段 `data`：

```json
{
  "id": 1,
  "enabled": true
}
```

### 8.40 GET /api/admin/notification-templates

- 用途：通知模板列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
keyword: 可选，消息类型 / 场景名
```

- 响应字段 `data`：

```json
[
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
    "updatedAt": "2026-06-23 12:00"
  }
]
```

### 8.41 GET /api/admin/notification-templates/{id}

- 用途：通知模板详情。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：

```text
id: 通知模板 ID
```

- Query 参数：无。
- 响应字段 `data`：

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

### 8.42 POST /api/admin/notification-templates/save

- 用途：保存通知模板。
- Token：`adminToken`。
- 请求字段：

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

- 响应字段 `data`：

```json
{
  "id": 1,
  "templateEnabled": true,
  "websocketEnabled": true,
  "sseEnabled": true
}
```

### 8.43 POST /api/admin/notification-templates/status

- 用途：启停通知模板或实时渠道。
- Token：`adminToken`。
- 请求字段：

```json
{
  "id": 1,
  "templateEnabled": true,
  "websocketEnabled": true,
  "sseEnabled": true
}
```

- 响应字段 `data`：

```json
{
  "id": 1,
  "templateEnabled": true,
  "websocketEnabled": true,
  "sseEnabled": true
}
```

### 8.44 GET /api/admin/notification-audit

- 用途：通知审计列表。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：

```text
receiverType: 可选，PATIENT / DOCTOR / ADMIN
messageType: 可选，通知类型
status: 可选，业务状态
deliveryStatus: 可选，PENDING / DELIVERED / ACKED / FAILED
keyword: 可选，标题 / 内容 / 接收方
```

- 响应字段 `data`：

```json
[
  {
    "id": 1,
    "eventId": "NOTIFY-xxx",
    "receiverType": "PATIENT",
    "receiverId": 1,
    "messageType": "EXAM_RESULT_COMPLETED",
    "title": "检查结果已完成",
    "content": "胸部 CT 结果已完成",
    "read": false,
    "deliveryStatus": "DELIVERED",
    "retryCount": 0,
    "createdAt": "2026-06-23 12:00"
  }
]
```

### 8.45 GET /api/notifications

- 用途：管理端通知铃铛或通知列表，如页面接入。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：无。
- Query 参数：无。
- 响应字段 `data`：同患者端 `GET /api/notifications`。

### 8.46 POST /api/notifications/{id}/read

- 用途：管理端标记通知已读，如页面接入。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：

```text
id: 通知 ID
```

- Query 参数：无。
- 响应字段 `data`：同患者端 `POST /api/notifications/{id}/read`。

## 9. 状态枚举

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

## 10. 页面与接口对应关系

### 10.1 患者端

| 页面 | 主要接口 |
|---|---|
| 登录/注册 | `POST /api/auth/captcha/send`、`POST /api/patient/login`、`POST /api/patient/register` |
| 首页 | `GET /api/patient/home/summary` |
| AI 分诊 | `POST /api/ai/consult/chat/stream`、`POST /api/triage/consult`、`GET /api/triage/result/{triageId}` |
| 挂号 | `GET /api/department/list`、`GET /api/doctor/list`、`GET /api/registration/queue-estimate`、`POST /api/registration/create` |
| 挂号记录 | `GET /api/registration/list`、`GET /api/registration/detail/{registrationId}`、`POST /api/registration/cancel` |
| 病历 | `GET /api/medical-record/list`、`GET /api/medical-record/detail/{recordId}` |
| 处方 | `GET /api/prescription/list`、`GET /api/prescription/detail/{prescriptionId}` |
| 检查/检验结果 | `GET /api/exam-result/list`、`GET /api/exam-result/detail/{examId}`、`GET /api/lab-result/list`、`GET /api/lab-result/detail/{labId}` |
| 健康建议 | `GET /api/health-advice/latest`、`POST /api/ai/health-advice/generate/stream` |
| 通知 | `GET /api/notifications`、`POST /api/notifications/{id}/read`、`ws://localhost:8080/ws/notifications` |

### 10.2 医生端

| 页面 | 主要接口 |
|---|---|
| 登录 | `POST /api/doctor/login` |
| 工作台 | `GET /api/doctor/workbench`、`GET /api/doctor/today-statistics` |
| 患者列表 | `GET /api/registration/doctor/list` |
| 患者详情 | `GET /api/registration/doctor/detail/{registrationId}` |
| 问诊记录 | `POST /api/consultation/save` |
| AI 病历 | `POST /api/medical-record/generate/stream`、`POST /api/medical-record/save` |
| 病历首页 | `GET /api/medical-record/doctor/list`、`GET /api/medical-record/doctor/detail/{recordId}` |
| 开具处方 | `POST /api/prescription/check/stream`、`POST /api/prescription/create` |
| 检查申请 | `GET /api/exam-item/list`、`POST /api/exam-order/create` |
| 检验申请 | `GET /api/lab-item/list`、`POST /api/lab-order/create` |
| 门诊确认 | `POST /api/registration/doctor/complete` |
| 检查结果 | `GET /api/exam-order/doctor/result-list` |
| 检验结果 | `GET /api/lab-order/doctor/result-list` |
| 检查医生 | `GET /api/exam-order/exam-doctor/list`、`POST /api/exam-order/exam-doctor/start`、`POST /api/exam-order/exam-doctor/complete` |
| 检验医生 | `GET /api/lab-order/lab-doctor/list`、`POST /api/lab-order/lab-doctor/start`、`POST /api/lab-order/lab-doctor/complete` |
| 药房 | `GET /api/pharmacy/dispense/list`、`POST /api/pharmacy/dispense/confirm`、`GET /api/pharmacy/return/list`、`POST /api/pharmacy/return/confirm`、`GET /api/pharmacy/inventory/list`、`PUT /api/pharmacy/inventory/update`、`GET /api/pharmacy/transaction/list` |
| 通知 | `GET /api/notifications`、`POST /api/notifications/{id}/read`、`ws://localhost:8080/ws/notifications` |

### 10.3 管理端

| 页面 | 主要接口 |
|---|---|
| 登录 | `POST /api/admin/login` |
| 首页概览 | `GET /api/admin/users/patients`、`GET /api/admin/users/doctors`、`GET /api/admin/departments`、`GET /api/admin/drugs`、`GET /api/admin/ai-logs` |
| 患者管理 | `GET /api/admin/users/patients`、`POST /api/admin/patient/save`、`POST /api/admin/patient/status` |
| 医生账号管理 | `GET /api/admin/users/doctors`、`POST /api/admin/doctor-account/save`、`POST /api/admin/doctor-account/status` |
| 科室管理 | `GET /api/admin/departments`、`POST /api/admin/department/save`、`POST /api/admin/department/status` |
| 排班管理 | `GET /api/admin/doctors`、`GET /api/admin/schedules`、`POST /api/admin/schedule/save`、`POST /api/admin/schedule/status`、`POST /api/admin/schedule/ai-generate` |
| 药品/库存管理 | `GET /api/admin/drugs`、`POST /api/admin/drug/save`、`POST /api/admin/drug/status` |
| 检查/检验项目 | `GET /api/admin/exam-items`、`GET /api/admin/lab-items` |
| 知识库 Prompt | `GET /api/admin/ai-prompts`、`POST /api/admin/ai-prompts/save`、`POST /api/admin/ai-prompts/status` |
| RAG 文档 | `GET /api/admin/rag-documents`、`GET /api/admin/rag-documents/{documentId}`、`GET /api/admin/rag-documents/{documentId}/chunks`、`POST /api/admin/rag-documents/upload`、`POST /api/admin/rag-documents/{documentId}/status`、`POST /api/admin/rag-documents/{documentId}/resync` |
| 规则库 | `GET /api/admin/disease-rules`、`POST /api/admin/disease-rule/save`、`POST /api/admin/disease-rule/status`、`GET /api/admin/indicator-rules`、`POST /api/admin/indicator-rule/save`、`POST /api/admin/indicator-rule/status` |
| AI 配置 | `GET /api/admin/ai-config`、`POST /api/admin/ai-config/save` |
| 通知模板 | `GET /api/admin/notification-templates`、`GET /api/admin/notification-templates/{id}`、`POST /api/admin/notification-templates/save`、`POST /api/admin/notification-templates/status` |
| 通知审计 | `GET /api/admin/notification-audit` |

## 11. 数据库交接口径

前端 worker 不需要直接操作数据库，但需要理解数据归属和状态来源。

| 环境 | 数据库 |
|---|---|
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
