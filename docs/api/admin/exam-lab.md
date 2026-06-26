# 检查/检验项目管理

> Extracted from admin-api.md

## 检查/检验项目管理

### GET /api/admin/exam-items

- **用途**：检查项目管理列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

```json
[
  {
    "itemId": 1,
    "itemName": "胸部 CT",
    "category": "影像检查",
    "price": 260,
    "enabled": true
  }
]
```

### GET /api/admin/lab-items

- **用途**：检验项目管理列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

```json
[
  {
    "itemId": 1,
    "itemName": "血常规",
    "sampleType": "静脉血",
    "price": 35,
    "enabled": true
  }
]
```

---

