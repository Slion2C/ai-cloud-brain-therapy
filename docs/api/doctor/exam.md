# 检查医生

> Extracted from doctor-api.md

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
