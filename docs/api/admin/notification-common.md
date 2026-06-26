# 通用通知接口

> Extracted from admin-api.md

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

