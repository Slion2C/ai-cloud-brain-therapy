# 检验医生

> Extracted from doctor-api.md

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
