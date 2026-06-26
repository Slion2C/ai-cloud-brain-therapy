# AI 配置

> Extracted from admin-api.md

## AI 配置

### GET /api/admin/ai-config

- **用途**：读取 AI 配置。
- **Token**：`adminToken`。
- **响应字段 `data`**：

```json
{
  "rag": {
    "enabled": true,
    "syncOnStartup": false,
    "topK": 5
  },
  "llm": {
    "enabled": true,
    "baseUrl": "https://api.siliconflow.cn/v1",
    "apiKeyMasked": "sk-***",
    "model": "Qwen/Qwen2.5-72B-Instruct",
    "timeoutSeconds": 60
  },
  "embedding": {
    "baseUrl": "https://api.siliconflow.cn/v1",
    "apiKeyMasked": "sk-***",
    "model": "Qwen/Qwen3-Embedding-8B",
    "timeoutSeconds": 60
  },
  "chroma": {
    "baseUrl": "http://localhost:8000",
    "collectionName": "cloudbrain"
  }
}
```

### POST /api/admin/ai-config/save

- **用途**：保存 AI 配置。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "rag": {
    "enabled": true,
    "syncOnStartup": false,
    "topK": 5
  },
  "llm": {
    "enabled": true,
    "baseUrl": "https://api.siliconflow.cn/v1",
    "apiKey": "真实 key",
    "model": "Qwen/Qwen2.5-72B-Instruct",
    "timeoutSeconds": 60
  },
  "embedding": {
    "baseUrl": "https://api.siliconflow.cn/v1",
    "apiKey": "真实 key",
    "model": "Qwen/Qwen3-Embedding-8B",
    "timeoutSeconds": 60
  },
  "chroma": {
    "baseUrl": "http://localhost:8000",
    "collectionName": "cloudbrain"
  }
}
```

- **响应字段 `data`**：同 `GET /api/admin/ai-config`，真实 `apiKey` 不回显。

---

