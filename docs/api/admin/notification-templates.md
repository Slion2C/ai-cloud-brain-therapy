# 通知模板管理

> Extracted from admin-api.md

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

