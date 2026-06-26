# Prompt 模板管理

> Extracted from admin-api.md

## Prompt 模板管理

### GET /api/admin/ai-prompts

- **用途**：Prompt 模板列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

```json
[
  {
    "id": 1,
    "scene": "HEALTH_ADVICE",
    "name": "健康建议 Prompt",
    "templateContent": "请根据患者资料生成健康建议：${content}",
    "version": "v1",
    "enabled": true
  }
]
```

### POST /api/admin/ai-prompts/save

- **用途**：保存 Prompt 模板。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "id": 1,
  "scene": "HEALTH_ADVICE",
  "name": "健康建议 Prompt",
  "templateContent": "请根据患者资料生成健康建议：${content}",
  "version": "v1",
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "id": 1,
  "scene": "HEALTH_ADVICE",
  "enabled": true
}
```

### POST /api/admin/ai-prompts/status

- **用途**：启用或停用 Prompt 模板。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "id": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "id": 1,
  "enabled": true
}
```

---

