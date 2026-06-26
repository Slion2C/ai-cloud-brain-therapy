# 医生端 API 文档

> 更新时间：2026-06-23  
> 医生端统一使用 `doctorToken`。同一个前端应用根据登录后返回的 `roleId` 展示不同菜单。

## 角色说明

| roleId | 角色 | 页面范围 |
|---|---|---|
| `doctor` | 门诊医生 | 工作台、患者队列、问诊、病历、处方、检查/检验开单、门诊确认 |
| `exam` | 检查医生 | 检查申请处理、检查结果录入 |
| `lab` | 检验医生 | 检验申请处理、检验结果录入 |
| `pharmacy` | 药房管理员 | 发药、退药、库存、流水 |

---

## 通用接口（所有角色共用）

### POST /api/doctor/login

- **用途**：医生端统一登录。
- **Token**：不需要。
- **请求字段**：

```json
{
  "username": "doctor001",
  "password": "123456"
}
```

- **响应字段 `data`**：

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

### GET /api/doctor/workbench

- **用途**：医生端工作台，门诊医生、检查医生、检验医生、药房角色共用。
- **Token**：`doctorToken`。
- **Query 参数**：`roleId`（可选，`doctor` / `exam` / `lab` / `pharmacy`）
- **响应字段 `data`**：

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

### GET /api/doctor/today-statistics

- **用途**：今日统计。
- **Token**：`doctorToken`。
- **响应字段 `data`**：

```json
{
  "pendingCount": 8,
  "inProgressCount": 2,
  "completedCount": 3,
  "highRiskCount": 1
}
```

### GET /api/notifications

- **用途**：医生端通知列表与未读数。
- **Token**：`doctorToken`。
- **响应字段 `data`**：同患者端 `GET /api/notifications`。

### POST /api/notifications/{id}/read

- **用途**：医生端标记通知已读。
- **Token**：`doctorToken`。
- **路径参数**：`id` — 通知 ID
- **响应字段 `data`**：同患者端 `POST /api/notifications/{id}/read`。

---

## 门诊医生接口（roleId=doctor）

### GET /api/registration/doctor/list

- **用途**：门诊医生今日患者队列。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **响应字段 `data`**：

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

### GET /api/registration/doctor/detail/{registrationId}

- **用途**：门诊医生患者详情聚合。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **路径参数**：`registrationId` — 挂号 ID
- **响应字段 `data`**：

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

### POST /api/consultation/save

- **用途**：保存问诊记录。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **请求字段**：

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

- **响应字段 `data`**：

```json
{
  "consultationId": 1,
  "registrationId": 1,
  "registrationStatus": "IN_PROGRESS"
}
```

### POST /api/medical-record/generate

- **用途**：同步生成 AI / Mock 病历草稿。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **请求字段**：

```json
{
  "consultationId": 1,
  "registrationId": 1,
  "patientId": 1
}
```

- **响应字段 `data`**：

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

### POST /api/medical-record/generate/stream

- **用途**：流式生成 AI / Mock 病历草稿。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **请求字段**：同 `POST /api/medical-record/generate`。
- **响应字段**：SSE 事件；`final` 事件 `data` 字段同同步生成接口。

### POST /api/medical-record/save

- **用途**：保存正式病历。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **请求字段**：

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

- **响应字段 `data`**：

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

### GET /api/medical-record/doctor/list

- **用途**：门诊医生查看患者病历列表。
- **Token**：`doctorToken`。
- **Query 参数**：`patientId`（患者 ID）
- **响应字段 `data`**：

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

### GET /api/medical-record/doctor/detail/{recordId}

- **用途**：门诊医生查看病历详情。
- **Token**：`doctorToken`。
- **路径参数**：`recordId` — 病历 ID
- **响应字段 `data`**：同患者端 `GET /api/medical-record/detail/{recordId}`。

### POST /api/prescription/check

- **用途**：处方 AI / 规则审核。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **请求字段**：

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

- **响应字段 `data`**：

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

### POST /api/prescription/check/stream

- **用途**：处方审核流式解释。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **请求字段**：同 `POST /api/prescription/check`。
- **响应字段**：SSE 事件；`final` 事件 `data` 字段同同步审核接口。

### POST /api/prescription/create

- **用途**：确认创建正式处方。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **请求字段**：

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

- **响应字段 `data`**：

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

### GET /api/prescription/doctor/detail/{prescriptionId}

- **用途**：医生端查看本次处方详情。
- **Token**：`doctorToken`。
- **路径参数**：`prescriptionId` — 处方 ID
- **响应字段 `data`**：同 `POST /api/prescription/create` 响应。

### GET /api/exam-item/list

- **用途**：检查申请页加载检查项目。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **响应字段 `data`**：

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

### GET /api/lab-item/list

- **用途**：检验申请页加载检验项目。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **响应字段 `data`**：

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

### POST /api/exam-order/create

- **用途**：门诊医生开立检查申请。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **请求字段**：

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

- **响应字段 `data`**：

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

### POST /api/lab-order/create

- **用途**：门诊医生开立检验申请。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **请求字段**：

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

- **响应字段 `data`**：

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

### GET /api/exam-order/doctor/list

- **用途**：门诊医生查看自己开立的检查申请。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **Query 参数**：`patientId`（可选）、`registrationId`（可选）
- **响应字段 `data`**：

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

### GET /api/lab-order/doctor/list

- **用途**：门诊医生查看自己开立的检验申请。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **Query 参数**：`patientId`（可选）、`registrationId`（可选）
- **响应字段 `data`**：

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

### GET /api/exam-order/doctor/result-list

- **用途**：门诊医生查看检查结果回流。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **Query 参数**：`patientId`（可选）、`registrationId`（可选）
- **响应字段 `data`**：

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

### GET /api/lab-order/doctor/result-list

- **用途**：门诊医生查看检验结果回流。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **Query 参数**：`patientId`（可选）、`registrationId`（可选）
- **响应字段 `data`**：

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

### POST /api/registration/doctor/complete

- **用途**：门诊确认，结束本次门诊。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **请求字段**：

```json
{
  "registrationId": 1
}
```

- **响应字段 `data`**：

```json
{
  "registrationId": 1,
  "status": "COMPLETED",
  "statusText": "已完成",
  "completedAt": "2026-06-23 11:20"
}
```

### POST /api/ai/function-call

- **用途**：医生端 Function Calling 调试，仅查询型工具。
- **Token**：`doctorToken`，允许门诊医生。
- **请求字段**：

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

- **响应字段 `data`**：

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

---

## 检查医生接口（roleId=exam）

### GET /api/exam-order/exam-doctor/list

- **用途**：检查医生查看检查申请。
- **Token**：`doctorToken`，要求 `roleId=exam`。
- **Query 参数**：`status`（可选，PENDING / PROCESSING / COMPLETED）、`keyword`（可选）
- **响应字段 `data`**：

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

### GET /api/exam-order/exam-doctor/detail/{orderId}

- **用途**：检查医生查看检查申请详情。
- **Token**：`doctorToken`，要求 `roleId=exam`。
- **路径参数**：`orderId` — 检查申请 ID
- **响应字段 `data`**：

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

### POST /api/exam-order/exam-doctor/start

- **用途**：检查医生开始检查。
- **Token**：`doctorToken`，要求 `roleId=exam`。
- **请求字段**：

```json
{
  "orderId": 1
}
```

- **响应字段 `data`**：

```json
{
  "orderId": 1,
  "status": "PROCESSING",
  "statusText": "检查中"
}
```

### POST /api/exam-order/exam-doctor/ai-interpret

- **用途**：检查结果 AI / 规则解读。
- **Token**：`doctorToken`，要求 `roleId=exam`。
- **请求字段**：

```json
{
  "orderId": 1,
  "summary": "胸部 CT 未见明显异常",
  "abnormalFlags": "未见明显异常",
  "doctorInterpretation": "建议结合临床症状随访"
}
```

- **响应字段 `data`**：

```json
{
  "aiInterpretation": "AI 辅助解释内容",
  "modelUsed": false,
  "mockUsed": true
}
```

### POST /api/exam-order/exam-doctor/ai-interpret/stream

- **用途**：检查结果流式 AI / 规则解读。
- **Token**：`doctorToken`，要求 `roleId=exam`。
- **请求字段**：同 `POST /api/exam-order/exam-doctor/ai-interpret`。
- **响应字段**：SSE 事件；`final` 事件 `data` 字段同同步解读接口。

### POST /api/exam-order/exam-doctor/complete

- **用途**：检查医生录入结果并完成申请。
- **Token**：`doctorToken`，要求 `roleId=exam`。
- **请求字段**：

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

- **响应字段 `data`**：

```json
{
  "orderId": 1,
  "resultId": 1,
  "status": "COMPLETED",
  "statusText": "已完成"
}
```

---

## 检验医生接口（roleId=lab）

### GET /api/lab-order/lab-doctor/list

- **用途**：检验医生查看检验申请。
- **Token**：`doctorToken`，要求 `roleId=lab`。
- **Query 参数**：`status`（可选，PENDING / PROCESSING / COMPLETED）、`keyword`（可选）
- **响应字段 `data`**：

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

### GET /api/lab-order/lab-doctor/detail/{orderId}

- **用途**：检验医生查看检验申请详情。
- **Token**：`doctorToken`，要求 `roleId=lab`。
- **路径参数**：`orderId` — 检验申请 ID
- **响应字段 `data`**：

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

### POST /api/lab-order/lab-doctor/start

- **用途**：检验医生开始检验。
- **Token**：`doctorToken`，要求 `roleId=lab`。
- **请求字段**：

```json
{
  "orderId": 1
}
```

- **响应字段 `data`**：

```json
{
  "orderId": 1,
  "status": "PROCESSING",
  "statusText": "检验中"
}
```

### POST /api/lab-order/lab-doctor/ai-interpret

- **用途**：检验结果 AI / 规则解读。
- **Token**：`doctorToken`，要求 `roleId=lab`。
- **请求字段**：

```json
{
  "orderId": 1,
  "resultSummary": "血常规白细胞轻度升高",
  "abnormalFlags": "白细胞偏高",
  "doctorInterpretation": "提示可能存在感染或炎症反应"
}
```

- **响应字段 `data`**：

```json
{
  "aiInterpretation": "AI 辅助解释内容",
  "modelUsed": false,
  "mockUsed": true
}
```

### POST /api/lab-order/lab-doctor/ai-interpret/stream

- **用途**：检验结果流式 AI / 规则解读。
- **Token**：`doctorToken`，要求 `roleId=lab`。
- **请求字段**：同 `POST /api/lab-order/lab-doctor/ai-interpret`。
- **响应字段**：SSE 事件；`final` 事件 `data` 字段同同步解读接口。

### POST /api/lab-order/lab-doctor/complete

- **用途**：检验医生录入结果并完成申请。
- **Token**：`doctorToken`，要求 `roleId=lab`。
- **请求字段**：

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

- **响应字段 `data`**：

```json
{
  "orderId": 1,
  "resultId": 1,
  "status": "COMPLETED",
  "statusText": "已完成"
}
```

---

## 药房管理员接口（roleId=pharmacy）

### GET /api/pharmacy/dispense/list

- **用途**：药房待发药处方查询。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **Query 参数**：`outpatientNo`（可选）、`prescriptionNo`（可选）、`patientName`（可选）
- **响应字段 `data`**：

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

### POST /api/pharmacy/dispense/confirm

- **用途**：确认整张处方发药。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **请求字段**：

```json
{
  "prescriptionId": 1,
  "reason": "确认整张处方发药"
}
```

- **响应字段 `data`**：

```json
{
  "prescriptionId": 1,
  "status": "DISPENSED",
  "statusText": "已发药"
}
```

### GET /api/pharmacy/return/list

- **用途**：药房可退药处方查询。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **Query 参数**：`outpatientNo`（可选）、`prescriptionNo`（可选）、`patientName`（可选）
- **响应字段 `data`**：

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

### POST /api/pharmacy/return/confirm

- **用途**：确认整张处方退药。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **请求字段**：

```json
{
  "prescriptionId": 1,
  "reason": "患者申请退药"
}
```

- **响应字段 `data`**：

```json
{
  "prescriptionId": 1,
  "status": "RETURNED",
  "statusText": "已退药"
}
```

### GET /api/pharmacy/inventory/list

- **用途**：药房库存列表。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **响应字段 `data`**：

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

### PUT /api/pharmacy/inventory/update

- **用途**：药房库存手工调整。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **请求字段**：

```json
{
  "inventoryId": 1,
  "stockQuantity": 100,
  "warningThreshold": 10,
  "remark": "手工调整库存"
}
```

- **响应字段 `data`**：

```json
{
  "inventoryId": 1,
  "drugName": "阿司匹林肠溶片",
  "stockQuantity": 100,
  "warningThreshold": 10,
  "enabled": true
}
```

### GET /api/pharmacy/transaction/list

- **用途**：药房交易流水。
- **Token**：`doctorToken`，要求 `roleId=pharmacy`。
- **Query 参数**：`transactionType`（可选，DISPENSE / RETURN / ADJUST）
- **响应字段 `data`**：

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

---

## 页面与接口对应关系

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

<!-- five-extension-doctor:start -->
## ?????????????????????roleId=pharmacy?

> ???????????????????????????????????????????????????????????????????

### EXT-D1 GET /api/pharmacy/inventory/batches

- 用途：药房库存页面查询药品批次库存，支持按药品、批号、厂家、效期状态筛选。
- Token：doctorToken。
- 角色要求：`roleId=pharmacy`。
- 请求字段：无。

```json
{}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| keyword | string | 否 | 药品名、拼音码、批号、厂家关键词 |
| drugId | number | 否 | 药品 ID |
| expireStatus | string | 否 | `NORMAL / NEAR_EXPIRE / EXPIRED` |
| enabled | boolean | 否 | 是否启用 |
| page | number | 否 | 页码，默认 1 |
| pageSize | number | 否 | 每页数量，默认 20 |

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

### EXT-D2 POST /api/pharmacy/inventory/batch/save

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-D3 POST /api/pharmacy/inventory/batch/status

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-D4 POST /api/pharmacy/inventory/batch/adjust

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-D5 POST /api/pharmacy/dispense/confirm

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-D6 POST /api/pharmacy/return/confirm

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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
<!-- five-extension-doctor:end -->

