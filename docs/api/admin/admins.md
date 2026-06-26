# 管理员账号

> Extracted from admin-api.md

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

