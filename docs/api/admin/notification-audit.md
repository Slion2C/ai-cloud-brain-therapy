# 通知审计

> Extracted from admin-api.md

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

