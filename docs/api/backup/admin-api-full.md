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

- **用途**：上传 TXT、Markdown、HTML、PDF、Word、Excel、CSV 或 RTF 文档，抽取正文后切片并向量化。单文件不超过 20MB；扫描版 PDF、图片和加密文档需先 OCR／解密。
- **Token**：`adminToken`。
- **请求字段**：`multipart/form-data`

```text
file: 必填，.txt / .md / .markdown / .html / .htm / .pdf / .doc / .docx / .xls / .xlsx / .csv / .rtf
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

---
# 扩展 API

> 以下扩展 API 由后续开发迭代追加，按模块分组。

## 设备管理（EXT-ADEV）

### EXT-ADEV1 GET /api/admin/devices/categories

- 用途：设备管理页面加载设备分类下拉和分类列表。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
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
| enabled | boolean | 否 | 是否只查询启用分类 |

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

### EXT-ADEV2 POST /api/admin/devices/category/save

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ADEV3 POST /api/admin/devices/category/status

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ADEV4 GET /api/admin/devices

- 用途：设备管理页面查询设备列表。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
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
| keyword | string | 否 | 设备编号、名称、型号关键词 |
| categoryId | number | 否 | 分类 ID |
| departmentId | number | 否 | 科室 ID |
| status | string | 否 | `ENABLED / STOPPED / MAINTENANCE / ABNORMAL` |
| page | number | 否 | 页码 |
| pageSize | number | 否 | 每页数量 |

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

### EXT-ADEV5 GET /api/admin/devices/{deviceId}

- 用途：设备详情页或编辑弹窗按设备 ID 查询完整设备信息。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
- 请求字段：无。

```json
{}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| deviceId | number | 是 | 设备 ID |

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ADEV6 POST /api/admin/devices/save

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ADEV7 POST /api/admin/devices/status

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ADEV8 POST /api/admin/devices/maintenance/save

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ADEV9 GET /api/admin/devices/usage-records

- 用途：查询设备使用记录，支持追溯检查申请关联。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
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
| deviceId | number | 否 | 设备 ID |
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| patientName | string | 否 | 患者姓名 |
| page | number | 否 | 页码 |
| pageSize | number | 否 | 每页数量 |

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

### EXT-ADEV10 GET /api/admin/devices/statistics

- 用途：设备异常统计、使用率统计和维护统计。
- Token：adminToken。
- 角色要求：管理员或具备设备管理权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| categoryId | number | 否 | 分类 ID |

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

## 排班管理增强（EXT-ASCH）

> 30 分钟小号源段、大排班/时段管理、AI 规则排班生成

### EXT-ASCH1 GET /api/admin/schedules

- 用途：管理端排班管理页面查询医生大排班和 30 分钟小号源段。
- Token：adminToken。
- 角色要求：管理员。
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
| doctorId | number | 否 | 医生 ID，不传则查询全部医生排班 |
| dateFrom | string | 否 | 开始日期，格式 `yyyy-MM-dd` |
| dateTo | string | 否 | 结束日期，格式 `yyyy-MM-dd` |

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

### EXT-ASCH2 POST /api/admin/schedule/save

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ASCH3 POST /api/admin/schedule/status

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ASCH4 POST /api/admin/schedule/ai-generate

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

## 统计概览（EXT-ASTAT）

> 概览、门诊趋势、科室统计、医生排行、处方统计、检查检验、药房统计、设备统计

### EXT-ASTAT1 GET /api/admin/statistics/overview

- 用途：管理端首页概览统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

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

### EXT-ASTAT2 GET /api/admin/statistics/visits/trend

- 用途：查询门诊量趋势。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |
| granularity | string | 否 | `DAY / WEEK / MONTH` |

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

### EXT-ASTAT3 GET /api/admin/statistics/departments

- 用途：按科室统计门诊、检查、处方等业务量。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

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

### EXT-ASTAT4 GET /api/admin/statistics/doctors

- 用途：医生接诊量、完成率、处方量排行。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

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

### EXT-ASTAT5 GET /api/admin/statistics/prescriptions

- 用途：处方量、高风险处方、药品使用统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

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

### EXT-ASTAT6 GET /api/admin/statistics/inspection

- 用途：检查/检验申请、完成率、异常率统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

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

### EXT-ASTAT7 GET /api/admin/statistics/pharmacy

- 用途：药房发药、退药、库存预警统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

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

### EXT-ASTAT8 GET /api/admin/statistics/devices

- 用途：设备使用率、异常率、维护次数统计。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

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

## 统计图表（EXT-ACHART）

> 门诊量趋势折线图、科室分布饼图/柱状图、医生接诊排行、处方风险分布、设备使用量

### EXT-ACHART1 GET /api/admin/statistics/charts/visit-trend

- 用途：门诊量趋势折线图。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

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

### EXT-ACHART2 GET /api/admin/statistics/charts/department-distribution

- 用途：科室业务分布饼图或柱状图。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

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

### EXT-ACHART3 GET /api/admin/statistics/charts/doctor-ranking

- 用途：医生接诊量排行图。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |
| limit | number | 否 | 前 N 名，默认 10 |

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

### EXT-ACHART4 GET /api/admin/statistics/charts/prescription-risk

- 用途：处方风险分布图。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |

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

### EXT-ACHART5 GET /api/admin/statistics/charts/device-usage

- 用途：设备使用量图表。
- Token：adminToken。
- 角色要求：管理员或具备统计权限。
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
| startDate | string | 否 | 开始日期 |
| endDate | string | 否 | 结束日期 |
| departmentId | number | 否 | 科室 ID |
| doctorId | number | 否 | 医生 ID |
| categoryId | number | 否 | 设备分类 ID |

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

## RBAC 权限管理（EXT-ARBAC）

> 角色管理、菜单管理、权限点管理、角色分配、登录响应扩展

### EXT-ARBAC1 GET /api/admin/rbac/roles

- 用途：角色管理列表。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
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
| keyword | string | 否 | 角色编码或名称 |
| enabled | boolean | 否 | 是否启用 |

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

### EXT-ARBAC2 POST /api/admin/rbac/role/save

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ARBAC3 POST /api/admin/rbac/role/status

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ARBAC4 GET /api/admin/rbac/menus

- 用途：菜单树管理。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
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
| enabled | boolean | 否 | 是否启用 |
| appCode | string | 否 | `ADMIN / DOCTOR / PATIENT` |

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

### EXT-ARBAC5 POST /api/admin/rbac/menu/save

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ARBAC6 POST /api/admin/rbac/menu/status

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ARBAC7 GET /api/admin/rbac/permissions

- 用途：接口权限点列表。
- Token：adminToken。
- 角色要求：超级管理员或具备 RBAC 管理权限。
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
| keyword | string | 否 | 权限编码、名称、API 匹配 |
| enabled | boolean | 否 | 是否启用 |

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

### EXT-ARBAC8 POST /api/admin/rbac/permission/save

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ARBAC9 POST /api/admin/rbac/permission/status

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ARBAC10 POST /api/admin/rbac/role/assign-menus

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ARBAC11 POST /api/admin/rbac/role/assign-permissions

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ARBAC12 POST /api/admin/rbac/account/assign-roles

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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

### EXT-ARBAC13 登录响应扩展说明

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
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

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
<!-- end of extension APIs -->

