# 管理端 API 文档

> 更新时间：2026-06-23  
> 管理端统一使用 `adminToken`。除登录外都需要管理员 token。

---

## 认证

### POST /api/admin/login

- **用途**：管理员登录。
- **Token**：不需要。
- **请求字段**：

```json
{
  "username": "admin",
  "password": "123456"
}
```

- **响应字段 `data`**：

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

---

## 患者管理

### GET /api/admin/users/patients

- **用途**：患者管理列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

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

### POST /api/admin/patient/save

- **用途**：新增或编辑患者。
- **Token**：`adminToken`。
- **请求字段**：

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

- **响应字段 `data`**：

```json
{
  "patientId": 1,
  "username": "patient001",
  "name": "王小明",
  "enabled": true
}
```

### POST /api/admin/patient/status

- **用途**：启用或停用患者。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "patientId": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "patientId": 1,
  "enabled": true
}
```

---

## 医生账号管理

### GET /api/admin/users/doctors

- **用途**：医生账号列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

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

### POST /api/admin/doctor-account/save

- **用途**：新增或编辑医生端账号。
- **Token**：`adminToken`。
- **请求字段**：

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

- **响应字段 `data`**：

```json
{
  "doctorAccountId": 1,
  "username": "doctor001",
  "roleId": "doctor",
  "enabled": true
}
```

### POST /api/admin/doctor-account/status

- **用途**：启用或停用医生端账号。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "doctorAccountId": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "doctorAccountId": 1,
  "enabled": true
}
```

---

## 管理员账号

### GET /api/admin/users/admins

- **用途**：管理员账号列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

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

---

## 科室管理

### GET /api/admin/departments

- **用途**：科室管理列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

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

### POST /api/admin/department/save

- **用途**：新增或编辑科室。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "departmentId": 1,
  "name": "呼吸内科",
  "description": "呼吸系统相关疾病诊疗"
}
```

- **响应字段 `data`**：

```json
{
  "departmentId": 1,
  "name": "呼吸内科",
  "enabled": true
}
```

### POST /api/admin/department/status

- **用途**：启用或停用科室。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "departmentId": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "departmentId": 1,
  "enabled": true
}
```

---

## 排班管理

### GET /api/admin/doctors

- **用途**：可挂号医生列表，用于排班选择。
- **Token**：`adminToken`。
- **响应字段 `data`**：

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

### GET /api/admin/schedules

- **用途**：排班列表。
- **Token**：`adminToken`。
- **Query 参数**：`doctorId`（可选）、`dateFrom`（可选，开始日期）、`dateTo`（可选，结束日期）
- **响应字段 `data`**：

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

### POST /api/admin/schedule/save

- **用途**：保存排班。
- **Token**：`adminToken`。
- **请求字段**：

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

- **响应字段 `data`**：

```json
{
  "scheduleId": 1,
  "doctorId": 1,
  "scheduleDate": "2026-06-23",
  "timeSlot": "09:30",
  "enabled": true
}
```

### POST /api/admin/schedule/status

- **用途**：启用或停用排班。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "scheduleId": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "scheduleId": 1,
  "enabled": true
}
```

### POST /api/admin/schedule/ai-generate

- **用途**：AI / 规则生成排班建议。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "doctorId": 1,
  "startDate": "2026-06-23",
  "days": 7,
  "totalQuota": 30,
  "timeSlots": ["09:30", "14:00"]
}
```

- **响应字段 `data`**：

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

---

## 药品/库存管理

### GET /api/admin/drugs

- **用途**：药品 / 库存管理列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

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

### POST /api/admin/drug/save

- **用途**：保存药品 / 库存。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "drugId": 1,
  "drugName": "阿司匹林肠溶片",
  "specification": "100mg*30片",
  "stockQuantity": 100,
  "warningThreshold": 10
}
```

- **响应字段 `data`**：

```json
{
  "drugId": 1,
  "drugName": "阿司匹林肠溶片",
  "enabled": true
}
```

### POST /api/admin/drug/status

- **用途**：启用或停用药品。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "drugId": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "drugId": 1,
  "enabled": true
}
```

---

## 检查/检验项目管理

### GET /api/admin/exam-items

- **用途**：检查项目管理列表。
- **Token**：`adminToken`。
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

### GET /api/admin/lab-items

- **用途**：检验项目管理列表。
- **Token**：`adminToken`。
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

---

## AI 日志

### GET /api/admin/ai-logs

- **用途**：AI 调用日志列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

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

---

## Prompt 模板管理

### GET /api/admin/ai-prompts

- **用途**：Prompt 模板列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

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

### POST /api/admin/ai-prompts/save

- **用途**：保存 Prompt 模板。
- **Token**：`adminToken`。
- **请求字段**：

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

- **响应字段 `data`**：

```json
{
  "id": 1,
  "scene": "HEALTH_ADVICE",
  "enabled": true
}
```

### POST /api/admin/ai-prompts/status

- **用途**：启用或停用 Prompt 模板。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "id": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "id": 1,
  "enabled": true
}
```

---

## RAG 知识库管理

### GET /api/admin/rag-documents

- **用途**：RAG 文档列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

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

### GET /api/admin/rag-documents/{documentId}

- **用途**：RAG 文档详情。
- **Token**：`adminToken`。
- **路径参数**：`documentId` — RAG 文档 ID
- **响应字段 `data`**：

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

### GET /api/admin/rag-documents/{documentId}/chunks

- **用途**：查看 RAG 文档切片。
- **Token**：`adminToken`。
- **路径参数**：`documentId` — RAG 文档 ID
- **响应字段 `data`**：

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

### POST /api/admin/rag-documents/upload

- **用途**：上传 TXT / MD 文档并切片、向量化。
- **Token**：`adminToken`。
- **请求字段**：`multipart/form-data`

```text
file: 必填，txt / md
title: 可选
docType: 可选
scene: 可选
version: 可选
source: 可选
keywords: 可选
```

- **响应字段 `data`**：

```json
{
  "id": 1,
  "title": "呼吸内科知识库",
  "chunkCount": 12,
  "enabled": true,
  "vectorStatus": "SYNCED"
}
```

### POST /api/admin/rag-documents/{documentId}/status

- **用途**：启用或停用 RAG 文档。
- **Token**：`adminToken`。
- **路径参数**：`documentId` — RAG 文档 ID
- **请求字段**：

```json
{
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "id": 1,
  "enabled": true
}
```

### POST /api/admin/rag-documents/{documentId}/resync

- **用途**：重新向量化 RAG 文档。
- **Token**：`adminToken`。
- **路径参数**：`documentId` — RAG 文档 ID
- **响应字段 `data`**：

```json
{
  "id": 1,
  "vectorStatus": "SYNCING",
  "message": "已触发重新向量化"
}
```

---

## AI 配置

### GET /api/admin/ai-config

- **用途**：读取 AI 配置。
- **Token**：`adminToken`。
- **响应字段 `data`**：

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

### POST /api/admin/ai-config/save

- **用途**：保存 AI 配置。
- **Token**：`adminToken`。
- **请求字段**：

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

- **响应字段 `data`**：同 `GET /api/admin/ai-config`，真实 `apiKey` 不回显。

---

## 规则库

### GET /api/admin/disease-rules

- **用途**：疾病规则列表。
- **Token**：`adminToken`。
- **Query 参数**：`keyword`（可选，疾病名 / 科室 / 关键词）
- **响应字段 `data`**：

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

### POST /api/admin/disease-rule/save

- **用途**：保存疾病规则。
- **Token**：`adminToken`。
- **请求字段**：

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

- **响应字段 `data`**：

```json
{
  "id": 1,
  "diseaseName": "呼吸道感染",
  "enabled": true
}
```

### POST /api/admin/disease-rule/status

- **用途**：启用或停用疾病规则。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "id": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "id": 1,
  "enabled": true
}
```

### GET /api/admin/indicator-rules

- **用途**：检查/检验指标规则列表。
- **Token**：`adminToken`。
- **Query 参数**：`resultType`（可选，EXAM / LAB）、`keyword`（可选）
- **响应字段 `data`**：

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

### POST /api/admin/indicator-rule/save

- **用途**：保存检查/检验指标规则。
- **Token**：`adminToken`。
- **请求字段**：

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

- **响应字段 `data`**：

```json
{
  "id": 1,
  "resultType": "LAB",
  "enabled": true
}
```

### POST /api/admin/indicator-rule/status

- **用途**：启用或停用检查/检验指标规则。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "id": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "id": 1,
  "enabled": true
}
```

---

## 通知模板管理

### GET /api/admin/notification-templates

- **用途**：通知模板列表。
- **Token**：`adminToken`。
- **Query 参数**：`keyword`（可选，消息类型 / 场景名）
- **响应字段 `data`**：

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

### GET /api/admin/notification-templates/{id}

- **用途**：通知模板详情。
- **Token**：`adminToken`。
- **路径参数**：`id` — 通知模板 ID
- **响应字段 `data`**：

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

### POST /api/admin/notification-templates/save

- **用途**：保存通知模板。
- **Token**：`adminToken`。
- **请求字段**：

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

- **响应字段 `data`**：

```json
{
  "id": 1,
  "templateEnabled": true,
  "websocketEnabled": true,
  "sseEnabled": true
}
```

### POST /api/admin/notification-templates/status

- **用途**：启停通知模板或实时渠道。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "id": 1,
  "templateEnabled": true,
  "websocketEnabled": true,
  "sseEnabled": true
}
```

- **响应字段 `data`**：

```json
{
  "id": 1,
  "templateEnabled": true,
  "websocketEnabled": true,
  "sseEnabled": true
}
```

---

## 通知审计

### GET /api/admin/notification-audit

- **用途**：通知审计列表。
- **Token**：`adminToken`。
- **Query 参数**：

```text
receiverType: 可选，PATIENT / DOCTOR / ADMIN
messageType: 可选，通知类型
status: 可选，业务状态
deliveryStatus: 可选，PENDING / DELIVERED / ACKED / FAILED
keyword: 可选，标题 / 内容 / 接收方
```

- **响应字段 `data`**：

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

---

## 通用通知接口

### GET /api/notifications

- **用途**：管理端通知铃铛或通知列表，如页面接入。
- **Token**：`adminToken`。
- **响应字段 `data`**：同患者端 `GET /api/notifications`。

### POST /api/notifications/{id}/read

- **用途**：管理端标记通知已读，如页面接入。
- **Token**：`adminToken`。
- **路径参数**：`id` — 通知 ID
- **响应字段 `data`**：同患者端 `POST /api/notifications/{id}/read`。

---

## 页面与接口对应关系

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
