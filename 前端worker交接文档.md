# 前端 Worker 交接文档

> 更新时间：2026-06-24
> 交接对象：负责患者端、医生端、管理端页面与接口联调的前端 worker。
> 后端统一入口：`http://localhost:8080`。
> 本文按角色大类分为：患者端、医生端、管理端。医生端内部包含门诊医生、检查医生、检验医生、药房管理员四种登录角色。已融合五项扩展功能接口：药房批次库存与拆零、医疗设备、医生排班 Slot、诊疗统计/可视化、RBAC。

## 1. 联调总入口


| 项目              | 地址                                     |
| ----------------- | ---------------------------------------- |
| API Gateway       | `http://localhost:8080`                  |
| Knife4j / Swagger | `http://localhost:8080/doc.html`         |
| 患者端            | `http://127.0.0.1:5173`                  |
| 医生端            | `http://127.0.0.1:5174`                  |
| 管理端            | `http://127.0.0.1:5175` 或 Vite 实际端口 |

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


| HTTP / code | 前端处理                                         |
| ----------- | ------------------------------------------------ |
| `200`       | 使用`data` 渲染                                  |
| `400`       | 表单参数错误，展示`message`                      |
| `401`       | token 失效或未登录，清理当前端登录态并跳转登录页 |
| `403`       | 角色不允许访问，展示无权限                       |
| `404`       | 数据不存在，展示空态                             |
| `409`       | 状态冲突，例如重复开方、已完成后再次操作         |
| `500`       | 后端异常，展示通用错误并保留重试按钮             |

需要登录的接口统一请求头：

```http
Authorization: Bearer <token>
```

## 3. Token、账号与角色


| 端     | 登录接口                  | 本地存储建议 key |
| ------ | ------------------------- | ---------------- |
| 患者端 | `POST /api/patient/login` | `patientToken`   |
| 医生端 | `POST /api/doctor/login`  | `doctorToken`    |
| 管理端 | `POST /api/admin/login`   | `adminToken`     |

演示账号：


| 账号          | 密码     | 角色                             |
| ------------- | -------- | -------------------------------- |
| `patient001`  | `123456` | 患者                             |
| `doctor001`   | `123456` | 门诊医生，当前绑定张明远         |
| `doctor002`   | `123456` | 门诊医生，当前绑定呼吸内科张医生 |
| `exam001`     | `123456` | 检查医生                         |
| `lab001`      | `123456` | 检验医生                         |
| `pharmacy001` | `123456` | 药房管理员                       |
| `admin`       | `123456` | 系统管理员                       |
| `ops001`      | `123456` | 运维管理员                       |
| `audit001`    | `123456` | 审计管理员                       |

## 4. SSE 流式协议

流式接口统一使用 `POST + fetch`，不要用原生 `EventSource`，因为需要携带 JWT Header。

```http
POST <stream-api>
Accept: text/event-stream
Authorization: Bearer <token>
```

事件类型：


| event   | 含义           | 前端处理                         |
| ------- | -------------- | -------------------------------- |
| `start` | 开始生成       | 开启 loading                     |
| `delta` | 分段文本       | 追加显示                         |
| `final` | 完整结构化结果 | 填充最终表单、审核结果或建议卡片 |
| `error` | 错误信息       | 展示错误，可回退同步接口         |
| `done`  | 流结束         | 关闭 loading                     |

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

### 6.12 GET /api/triage/result/ {triageId}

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

### 6.17 GET /api/registration/detail/ {registrationId}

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

### 6.21 GET /api/medical-record/detail/ {recordId}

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

### 6.23 GET /api/prescription/detail/ {prescriptionId}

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

### 6.25 GET /api/exam-result/detail/ {examId}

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

### 6.27 GET /api/lab-result/detail/ {labId}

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

### 6.32 POST /api/notifications/ {id}/read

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

### 6.33 患者预约排班 Slot 扩展 API

> 来源：五项扩展功能接口交接文档。用于患者端按真实 `doctor_schedule / doctor_schedule_slot` 展示可预约号源。

#### 6.33.1 GET /api/registration/schedules

- 用途：患者端预约挂号选择科室和日期后，查询该科室当日可预约医生、大排班和小时间段号源。
- Token：patientToken。
- 角色要求：患者。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明                       |
| ------------ | ------ | ---- | -------------------------- |
| departmentId | number | 是   | 科室 ID                    |
| visitDate    | string | 是   | 就诊日期，格式`yyyy-MM-dd` |

- 响应字段 `data`：

```json
[
  {
    "scheduleId": 1,
    "doctorId": 2,
    "doctorName": "张医生",
    "departmentId": 1,
    "departmentName": "呼吸内科",
    "title": "副主任医师",
    "specialty": "呼吸系统疾病",
    "scheduleDate": "2026-06-24",
    "timeSlot": "08:00-12:00",
    "shiftType": "AM",
    "startTime": "08:00:00",
    "endTime": "12:00:00",
    "totalQuota": 30,
    "leftQuota": 28,
    "maxVisitCount": 30,
    "leftVisitCount": 28,
    "status": "OPEN",
    "slots": [
      {
        "slotId": 101,
        "timeSlot": "08:00:00-08:30:00",
        "slotStartTime": "08:00:00",
        "slotEndTime": "08:30:00",
        "maxVisitCount": 4,
        "leftVisitCount": 3,
        "enabled": true
      }
    ]
  }
]
```

- 前端处理说明：
  - 只展示接口返回的医生和小时间段，不要前端自行生成医生可约时间。
  - 只允许选择 `enabled=true` 且 `leftVisitCount>0` 的 slot。
  - 如果接口返回空数组，展示“该日期暂无可预约排班”。

#### 6.33.2 GET /api/registration/queue-estimate

- 用途：患者端选择医生和小时间段后，查询当前排队人数和预计等待时间。
- Token：patientToken。
- 角色要求：患者。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数      | 类型   | 必填 | 说明                              |
| --------- | ------ | ---- | --------------------------------- |
| doctorId  | number | 是   | 医生 ID                           |
| visitDate | string | 是   | 就诊日期，格式`yyyy-MM-dd`        |
| timeSlot  | string | 是   | 小时间段，例如`08:00:00-08:30:00` |

- 响应字段 `data`：

```json
{
  "doctorId": 2,
  "visitDate": "2026-06-24",
  "timeSlot": "08:00:00-08:30:00",
  "queueAheadCount": 2,
  "averageCallIntervalMinutes": 8,
  "estimatedWaitMinutes": 16,
  "estimatedStartTime": "2026-06-24T08:16:00"
}
```

- 前端处理说明：
  - 用于确认挂号页展示预计等待时间。
  - 如果返回 401，说明患者登录态过期，应引导重新登录。
  - 如果接口失败，不应阻塞医生和 slot 选择，但确认挂号前应再次调用或提示稍后重试。

#### 6.33.3 POST /api/registration/create

- 用途：患者端确认挂号，绑定具体大排班 `scheduleId` 和小时间段 `slotId`，并在后端事务内扣减大排班和小号源余量。
- Token：patientToken。
- 角色要求：患者。
- 请求字段：

```json
{
  "departmentId": 1,
  "doctorId": 2,
  "scheduleId": 1,
  "slotId": 101,
  "visitDate": "2026-06-24",
  "timeSlot": "08:00:00-08:30:00",
  "symptomDescription": "咳嗽三天，伴轻微发热",
  "paymentMethod": "ONLINE"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "registrationId": 14,
  "registrationNo": "REG20260624101030123",
  "patientName": "王五",
  "departmentId": 1,
  "departmentName": "呼吸内科",
  "doctorId": 2,
  "doctorName": "张医生",
  "doctorTitle": "副主任医师",
  "scheduleId": 1,
  "slotId": 101,
  "visitDate": "2026-06-24",
  "timeSlot": "08:00:00-08:30:00",
  "symptomDescription": "咳嗽三天，伴轻微发热",
  "queueNo": "A001",
  "queueAheadCount": 0,
  "estimatedWaitMinutes": 0,
  "estimatedStartTime": "2026-06-24T08:00:00",
  "status": "PENDING",
  "statusLabel": "待就诊",
  "paymentMethod": "ONLINE",
  "paymentStatus": "PAID",
  "feeAmount": 20.00,
  "floor": "门诊楼 3 层",
  "room": "301 诊室",
  "createdAt": "2026-06-24T10:10:30"
}
```

- 前端处理说明：
  - 优先传 `slotId`；为了兼容旧页面，也保留 `scheduleId` 和 `timeSlot`。
  - 创建成功后跳转挂号详情页或展示挂号成功页。
  - 如果 slot 已满或排班停用，后端返回业务错误，前端应提示用户重新选择时间段。

## 7. 医生端 API

医生端统一使用 `doctorToken`。同一个前端应用根据登录后返回的 `roleId` 展示不同菜单。


| roleId     | 角色       | 页面范围                                                    |
| ---------- | ---------- | ----------------------------------------------------------- |
| `doctor`   | 门诊医生   | 工作台、患者队列、问诊、病历、处方、检查/检验开单、门诊确认 |
| `exam`     | 检查医生   | 检查申请处理、检查结果录入                                  |
| `lab`      | 检验医生   | 检验申请处理、检验结果录入                                  |
| `pharmacy` | 药房管理员 | 发药、退药、库存、流水                                      |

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

### 7.5 GET /api/registration/doctor/detail/ {registrationId}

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

### 7.11 GET /api/medical-record/doctor/detail/ {recordId}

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

### 7.15 GET /api/prescription/doctor/detail/ {prescriptionId}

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

### 7.26 GET /api/exam-order/exam-doctor/detail/ {orderId}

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

### 7.32 GET /api/lab-order/lab-doctor/detail/ {orderId}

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

### 7.46 POST /api/notifications/ {id}/read

- 用途：医生端标记通知已读。
- Token：`doctorToken`。
- 请求字段：无。
- 路径参数：

```text
id: 通知 ID
```

- Query 参数：无。
- 响应字段 `data`：同患者端 `POST /api/notifications/{id}/read`。

### 7.47 药房批次库存与拆零管理扩展 API

> 来源：五项扩展功能接口交接文档。适用于医生端 `roleId=pharmacy` 的库存批次、发药、退药页面。

#### 7.47.1 GET /api/pharmacy/inventory/batches

- 用途：药房库存页面查询药品批次库存，支持按药品、批号、厂家、效期状态筛选。
- Token：doctorToken。
- 角色要求：`roleId=pharmacy`。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型    | 必填 | 说明                             |
| ------------ | ------- | ---- | -------------------------------- |
| keyword      | string  | 否   | 药品名、拼音码、批号、厂家关键词 |
| drugId       | number  | 否   | 药品 ID                          |
| expireStatus | string  | 否   | `NORMAL / NEAR_EXPIRE / EXPIRED` |
| enabled      | boolean | 否   | 是否启用                         |
| page         | number  | 否   | 页码，默认 1                     |
| pageSize     | number  | 否   | 每页数量，默认 20                |

- 响应字段 `data`：

```json
{
  "total": 1,
  "items": [
    {
      "batchId": 1,
      "drugId": 10,
      "drugName": "阿莫西林胶囊",
      "specification": "0.25g*24粒",
      "batchNo": "AMX20260601",
      "manufacturer": "示例制药厂",
      "productionDate": "2026-01-01",
      "expireDate": "2028-01-01",
      "packageUnit": "盒",
      "minUnit": "粒",
      "conversionRate": 24,
      "packageQuantity": 100,
      "minUnitQuantity": 2400,
      "lockedMinUnitQuantity": 0,
      "enabled": true,
      "expireStatus": "NORMAL",
      "location": "A区-01",
      "updatedAt": "2026-06-24T10:00:00"
    }
  ]
}
```

- 前端处理说明：
  - 成功后刷新库存批次表格。
  - 空数据展示“暂无批次库存”。
  - 过期批次用红色状态标记，近效期用橙色状态标记。

#### 7.47.2 POST /api/pharmacy/inventory/batch/save

- 用途：新增或编辑药品批次库存。
- Token：doctorToken。
- 角色要求：`roleId=pharmacy`。
- 请求字段：

```json
{
  "batchId": 1,
  "drugId": 10,
  "batchNo": "AMX20260601",
  "manufacturer": "示例制药厂",
  "productionDate": "2026-01-01",
  "expireDate": "2028-01-01",
  "packageUnit": "盒",
  "minUnit": "粒",
  "conversionRate": 24,
  "packageQuantity": 100,
  "location": "A区-01",
  "enabled": true,
  "remark": "首批入库"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "batchId": 1,
  "drugId": 10,
  "drugName": "阿莫西林胶囊",
  "batchNo": "AMX20260601",
  "manufacturer": "示例制药厂",
  "expireDate": "2028-01-01",
  "packageUnit": "盒",
  "minUnit": "粒",
  "conversionRate": 24,
  "packageQuantity": 100,
  "minUnitQuantity": 2400,
  "enabled": true,
  "updatedAt": "2026-06-24T10:05:00"
}
```

- 前端处理说明：
  - 保存成功后关闭弹窗并刷新批次列表。
  - 批号重复时提示后端返回的业务错误。
  - `conversionRate` 必须大于 0。

#### 7.47.3 POST /api/pharmacy/inventory/batch/status

- 用途：启用或停用某个药品批次。
- Token：doctorToken。
- 角色要求：`roleId=pharmacy`。
- 请求字段：

```json
{
  "batchId": 1,
  "enabled": false,
  "remark": "批次近效期，暂停发药"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "batchId": 1,
  "enabled": false,
  "updatedAt": "2026-06-24T10:10:00"
}
```

- 前端处理说明：
  - 操作成功后刷新当前行状态。
  - 停用后该批次不参与自动分配发药。

#### 7.47.4 POST /api/pharmacy/inventory/batch/adjust

- 用途：批次库存盘点调整、报损、入库补录。
- Token：doctorToken。
- 角色要求：`roleId=pharmacy`。
- 请求字段：

```json
{
  "batchId": 1,
  "adjustType": "INCREASE",
  "quantity": 24,
  "unit": "粒",
  "reason": "盘点补录",
  "operatorName": "药房管理员"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "batchId": 1,
  "beforeMinUnitQuantity": 2400,
  "afterMinUnitQuantity": 2424,
  "transactionId": 1001,
  "transactionType": "INVENTORY_ADJUST",
  "updatedAt": "2026-06-24T10:12:00"
}
```

- 前端处理说明：
  - 成功后刷新库存和流水。
  - 调整导致库存小于 0 时展示业务错误。

#### 7.47.5 POST /api/pharmacy/dispense/confirm

- 用途：药房确认发药，并按批次扣减库存。
- Token：doctorToken。
- 角色要求：`roleId=pharmacy`。
- 请求字段：

```json
{
  "prescriptionId": 20,
  "allocationMode": "AUTO_NEAR_EXPIRE_FIRST",
  "items": [
    {
      "prescriptionItemId": 101,
      "drugId": 10,
      "quantity": 48,
      "unit": "粒",
      "batchAllocations": [
        {
          "batchId": 1,
          "quantity": 48,
          "unit": "粒"
        }
      ]
    }
  ],
  "remark": "窗口发药"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "prescriptionId": 20,
  "prescriptionStatus": "DISPENSED",
  "transactionIds": [1002],
  "items": [
    {
      "drugId": 10,
      "drugName": "阿莫西林胶囊",
      "batchId": 1,
      "batchNo": "AMX20260601",
      "deductedMinUnitQuantity": 48,
      "leftMinUnitQuantity": 2376
    }
  ],
  "dispensedAt": "2026-06-24T10:20:00"
}
```

- 前端处理说明：
  - 成功后处方进入“已发药”。
  - 库存不足时提示具体药品和批次。
  - 自动分配时前端可不传 `batchAllocations`，后端返回实际扣减批次。

#### 7.47.6 POST /api/pharmacy/return/confirm

- 用途：药房确认退药，并按批次回补库存。
- Token：doctorToken。
- 角色要求：`roleId=pharmacy`。
- 请求字段：

```json
{
  "prescriptionId": 20,
  "returnMode": "ORIGINAL_BATCH",
  "reason": "患者未使用退回",
  "items": [
    {
      "prescriptionItemId": 101,
      "drugId": 10,
      "quantity": 24,
      "unit": "粒",
      "batchReturns": [
        {
          "batchId": 1,
          "quantity": 24,
          "unit": "粒"
        }
      ]
    }
  ],
  "remark": "包装完好"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "prescriptionId": 20,
  "prescriptionStatus": "RETURNED_PARTIAL",
  "transactionIds": [1003],
  "items": [
    {
      "drugId": 10,
      "drugName": "阿莫西林胶囊",
      "batchId": 1,
      "batchNo": "AMX20260601",
      "returnedMinUnitQuantity": 24,
      "leftMinUnitQuantity": 2400
    }
  ],
  "returnedAt": "2026-06-24T10:30:00"
}
```

- 前端处理说明：
  - 成功后刷新处方状态、库存和流水。
  - 退药数量超过已发数量时提示业务错误。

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

### 8.27 GET /api/admin/rag-documents/ {documentId}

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

### 8.28 GET /api/admin/rag-documents/ {documentId}/chunks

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

### 8.30 POST /api/admin/rag-documents/ {documentId}/status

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

### 8.31 POST /api/admin/rag-documents/ {documentId}/resync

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

### 8.41 GET /api/admin/notification-templates/ {id}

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

### 8.46 POST /api/notifications/ {id}/read

- 用途：管理端标记通知已读，如页面接入。
- Token：`adminToken`。
- 请求字段：无。
- 路径参数：

```text
id: 通知 ID
```

- Query 参数：无。
- 响应字段 `data`：同患者端 `POST /api/notifications/{id}/read`。

### 8.47 医生排班与号源管理增强 API

> 来源：五项扩展功能接口交接文档。用于管理端维护上午/下午大排班和 30 分钟 Slot 小号源。

#### 8.47.1 GET /api/admin/schedules

- 用途：管理端排班管理页面查询医生大排班和 30 分钟小号源段。
- Token：adminToken。
- 角色要求：管理员。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数     | 类型   | 必填 | 说明                            |
| -------- | ------ | ---- | ------------------------------- |
| doctorId | number | 否   | 医生 ID，不传则查询全部医生排班 |
| dateFrom | string | 否   | 开始日期，格式`yyyy-MM-dd`      |
| dateTo   | string | 否   | 结束日期，格式`yyyy-MM-dd`      |

- 响应字段 `data`：

```json
[
  {
    "scheduleId": 1,
    "doctorId": 2,
    "doctorName": "张医生",
    "departmentId": null,
    "departmentName": "呼吸内科",
    "scheduleDate": "2026-06-24",
    "timeSlot": "08:00-12:00",
    "shiftType": "AM",
    "startTime": "08:00:00",
    "endTime": "12:00:00",
    "totalQuota": 30,
    "leftQuota": 28,
    "maxVisitCount": 30,
    "leftVisitCount": 28,
    "status": "OPEN",
    "enabled": true,
    "slots": [
      {
        "slotId": 101,
        "timeSlot": "08:00:00-08:30:00",
        "slotStartTime": "08:00:00",
        "slotEndTime": "08:30:00",
        "maxVisitCount": 4,
        "leftVisitCount": 3,
        "enabled": true
      }
    ],
    "updatedAt": null
  }
]
```

- 前端处理说明：
  - 排班列表按 `scheduleDate`、`startTime` 展示。
  - `enabled=false` 或 `status=STOPPED` 显示停用状态。
  - `leftVisitCount=0` 或 `status=FULL` 显示已满，不允许患者端继续预约。

#### 8.47.2 POST /api/admin/schedule/save

- 用途：管理端新增或编辑医生某天上午/下午大排班，并可维护该排班下的 30 分钟小号源段。
- Token：adminToken。
- 角色要求：管理员。
- 请求字段：

```json
{
  "scheduleId": null,
  "doctorId": 2,
  "scheduleDate": "2026-06-24",
  "timeSlot": "08:00-12:00",
  "shiftType": "AM",
  "startTime": "08:00:00",
  "endTime": "12:00:00",
  "totalQuota": 30,
  "leftQuota": 30,
  "maxVisitCount": 30,
  "leftVisitCount": 30,
  "enabled": true,
  "slots": [
    {
      "slotId": null,
      "slotStartTime": "08:00:00",
      "slotEndTime": "08:30:00",
      "maxVisitCount": 4,
      "leftVisitCount": 4,
      "enabled": true
    },
    {
      "slotId": null,
      "slotStartTime": "08:30:00",
      "slotEndTime": "09:00:00",
      "maxVisitCount": 4,
      "leftVisitCount": 4,
      "enabled": true
    }
  ]
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "scheduleId": 1,
  "doctorId": 2,
  "doctorName": "张医生",
  "departmentId": null,
  "departmentName": "呼吸内科",
  "scheduleDate": "2026-06-24",
  "timeSlot": "08:00-12:00",
  "shiftType": "AM",
  "startTime": "08:00:00",
  "endTime": "12:00:00",
  "totalQuota": 30,
  "leftQuota": 30,
  "maxVisitCount": 30,
  "leftVisitCount": 30,
  "status": "OPEN",
  "enabled": true,
  "slots": [
    {
      "slotId": 101,
      "timeSlot": "08:00:00-08:30:00",
      "slotStartTime": "08:00:00",
      "slotEndTime": "08:30:00",
      "maxVisitCount": 4,
      "leftVisitCount": 4,
      "enabled": true
    }
  ],
  "updatedAt": null
}
```

- 前端处理说明：
  - 新增时 `scheduleId` 传 `null`，编辑时传已有 `scheduleId`。
  - `shiftType` 只支持 `AM / PM`；如果不传，后端会根据 `startTime` 推断。
  - 不传 `slots` 时，后端会按 30 分钟自动生成小号源段。
  - `slots.maxVisitCount` 总和不能超过大排班 `maxVisitCount`，否则后端返回业务错误。
  - 同一医生、同一天、同一 `shiftType` 重复新增时，后端返回 `400`，提示排班已存在。

#### 8.47.3 POST /api/admin/schedule/status

- 用途：管理端启用或停用某个大排班；停用大排班时，其下小号源段同步停用。
- Token：adminToken。
- 角色要求：管理员。
- 请求字段：

```json
{
  "scheduleId": 1,
  "enabled": false
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "scheduleId": 1,
  "doctorId": 2,
  "doctorName": "张医生",
  "departmentId": null,
  "departmentName": "呼吸内科",
  "scheduleDate": "2026-06-24",
  "timeSlot": "08:00-12:00",
  "shiftType": "AM",
  "startTime": "08:00:00",
  "endTime": "12:00:00",
  "totalQuota": 30,
  "leftQuota": 28,
  "maxVisitCount": 30,
  "leftVisitCount": 28,
  "status": "OPEN",
  "enabled": false,
  "slots": [
    {
      "slotId": 101,
      "timeSlot": "08:00:00-08:30:00",
      "slotStartTime": "08:00:00",
      "slotEndTime": "08:30:00",
      "maxVisitCount": 4,
      "leftVisitCount": 3,
      "enabled": false
    }
  ],
  "updatedAt": null
}
```

- 前端处理说明：
  - 停用成功后刷新排班列表。
  - 停用排班不删除历史挂号记录。
  - 已被患者占用的号源不应在前端直接清零，数量以接口返回为准。

#### 8.47.4 POST /api/admin/schedule/ai-generate

- 用途：管理端按医生、起始日期和天数批量生成排班。当前真实实现为规则生成，不依赖真实 AI 模型。
- Token：adminToken。
- 角色要求：管理员。
- 请求字段：

```json
{
  "doctorId": 2,
  "startDate": "2026-06-24",
  "days": 7,
  "totalQuota": 30,
  "timeSlots": ["08:00-12:00", "14:00-17:00"]
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
[
  {
    "scheduleId": 1,
    "doctorId": 2,
    "doctorName": "张医生",
    "departmentId": null,
    "departmentName": "呼吸内科",
    "scheduleDate": "2026-06-24",
    "timeSlot": "08:00-12:00",
    "shiftType": "AM",
    "startTime": "08:00:00",
    "endTime": "12:00:00",
    "totalQuota": 30,
    "leftQuota": 30,
    "maxVisitCount": 30,
    "leftVisitCount": 30,
    "status": "OPEN",
    "enabled": true,
    "slots": [
      {
        "slotId": 101,
        "timeSlot": "08:00:00-08:30:00",
        "slotStartTime": "08:00:00",
        "slotEndTime": "08:30:00",
        "maxVisitCount": 4,
        "leftVisitCount": 4,
        "enabled": true
      }
    ],
    "updatedAt": null
  }
]
```

- 前端处理说明：
  - `days` 支持 1 到 31。
  - 不传 `timeSlots` 时默认生成 `08:00-12:00` 和 `14:00-17:00`。
  - 已存在的同医生、同日期、同班次排班不会重复创建。

### 8.48 医疗设备管理 API

> 来源：五项扩展功能接口交接文档。用于管理端维护设备分类、设备状态、维修记录、使用记录和异常统计。

#### 8.48.1 GET /api/admin/devices/categories

- 用途：设备管理页面加载设备分类下拉和分类列表。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数    | 类型    | 必填 | 说明               |
| ------- | ------- | ---- | ------------------ |
| enabled | boolean | 否   | 是否只查询启用分类 |

- 响应字段 `data`：

```json
{
  "items": [
    {
      "categoryId": 1,
      "categoryName": "影像设备",
      "categoryCode": "IMG",
      "enabled": true,
      "deviceCount": 8,
      "remark": "CT、超声等"
    }
  ]
}
```

- 前端处理说明：
  - 用于分类表格和设备保存弹窗下拉。
  - 空数据展示“暂无设备分类”。

#### 8.48.2 POST /api/admin/devices/category/save

- 用途：新增或编辑设备分类。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：

```json
{
  "categoryId": 1,
  "categoryName": "影像设备",
  "categoryCode": "IMG",
  "enabled": true,
  "remark": "CT、超声等"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "categoryId": 1,
  "categoryName": "影像设备",
  "categoryCode": "IMG",
  "enabled": true,
  "updatedAt": "2026-06-24T11:00:00"
}
```

- 前端处理说明：
  - 保存成功后关闭弹窗并刷新分类列表。
  - 分类编码重复时显示业务错误。

#### 8.48.3 POST /api/admin/devices/category/status

- 用途：启用或停用设备分类。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：

```json
{
  "categoryId": 1,
  "enabled": false,
  "remark": "暂不使用"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "categoryId": 1,
  "enabled": false,
  "updatedAt": "2026-06-24T11:05:00"
}
```

- 前端处理说明：
  - 停用分类后新增设备不可选择该分类。

#### 8.48.4 GET /api/admin/devices

- 用途：设备管理页面查询设备列表。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明                                         |
| ------------ | ------ | ---- | -------------------------------------------- |
| keyword      | string | 否   | 设备编号、名称、型号关键词                   |
| categoryId   | number | 否   | 分类 ID                                      |
| departmentId | number | 否   | 科室 ID                                      |
| status       | string | 否   | `ENABLED / STOPPED / MAINTENANCE / ABNORMAL` |
| page         | number | 否   | 页码                                         |
| pageSize     | number | 否   | 每页数量                                     |

- 响应字段 `data`：

```json
{
  "total": 1,
  "items": [
    {
      "deviceId": 1,
      "deviceCode": "CT-001",
      "deviceName": "胸部 CT",
      "categoryId": 1,
      "categoryName": "影像设备",
      "departmentId": 3,
      "departmentName": "影像科",
      "manufacturer": "示例厂家",
      "model": "CT-X100",
      "location": "门诊楼 3 层 CT 室",
      "status": "ENABLED",
      "purchaseDate": "2025-01-01",
      "lastMaintenanceAt": "2026-06-20T10:00:00",
      "usageCount": 128,
      "maintenanceCount": 3,
      "abnormalCount": 1
    }
  ]
}
```

- 前端处理说明：
  - 用于设备列表或编辑弹窗回显。
  - 404 时展示“设备不存在或已删除”。

#### 8.48.5 GET /api/admin/devices/ {deviceId}

- 用途：设备详情页或编辑弹窗按设备 ID 查询完整设备信息。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数     | 类型   | 必填 | 说明    |
| -------- | ------ | ---- | ------- |
| deviceId | number | 是   | 设备 ID |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "deviceId": 1,
  "deviceCode": "CT-001",
  "deviceName": "胸部 CT",
  "categoryId": 1,
  "categoryName": "影像设备",
  "departmentId": 3,
  "departmentName": "影像科",
  "manufacturer": "示例厂家",
  "model": "CT-X100",
  "location": "门诊楼 3 层 CT 室",
  "status": "ENABLED",
  "purchaseDate": "2025-01-01",
  "lastMaintenanceAt": "2026-06-20T10:00:00",
  "usageCount": 128,
  "maintenanceCount": 3,
  "abnormalCount": 1,
  "remark": "常规检查设备",
  "createdAt": "2026-06-20T09:00:00",
  "updatedAt": "2026-06-24T11:10:00"
}
```

- 前端处理说明：
  - 用于设备详情页展示和编辑弹窗回填。
  - 404 时展示“设备不存在或已删除”。

#### 8.48.6 POST /api/admin/devices/save

- 用途：新增或编辑医疗设备。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：

```json
{
  "deviceId": 1,
  "deviceCode": "CT-001",
  "deviceName": "胸部 CT",
  "categoryId": 1,
  "departmentId": 3,
  "manufacturer": "示例厂家",
  "model": "CT-X100",
  "location": "门诊楼 3 层 CT 室",
  "status": "ENABLED",
  "purchaseDate": "2025-01-01",
  "remark": "常规检查设备"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "deviceId": 1,
  "deviceCode": "CT-001",
  "deviceName": "胸部 CT",
  "categoryName": "影像设备",
  "departmentName": "影像科",
  "status": "ENABLED",
  "updatedAt": "2026-06-24T11:15:00"
}
```

- 前端处理说明：
  - 保存成功后刷新设备列表。
  - 设备编号重复时展示业务错误。

#### 8.48.7 POST /api/admin/devices/status

- 用途：变更设备启用、停用、维修、异常状态。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：

```json
{
  "deviceId": 1,
  "status": "MAINTENANCE",
  "remark": "例行维护"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "deviceId": 1,
  "status": "MAINTENANCE",
  "updatedAt": "2026-06-24T11:20:00"
}
```

- 前端处理说明：
  - 维修或停用状态设备不可被检查申请自动分配。

#### 8.48.8 POST /api/admin/devices/maintenance/save

- 用途：登记设备维修、保养、异常处理记录。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：

```json
{
  "maintenanceId": 1,
  "deviceId": 1,
  "maintenanceType": "REPAIR",
  "description": "设备启动异常",
  "result": "更换电源模块后恢复",
  "operatorName": "设备管理员",
  "maintenanceTime": "2026-06-24T11:30:00",
  "nextMaintenanceDate": "2026-09-24",
  "remark": "已恢复使用"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "maintenanceId": 1,
  "deviceId": 1,
  "deviceName": "胸部 CT",
  "maintenanceType": "REPAIR",
  "result": "更换电源模块后恢复",
  "maintenanceTime": "2026-06-24T11:30:00",
  "deviceStatus": "ENABLED"
}
```

- 前端处理说明：
  - 保存后刷新设备详情中的维护记录。

#### 8.48.9 GET /api/admin/devices/usage-records

- 用途：查询设备使用记录，支持追溯检查申请关联。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数        | 类型   | 必填 | 说明     |
| ----------- | ------ | ---- | -------- |
| deviceId    | number | 否   | 设备 ID  |
| startDate   | string | 否   | 开始日期 |
| endDate     | string | 否   | 结束日期 |
| patientName | string | 否   | 患者姓名 |
| page        | number | 否   | 页码     |
| pageSize    | number | 否   | 每页数量 |

- 响应字段 `data`：

```json
{
  "total": 1,
  "items": [
    {
      "usageId": 1,
      "deviceId": 1,
      "deviceName": "胸部 CT",
      "examOrderId": 88,
      "examOrderNo": "EXO202606240001",
      "patientName": "王小明",
      "doctorName": "张医生",
      "usedAt": "2026-06-24T12:00:00",
      "resultStatus": "COMPLETED"
    }
  ]
}
```

- 前端处理说明：
  - 用于设备详情页和使用记录页。

#### 8.48.10 GET /api/admin/devices/statistics

- 用途：设备异常统计、使用率统计和维护统计。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明     |
| ------------ | ------ | ---- | -------- |
| startDate    | string | 否   | 开始日期 |
| endDate      | string | 否   | 结束日期 |
| departmentId | number | 否   | 科室 ID  |
| categoryId   | number | 否   | 分类 ID  |

- 响应字段 `data`：

```json
{
  "totalDevices": 20,
  "enabledDevices": 16,
  "maintenanceDevices": 2,
  "abnormalDevices": 2,
  "usageRate": 0.76,
  "maintenanceCount": 12,
  "abnormalCount": 3,
  "topDevices": [
    {
      "deviceId": 1,
      "deviceName": "胸部 CT",
      "usageCount": 128
    }
  ]
}
```

- 前端处理说明：
  - 用于设备管理首页统计卡片。

### 8.49 诊疗数据统计 API

> 来源：五项扩展功能接口交接文档。用于管理端 dashboard 和统计报表读取诊疗运营指标。

#### 8.49.1 GET /api/admin/statistics/overview

- 用途：管理端首页概览统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明     |
| ------------ | ------ | ---- | -------- |
| startDate    | string | 否   | 开始日期 |
| endDate      | string | 否   | 结束日期 |
| departmentId | number | 否   | 科室 ID  |
| doctorId     | number | 否   | 医生 ID  |

- 响应字段 `data`：

```json
{
  "visitCount": 120,
  "completedVisitCount": 96,
  "prescriptionCount": 80,
  "examOrderCount": 30,
  "labOrderCount": 45,
  "pharmacyDispenseCount": 70,
  "deviceUsageCount": 28,
  "highRiskCount": 5
}
```

- 前端处理说明：
  - 用于统计卡片。
  - 无数据时显示 0。

#### 8.49.2 GET /api/admin/statistics/visits/trend

- 用途：查询门诊量趋势。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明                 |
| ------------ | ------ | ---- | -------------------- |
| startDate    | string | 否   | 开始日期             |
| endDate      | string | 否   | 结束日期             |
| departmentId | number | 否   | 科室 ID              |
| doctorId     | number | 否   | 医生 ID              |
| granularity  | string | 否   | `DAY / WEEK / MONTH` |

- 响应字段 `data`：

```json
{
  "unit": "人次",
  "labels": ["2026-06-20", "2026-06-21"],
  "series": [
    {
      "name": "挂号量",
      "data": [30, 42]
    },
    {
      "name": "完成门诊量",
      "data": [24, 36]
    }
  ]
}
```

- 前端处理说明：
  - 用折线图展示。
  - 无数据展示空图表。

#### 8.49.3 GET /api/admin/statistics/departments

- 用途：按科室统计门诊、检查、处方等业务量。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明     |
| ------------ | ------ | ---- | -------- |
| startDate    | string | 否   | 开始日期 |
| endDate      | string | 否   | 结束日期 |
| departmentId | number | 否   | 科室 ID  |
| doctorId     | number | 否   | 医生 ID  |

- 响应字段 `data`：

```json
{
  "items": [
    {
      "departmentId": 1,
      "departmentName": "呼吸内科",
      "visitCount": 50,
      "completedVisitCount": 42,
      "prescriptionCount": 35,
      "examOrderCount": 10,
      "labOrderCount": 18
    }
  ]
}
```

- 前端处理说明：
  - 用于科室统计表格和柱状图。

#### 8.49.4 GET /api/admin/statistics/doctors

- 用途：医生接诊量、完成率、处方量排行。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明     |
| ------------ | ------ | ---- | -------- |
| startDate    | string | 否   | 开始日期 |
| endDate      | string | 否   | 结束日期 |
| departmentId | number | 否   | 科室 ID  |
| doctorId     | number | 否   | 医生 ID  |

- 响应字段 `data`：

```json
{
  "items": [
    {
      "doctorId": 2,
      "doctorName": "张医生",
      "departmentName": "呼吸内科",
      "visitCount": 32,
      "completedVisitCount": 28,
      "completionRate": 0.875,
      "prescriptionCount": 22,
      "highRiskPrescriptionCount": 2
    }
  ]
}
```

- 前端处理说明：
  - 用于医生排行表。

#### 8.49.5 GET /api/admin/statistics/prescriptions

- 用途：处方量、高风险处方、药品使用统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明     |
| ------------ | ------ | ---- | -------- |
| startDate    | string | 否   | 开始日期 |
| endDate      | string | 否   | 结束日期 |
| departmentId | number | 否   | 科室 ID  |
| doctorId     | number | 否   | 医生 ID  |

- 响应字段 `data`：

```json
{
  "prescriptionCount": 80,
  "approvedCount": 70,
  "rejectedCount": 3,
  "highRiskCount": 5,
  "topDrugs": [
    {
      "drugId": 10,
      "drugName": "阿莫西林胶囊",
      "quantity": 120,
      "unit": "盒"
    }
  ]
}
```

- 前端处理说明：
  - 用于处方统计卡片和药品排行。

#### 8.49.6 GET /api/admin/statistics/inspection

- 用途：检查/检验申请、完成率、异常率统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明     |
| ------------ | ------ | ---- | -------- |
| startDate    | string | 否   | 开始日期 |
| endDate      | string | 否   | 结束日期 |
| departmentId | number | 否   | 科室 ID  |
| doctorId     | number | 否   | 医生 ID  |

- 响应字段 `data`：

```json
{
  "examOrderCount": 30,
  "examCompletedCount": 24,
  "labOrderCount": 45,
  "labCompletedCount": 38,
  "abnormalResultCount": 8,
  "completionRate": 0.8267
}
```

- 前端处理说明：
  - 用于检查检验统计卡片。

#### 8.49.7 GET /api/admin/statistics/pharmacy

- 用途：药房发药、退药、库存预警统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明     |
| ------------ | ------ | ---- | -------- |
| startDate    | string | 否   | 开始日期 |
| endDate      | string | 否   | 结束日期 |
| departmentId | number | 否   | 科室 ID  |
| doctorId     | number | 否   | 医生 ID  |

- 响应字段 `data`：

```json
{
  "dispenseCount": 70,
  "returnCount": 4,
  "inventoryWarningCount": 6,
  "nearExpireBatchCount": 3,
  "expiredBatchCount": 1
}
```

- 前端处理说明：
  - 库存预警字段可跳转药品库存页面。

#### 8.49.8 GET /api/admin/statistics/devices

- 用途：设备使用率、异常率、维护次数统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明     |
| ------------ | ------ | ---- | -------- |
| startDate    | string | 否   | 开始日期 |
| endDate      | string | 否   | 结束日期 |
| departmentId | number | 否   | 科室 ID  |
| doctorId     | number | 否   | 医生 ID  |

- 响应字段 `data`：

```json
{
  "totalDevices": 20,
  "usageCount": 128,
  "maintenanceCount": 12,
  "abnormalCount": 3,
  "usageRate": 0.76
}
```

- 前端处理说明：
  - 与设备管理统计卡片共用。

### 8.50 数据可视化展示 API

> 来源：五项扩展功能接口交接文档。用于管理端图表组件读取统一 chart data。

#### 8.50.1 GET /api/admin/statistics/charts/visit-trend

- 用途：门诊量趋势折线图。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明     |
| ------------ | ------ | ---- | -------- |
| startDate    | string | 否   | 开始日期 |
| endDate      | string | 否   | 结束日期 |
| departmentId | number | 否   | 科室 ID  |
| doctorId     | number | 否   | 医生 ID  |

- 响应字段 `data`：

```json
{
  "title": "门诊量趋势",
  "chartType": "LINE",
  "unit": "人次",
  "labels": ["2026-06-20", "2026-06-21"],
  "series": [
    {
      "name": "挂号量",
      "data": [30, 42]
    }
  ]
}
```

- 前端处理说明：
  - 无数据时展示空图表，不报错。

#### 8.50.2 GET /api/admin/statistics/charts/department-distribution

- 用途：科室业务分布饼图或柱状图。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明     |
| ------------ | ------ | ---- | -------- |
| startDate    | string | 否   | 开始日期 |
| endDate      | string | 否   | 结束日期 |
| departmentId | number | 否   | 科室 ID  |
| doctorId     | number | 否   | 医生 ID  |

- 响应字段 `data`：

```json
{
  "title": "科室分布",
  "chartType": "PIE",
  "unit": "人次",
  "labels": ["呼吸内科", "心内科"],
  "series": [
    {
      "name": "挂号量",
      "data": [50, 40]
    }
  ]
}
```

- 前端处理说明：
  - 无数据时展示空图表，不报错。

#### 8.50.3 GET /api/admin/statistics/charts/doctor-ranking

- 用途：医生接诊量排行图。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明             |
| ------------ | ------ | ---- | ---------------- |
| startDate    | string | 否   | 开始日期         |
| endDate      | string | 否   | 结束日期         |
| departmentId | number | 否   | 科室 ID          |
| doctorId     | number | 否   | 医生 ID          |
| limit        | number | 否   | 前 N 名，默认 10 |

- 响应字段 `data`：

```json
{
  "title": "医生接诊排行",
  "chartType": "BAR",
  "unit": "人次",
  "labels": ["张医生", "李医生"],
  "series": [
    {
      "name": "接诊量",
      "data": [32, 28]
    }
  ]
}
```

- 前端处理说明：
  - 无数据时展示空图表，不报错。

#### 8.50.4 GET /api/admin/statistics/charts/prescription-risk

- 用途：处方风险分布图。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明     |
| ------------ | ------ | ---- | -------- |
| startDate    | string | 否   | 开始日期 |
| endDate      | string | 否   | 结束日期 |
| departmentId | number | 否   | 科室 ID  |
| doctorId     | number | 否   | 医生 ID  |

- 响应字段 `data`：

```json
{
  "title": "处方风险分布",
  "chartType": "PIE",
  "unit": "张",
  "labels": ["低风险", "中风险", "高风险"],
  "series": [
    {
      "name": "处方数量",
      "data": [60, 15, 5]
    }
  ]
}
```

- 前端处理说明：
  - 无数据时展示空图表，不报错。

#### 8.50.5 GET /api/admin/statistics/charts/device-usage

- 用途：设备使用量图表。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数         | 类型   | 必填 | 说明        |
| ------------ | ------ | ---- | ----------- |
| startDate    | string | 否   | 开始日期    |
| endDate      | string | 否   | 结束日期    |
| departmentId | number | 否   | 科室 ID     |
| doctorId     | number | 否   | 医生 ID     |
| categoryId   | number | 否   | 设备分类 ID |

- 响应字段 `data`：

```json
{
  "title": "设备使用量",
  "chartType": "BAR",
  "unit": "次",
  "labels": ["胸部 CT", "彩超"],
  "series": [
    {
      "name": "使用次数",
      "data": [128, 96]
    }
  ]
}
```

- 前端处理说明：
  - 无数据时展示空图表，不报错。

### 8.51 RBAC 用户与权限管理 API

> 来源：五项扩展功能接口交接文档。用于管理端维护角色、菜单、接口权限和账号授权。

#### 8.51.1 GET /api/admin/rbac/roles

- 用途：角色管理列表。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数    | 类型    | 必填 | 说明           |
| ------- | ------- | ---- | -------------- |
| keyword | string  | 否   | 角色编码或名称 |
| enabled | boolean | 否   | 是否启用       |

- 响应字段 `data`：

```json
{
  "items": [
    {
      "roleId": 1,
      "roleCode": "ADMIN",
      "roleName": "系统管理员",
      "enabled": true,
      "menus": ["dashboard", "users"],
      "permissions": ["admin:user:list"],
      "updatedAt": "2026-06-24T12:00:00"
    }
  ]
}
```

- 前端处理说明：
  - 用于角色表格和分配弹窗。

#### 8.51.2 POST /api/admin/rbac/role/save

- 用途：新增或编辑角色。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "roleId": 1,
  "roleCode": "ADMIN",
  "roleName": "系统管理员",
  "enabled": true,
  "remark": "管理全部后台功能"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "roleId": 1,
  "roleCode": "ADMIN",
  "roleName": "系统管理员",
  "enabled": true,
  "updatedAt": "2026-06-24T12:05:00"
}
```

- 前端处理说明：
  - 保存成功后刷新角色列表。

#### 8.51.3 POST /api/admin/rbac/role/status

- 用途：启用或停用角色。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "roleId": 1,
  "enabled": false,
  "remark": "临时停用"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "roleId": 1,
  "enabled": false,
  "updatedAt": "2026-06-24T12:10:00"
}
```

- 前端处理说明：
  - 停用角色后相关账号重新登录时不再获得该角色权限。

#### 8.51.4 GET /api/admin/rbac/menus

- 用途：菜单树管理。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数    | 类型    | 必填 | 说明                       |
| ------- | ------- | ---- | -------------------------- |
| enabled | boolean | 否   | 是否启用                   |
| appCode | string  | 否   | `ADMIN / DOCTOR / PATIENT` |

- 响应字段 `data`：

```json
{
  "items": [
    {
      "menuId": 1,
      "parentId": null,
      "menuCode": "dashboard",
      "menuName": "工作台",
      "path": "/",
      "component": "HomeView",
      "icon": "Home",
      "sortOrder": 1,
      "enabled": true,
      "children": []
    }
  ]
}
```

- 前端处理说明：
  - 用树表格展示。

#### 8.51.5 POST /api/admin/rbac/menu/save

- 用途：新增或编辑菜单。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "menuId": 1,
  "parentId": null,
  "menuCode": "dashboard",
  "menuName": "工作台",
  "path": "/",
  "component": "HomeView",
  "icon": "Home",
  "appCode": "ADMIN",
  "sortOrder": 1,
  "enabled": true
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "menuId": 1,
  "menuCode": "dashboard",
  "menuName": "工作台",
  "enabled": true,
  "updatedAt": "2026-06-24T12:15:00"
}
```

- 前端处理说明：
  - 保存成功后刷新菜单树。

#### 8.51.6 POST /api/admin/rbac/menu/status

- 用途：启用或停用菜单。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "menuId": 1,
  "enabled": false,
  "remark": "暂不显示"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "menuId": 1,
  "enabled": false,
  "updatedAt": "2026-06-24T12:20:00"
}
```

- 前端处理说明：
  - 停用后前端菜单树不展示该菜单。

#### 8.51.7 GET /api/admin/rbac/permissions

- 用途：接口权限点列表。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数    | 类型    | 必填 | 说明                     |
| ------- | ------- | ---- | ------------------------ |
| keyword | string  | 否   | 权限编码、名称、API 匹配 |
| enabled | boolean | 否   | 是否启用                 |

- 响应字段 `data`：

```json
{
  "items": [
    {
      "permissionId": 1,
      "permissionCode": "admin:user:list",
      "permissionName": "用户列表查询",
      "apiPattern": "/api/admin/users/**",
      "method": "GET",
      "enabled": true
    }
  ]
}
```

- 前端处理说明：
  - 用于权限点表格和角色分配弹窗。

#### 8.51.8 POST /api/admin/rbac/permission/save

- 用途：新增或编辑接口权限点。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "permissionId": 1,
  "permissionCode": "admin:user:list",
  "permissionName": "用户列表查询",
  "apiPattern": "/api/admin/users/**",
  "method": "GET",
  "enabled": true,
  "remark": "管理端用户查询"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "permissionId": 1,
  "permissionCode": "admin:user:list",
  "permissionName": "用户列表查询",
  "enabled": true,
  "updatedAt": "2026-06-24T12:25:00"
}
```

- 前端处理说明：
  - 保存成功后刷新权限列表。

#### 8.51.9 POST /api/admin/rbac/permission/status

- 用途：启用或停用接口权限点。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "permissionId": 1,
  "enabled": false,
  "remark": "临时停用"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "permissionId": 1,
  "enabled": false,
  "updatedAt": "2026-06-24T12:30:00"
}
```

- 前端处理说明：
  - 停用后不再作为角色授权依据。

#### 8.51.10 POST /api/admin/rbac/role/assign-menus

- 用途：给角色分配菜单。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "roleId": 1,
  "menuIds": [1, 2, 3]
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "roleId": 1,
  "menuIds": [1, 2, 3],
  "updatedAt": "2026-06-24T12:35:00"
}
```

- 前端处理说明：
  - 保存成功后刷新角色详情。

#### 8.51.11 POST /api/admin/rbac/role/assign-permissions

- 用途：给角色分配接口权限。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "roleId": 1,
  "permissionIds": [1, 2, 3]
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "roleId": 1,
  "permissionIds": [1, 2, 3],
  "updatedAt": "2026-06-24T12:40:00"
}
```

- 前端处理说明：
  - 保存成功后刷新角色详情。

#### 8.51.12 POST /api/admin/rbac/account/assign-roles

- 用途：给患者、医生、管理员账号分配角色。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
- 请求字段：

```json
{
  "accountType": "DOCTOR",
  "accountId": 2,
  "roleIds": [1, 4]
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "accountType": "DOCTOR",
  "accountId": 2,
  "roleIds": [1, 4],
  "updatedAt": "2026-06-24T12:45:00"
}
```

- 前端处理说明：
  - 保存成功后刷新账号权限展示。

#### 8.51.13 登录响应扩展说明

- 用途：患者、医生、管理员登录后返回菜单与权限，兼容旧 `roleId`。
- Token：不需要。
- 角色要求：无。
- 关联接口：`POST /api/patient/login`、`POST /api/doctor/login`、`POST /api/admin/login`。
- 请求字段：

```json
{
  "username": "admin",
  "password": "123456"
}
```

- 路径参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- Query 参数：


| 参数 | 类型 | 必填 | 说明 |
| ---- | ---- | ---- | ---- |

- 响应字段 `data`：

```json
{
  "token": "jwt-token",
  "userInfo": {
    "accountId": 1,
    "username": "admin",
    "displayName": "系统管理员",
    "roleId": "admin",
    "roleCodes": ["ADMIN"],
    "permissions": ["admin:user:list"],
    "menus": [
      {
        "menuCode": "dashboard",
        "menuName": "工作台",
        "path": "/",
        "component": "HomeView",
        "children": []
      }
    ]
  }
}
```

- 前端处理说明：
  - 保留旧 `roleId` 分流逻辑。
  - 新增菜单渲染优先使用 `menus`。
  - 按钮级控制可使用 `permissions`。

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


| 页面          | 主要接口                                                                                                                              |
| ------------- | ------------------------------------------------------------------------------------------------------------------------------------- |
| 登录/注册     | `POST /api/auth/captcha/send`、`POST /api/patient/login`、`POST /api/patient/register`                                                |
| 首页          | `GET /api/patient/home/summary`                                                                                                       |
| AI 分诊       | `POST /api/ai/consult/chat/stream`、`POST /api/triage/consult`、`GET /api/triage/result/{triageId}`                                   |
| 挂号          | `GET /api/department/list`、`GET /api/doctor/list`、`GET /api/registration/queue-estimate`、`POST /api/registration/create`           |
| 挂号记录      | `GET /api/registration/list`、`GET /api/registration/detail/{registrationId}`、`POST /api/registration/cancel`                        |
| 病历          | `GET /api/medical-record/list`、`GET /api/medical-record/detail/{recordId}`                                                           |
| 处方          | `GET /api/prescription/list`、`GET /api/prescription/detail/{prescriptionId}`                                                         |
| 检查/检验结果 | `GET /api/exam-result/list`、`GET /api/exam-result/detail/{examId}`、`GET /api/lab-result/list`、`GET /api/lab-result/detail/{labId}` |
| 健康建议      | `GET /api/health-advice/latest`、`POST /api/ai/health-advice/generate/stream`                                                         |
| 通知          | `GET /api/notifications`、`POST /api/notifications/{id}/read`、`ws://localhost:8080/ws/notifications`                                 |

### 10.2 医生端


| 页面     | 主要接口                                                                                                                                                                                                                                                       |
| -------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 登录     | `POST /api/doctor/login`                                                                                                                                                                                                                                       |
| 工作台   | `GET /api/doctor/workbench`、`GET /api/doctor/today-statistics`                                                                                                                                                                                                |
| 患者列表 | `GET /api/registration/doctor/list`                                                                                                                                                                                                                            |
| 患者详情 | `GET /api/registration/doctor/detail/{registrationId}`                                                                                                                                                                                                         |
| 问诊记录 | `POST /api/consultation/save`                                                                                                                                                                                                                                  |
| AI 病历  | `POST /api/medical-record/generate/stream`、`POST /api/medical-record/save`                                                                                                                                                                                    |
| 病历首页 | `GET /api/medical-record/doctor/list`、`GET /api/medical-record/doctor/detail/{recordId}`                                                                                                                                                                      |
| 开具处方 | `POST /api/prescription/check/stream`、`POST /api/prescription/create`                                                                                                                                                                                         |
| 检查申请 | `GET /api/exam-item/list`、`POST /api/exam-order/create`                                                                                                                                                                                                       |
| 检验申请 | `GET /api/lab-item/list`、`POST /api/lab-order/create`                                                                                                                                                                                                         |
| 门诊确认 | `POST /api/registration/doctor/complete`                                                                                                                                                                                                                       |
| 检查结果 | `GET /api/exam-order/doctor/result-list`                                                                                                                                                                                                                       |
| 检验结果 | `GET /api/lab-order/doctor/result-list`                                                                                                                                                                                                                        |
| 检查医生 | `GET /api/exam-order/exam-doctor/list`、`POST /api/exam-order/exam-doctor/start`、`POST /api/exam-order/exam-doctor/complete`                                                                                                                                  |
| 检验医生 | `GET /api/lab-order/lab-doctor/list`、`POST /api/lab-order/lab-doctor/start`、`POST /api/lab-order/lab-doctor/complete`                                                                                                                                        |
| 药房     | `GET /api/pharmacy/dispense/list`、`POST /api/pharmacy/dispense/confirm`、`GET /api/pharmacy/return/list`、`POST /api/pharmacy/return/confirm`、`GET /api/pharmacy/inventory/list`、`PUT /api/pharmacy/inventory/update`、`GET /api/pharmacy/transaction/list` |
| 通知     | `GET /api/notifications`、`POST /api/notifications/{id}/read`、`ws://localhost:8080/ws/notifications`                                                                                                                                                          |

### 10.3 管理端


| 页面          | 主要接口                                                                                                                                                                                                                                                                          |
| ------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 登录          | `POST /api/admin/login`                                                                                                                                                                                                                                                           |
| 首页概览      | `GET /api/admin/users/patients`、`GET /api/admin/users/doctors`、`GET /api/admin/departments`、`GET /api/admin/drugs`、`GET /api/admin/ai-logs`                                                                                                                                   |
| 患者管理      | `GET /api/admin/users/patients`、`POST /api/admin/patient/save`、`POST /api/admin/patient/status`                                                                                                                                                                                 |
| 医生账号管理  | `GET /api/admin/users/doctors`、`POST /api/admin/doctor-account/save`、`POST /api/admin/doctor-account/status`                                                                                                                                                                    |
| 科室管理      | `GET /api/admin/departments`、`POST /api/admin/department/save`、`POST /api/admin/department/status`                                                                                                                                                                              |
| 排班管理      | `GET /api/admin/doctors`、`GET /api/admin/schedules`、`POST /api/admin/schedule/save`、`POST /api/admin/schedule/status`、`POST /api/admin/schedule/ai-generate`                                                                                                                  |
| 药品/库存管理 | `GET /api/admin/drugs`、`POST /api/admin/drug/save`、`POST /api/admin/drug/status`                                                                                                                                                                                                |
| 检查/检验项目 | `GET /api/admin/exam-items`、`GET /api/admin/lab-items`                                                                                                                                                                                                                           |
| 知识库 Prompt | `GET /api/admin/ai-prompts`、`POST /api/admin/ai-prompts/save`、`POST /api/admin/ai-prompts/status`                                                                                                                                                                               |
| RAG 文档      | `GET /api/admin/rag-documents`、`GET /api/admin/rag-documents/{documentId}`、`GET /api/admin/rag-documents/{documentId}/chunks`、`POST /api/admin/rag-documents/upload`、`POST /api/admin/rag-documents/{documentId}/status`、`POST /api/admin/rag-documents/{documentId}/resync` |
| 规则库        | `GET /api/admin/disease-rules`、`POST /api/admin/disease-rule/save`、`POST /api/admin/disease-rule/status`、`GET /api/admin/indicator-rules`、`POST /api/admin/indicator-rule/save`、`POST /api/admin/indicator-rule/status`                                                      |
| AI 配置       | `GET /api/admin/ai-config`、`POST /api/admin/ai-config/save`                                                                                                                                                                                                                      |
| 通知模板      | `GET /api/admin/notification-templates`、`GET /api/admin/notification-templates/{id}`、`POST /api/admin/notification-templates/save`、`POST /api/admin/notification-templates/status`                                                                                             |
| 通知审计      | `GET /api/admin/notification-audit`                                                                                                                                                                                                                                               |

## 11. 数据库交接口径

前端 worker 不需要直接操作数据库，但需要理解数据归属和状态来源。


| 环境   | 数据库            |
| ------ | ----------------- |
| 运行库 | `cloudbrain`      |
| 测试库 | `cloudbrain_test` |

Flyway 迁移脚本位置：

```text
backend/admin-service/src/main/resources/db/migration
```

主要表与服务归属：


| 服务                   | 表                                                                                                                                                                                                      |
| ---------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `auth-service`         | `patient`、`doctor_account`、`admin_account`                                                                                                                                                            |
| `registration-service` | `department`、`doctor`、`doctor_schedule`、`registration`                                                                                                                                               |
| `outpatient-service`   | `consultation_record`、`medical_record`                                                                                                                                                                 |
| `prescription-service` | `prescription`、`prescription_item`、`pharmacy_inventory`、`pharmacy_transaction`                                                                                                                       |
| `inspection-service`   | `exam_item`、`lab_item`、`exam_order`、`lab_order`、`exam_result`、`lab_result`                                                                                                                         |
| `ai-service`           | `triage_session`、`triage_message`、`triage_result`、`ai_call_log`、`ai_prompt_template`、`rag_knowledge`、`rag_document`、`rag_chunk`、`ai_provider_config`、`disease_rule`、`clinical_indicator_rule` |
| `notification-service` | `notification_message`、`notification_template`                                                                                                                                                         |
| `admin-service`        | 管理端 facade，不直接拥有跨业务表；Flyway 迁移脚本统一放在 admin-service                                                                                                                                |
