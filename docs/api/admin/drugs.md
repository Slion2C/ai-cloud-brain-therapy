# 药品/库存管理

> Extracted from admin-api.md

## 药品/库存管理

### GET /api/admin/drugs

- **用途**：药品 / 库存管理列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

```json
[
  {
    "drugId": 1,
    "drugName": "阿司匹林肠溶片",
    "specification": "100mg*30片",
    "stockQuantity": 100,
    "warningThreshold": 10,
    "enabled": true
  }
]
```

### POST /api/admin/drug/save

- **用途**：保存药品 / 库存。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "drugId": 1,
  "drugName": "阿司匹林肠溶片",
  "specification": "100mg*30片",
  "stockQuantity": 100,
  "warningThreshold": 10
}
```

- **响应字段 `data`**：

```json
{
  "drugId": 1,
  "drugName": "阿司匹林肠溶片",
  "enabled": true
}
```

### POST /api/admin/drug/status

- **用途**：启用或停用药品。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "drugId": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "drugId": 1,
  "enabled": true
}
```

---

