# 科室管理

> Extracted from admin-api.md

## 科室管理

### GET /api/admin/departments

- **用途**：科室管理列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

```json
[
  {
    "departmentId": 1,
    "name": "呼吸内科",
    "description": "呼吸系统相关疾病诊疗",
    "enabled": true
  }
]
```

### POST /api/admin/department/save

- **用途**：新增或编辑科室。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "departmentId": 1,
  "name": "呼吸内科",
  "description": "呼吸系统相关疾病诊疗"
}
```

- **响应字段 `data`**：

```json
{
  "departmentId": 1,
  "name": "呼吸内科",
  "enabled": true
}
```

### POST /api/admin/department/status

- **用途**：启用或停用科室。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "departmentId": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "departmentId": 1,
  "enabled": true
}
```

---

