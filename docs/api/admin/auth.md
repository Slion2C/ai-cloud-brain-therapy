# 认证

> Extracted from admin-api.md

## 认证

### POST /api/admin/login

- **用途**：管理员登录。
- **Token**：不需要。
- **请求字段**：

```json
{
  "username": "admin",
  "password": "admin123"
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

