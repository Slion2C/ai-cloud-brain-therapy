# 患者管理

> Extracted from admin-api.md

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

