# 检查医生

> Extracted from doctor-api.md

## 检查医生接口（roleId=exam）

### 检查附件（MinIO 预签名上传）

#### POST /api/exam-order/attachments/presign

- **用途**：申请上传检查附件（心电图、CT、MRI、超声图、PDF 等），后端签发 MinIO 预签名 PUT URL 给前端直传。
- **Token**：`doctorToken`（任一医生角色）。
- **请求体**：

```json
{
  "orderId": 1,
  "fileType": "CT",
  "originalName": "chest-ct.jpg",
  "mimeType": "image/jpeg",
  "sizeBytes": 234567,
  "description": "初次检查"
}
```

- **响应 `data`**：

```json
{
  "attachmentId": 128,
  "uploadUrl": "http://localhost:9000/exam-attachments/orders/1/2026/09/19/uuid.jpg?X-Amz-...",
  "objectKey": "orders/1/2026/09/19/uuid.jpg",
  "bucketName": "exam-attachments",
  "expiryMinutes": 15,
  "requiredContentType": "image/jpeg"
}
```

- **说明**：拿到 `uploadUrl` 后前端应立即使用 `PUT` 请求带 `Content-Type: <requiredContentType>` 上传原文件。上传成功后调用 `/confirm` 将附件标记为 `READY`。

#### POST /api/exam-order/attachments/confirm

- **用途**：前端上传完成后确认附件。后端会 HEAD 对象校验实际大小并落库 `status=READY`。
- **请求体**：`{ "attachmentId": 128 }`
- **响应 `data`**：`ExamAttachmentItem`（包含 `downloadUrl` 预签名短期链接）。

#### GET /api/exam-order/attachments/list

- **用途**：按订单或患者维度列出附件。
- **Query 参数**：`orderId`（可选）、`patientId`（可选）—— 至少传一个。
- **响应 `data`**：`ExamAttachmentItem[]`，每条包含新鲜的 `downloadUrl`。

#### DELETE /api/exam-order/attachments/{attachmentId}

- **用途**：删除附件（软删数据库记录 + MinIO 移除对象）。
- **响应 `data`**：`null`。

**允许类型 / 大小上限**：默认 `image/jpeg,image/png,image/webp,application/pdf`，单文件 50MB，可通过 `MINIO_ALLOWED_MIME_TYPES` / `MINIO_MAX_FILE_SIZE_BYTES` 覆盖。

---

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

- **用途**：检查结果 AI / 规则解读；支持传入已上传的影像附件 id 与检查类型，帮助模型/规则生成更结构化的建议。
- **Token**：`doctorToken`，要求 `roleId=exam`。
- **请求字段**：

```json
{
  "orderId": 1,
  "summary": "胸部 CT 未见明显异常",
  "abnormalFlags": "未见明显异常",
  "doctorInterpretation": "建议结合临床症状随访",
  "attachmentIds": [101, 102],
  "examType": "CT"
}
```

| 字段 | 说明 |
|---|---|
| `attachmentIds` | 可选。已通过附件接口 `confirm` 并处于 `READY` 状态的附件 id 列表；服务端会为每张附件生成短时预签名 GET URL 并作为多模态上下文传给 ai-service。 |
| `examType` | 可选。`CT` / `ECG` / `US` / `MRI` / `XRAY` / `OTHER` 之一；为空时后端根据 `ExamItem.name+category` 自动推断。ai-service 使用它选择相应的报告结构模板（例如 CT 走"所见 / 印象 / 建议"三段式）。 |

- **响应字段 `data`**：

```json
{
  "aiInterpretation": "已收到医生上传的 2 张 CT 影像。所见：脑实质对称，各脑室形态正常……",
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
