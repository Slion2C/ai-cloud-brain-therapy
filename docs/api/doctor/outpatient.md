# 门诊医生

> Extracted from doctor-api.md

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
  "mockUsed": true,
  "evidenceSummary": {
    "gate": "REVIEW_REQUIRED",
    "evidenceMode": "MIXED",
    "claimCount": 1,
    "supportedClaimCount": 0,
    "validSourceCount": 0,
    "conflict": false,
    "reasonCodes": ["SOURCE_TRACE_UNAVAILABLE"],
    "traceId": "medical-record-1"
  }
}
```

`evidenceSummary` 只包含来源门控元数据，不包含患者原文或原始影像。病历草稿默认处于 `REVIEW_REQUIRED`，医生确认并保存后才会写入正式病历；旧服务未返回该可选字段时也必须按需人工复核处理。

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

### POST /api/prescription/generate

- **用途**：调用 AI 从当前药房库存中生成处方草稿（AI 开方）。LLM 必须严格从库存白名单挑药，禁止编造库存外药品；模型不可用或库存为空时返回空 `items` + 说明文字。
- **Token**：`doctorToken`，要求 `roleId=doctor`。
- **请求字段**：

```json
{
  "registrationId": 1,
  "patientId": 1,
  "chiefComplaint": "反复头痛 3 天",
  "presentIllness": "……",
  "initialDiagnosis": "偏头痛"
}
```

- **响应字段 `data`**：

```json
{
  "items": [
    {
      "drugName": "对乙酰氨基酚片",
      "specification": "500mg*20片",
      "dosage": "500mg",
      "frequency": "每日 3 次",
      "usageMethod": "口服",
      "quantity": "1",
      "reason": "对症止痛，患者无肝功能异常"
    }
  ],
  "reasoning": "以上为 AI 根据当前症状与库存生成的处方草稿，请医生核对后确认。",
  "modelUsed": true,
  "mockUsed": false
}
```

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
