# RAG 知识库管理

> Extracted from admin-api.md

## RAG 知识库管理

### GET /api/admin/rag-documents

- **用途**：RAG 文档列表。
- **Token**：`adminToken`。
- **响应字段 `data`**：

```json
[
  {
    "id": 1,
    "title": "呼吸内科知识库",
    "docType": "MD",
    "scene": "TRIAGE",
    "version": "v1",
    "chunkCount": 12,
    "enabled": true,
    "vectorStatus": "SYNCED",
    "vectorSyncedAt": "2026-06-23 12:10",
    "errorMessage": ""
  }
]
```

### GET /api/admin/rag-documents/{documentId}

- **用途**：RAG 文档详情。
- **Token**：`adminToken`。
- **路径参数**：`documentId` — RAG 文档 ID
- **响应字段 `data`**：

```json
{
  "id": 1,
  "title": "呼吸内科知识库",
  "originalFileName": "respiratory.md",
  "fileSize": 2048,
  "docType": "MD",
  "scene": "TRIAGE",
  "version": "v1",
  "source": "管理端上传",
  "keywords": "胸闷,气短",
  "chunkCount": 12,
  "enabled": true,
  "vectorStatus": "SYNCED"
}
```

### GET /api/admin/rag-documents/{documentId}/chunks

- **用途**：查看 RAG 文档切片。
- **Token**：`adminToken`。
- **路径参数**：`documentId` — RAG 文档 ID
- **响应字段 `data`**：

```json
[
  {
    "chunkId": 1,
    "documentId": 1,
    "chunkIndex": 0,
    "startOffset": 0,
    "endOffset": 800,
    "keywords": "胸闷,气短",
    "content": "切片内容摘要...",
    "vectorStatus": "SYNCED",
    "vectorSyncedAt": "2026-06-23 12:10",
    "errorMessage": ""
  }
]
```

### POST /api/admin/rag-documents/upload

- **用途**：上传 TXT、Markdown、HTML、PDF、Word、Excel、CSV 或 RTF 文档，抽取正文后切片并向量化。单文件不超过 20MB；扫描版 PDF、图片和加密文档需先 OCR／解密。
- **Token**：`adminToken`。
- **请求字段**：`multipart/form-data`

```text
file: 必填，.txt / .md / .markdown / .html / .htm / .pdf / .doc / .docx / .xls / .xlsx / .csv / .rtf
title: 可选
docType: 可选
scene: 可选
version: 可选
source: 可选
keywords: 可选
```

- **响应字段 `data`**：

```json
{
  "id": 1,
  "title": "呼吸内科知识库",
  "chunkCount": 12,
  "enabled": true,
  "vectorStatus": "SYNCED"
}
```

### POST /api/admin/rag-documents/{documentId}/status

- **用途**：启用或停用 RAG 文档。
- **Token**：`adminToken`。
- **路径参数**：`documentId` — RAG 文档 ID
- **请求字段**：

```json
{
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

### POST /api/admin/rag-documents/{documentId}/resync

- **用途**：重新向量化 RAG 文档。
- **Token**：`adminToken`。
- **路径参数**：`documentId` — RAG 文档 ID
- **响应字段 `data`**：

```json
{
  "id": 1,
  "vectorStatus": "SYNCING",
  "message": "已触发重新向量化"
}
```

---

