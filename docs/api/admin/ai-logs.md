# AI 日志

> Extracted from admin-api.md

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

