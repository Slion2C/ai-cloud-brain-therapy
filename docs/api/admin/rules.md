# 规则库

> Extracted from admin-api.md

## 规则库

### GET /api/admin/disease-rules

- **用途**：疾病规则列表。
- **Token**：`adminToken`。
- **Query 参数**：`keyword`（可选，疾病名 / 科室 / 关键词）
- **响应字段 `data`**：

```json
[
  {
    "id": 1,
    "diseaseName": "呼吸道感染",
    "aliases": "感冒,上呼吸道感染",
    "departmentName": "呼吸内科",
    "riskLevel": "中风险",
    "enabled": true
  }
]
```

### POST /api/admin/disease-rule/save

- **用途**：保存疾病规则。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "id": 1,
  "diseaseName": "呼吸道感染",
  "aliases": "感冒,上呼吸道感染",
  "departmentName": "呼吸内科",
  "symptomKeywords": "咳嗽,发热,咽痛",
  "riskLevel": "中风险",
  "dietAdvice": "清淡饮食，多饮水",
  "lifestyleAdvice": "注意休息，避免熬夜",
  "exerciseAdvice": "急性期减少剧烈运动",
  "medicationNotes": "遵医嘱用药",
  "followUpReminder": "症状加重及时复诊",
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "id": 1,
  "diseaseName": "呼吸道感染",
  "enabled": true
}
```

### POST /api/admin/disease-rule/status

- **用途**：启用或停用疾病规则。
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

### GET /api/admin/indicator-rules

- **用途**：检查/检验指标规则列表。
- **Token**：`adminToken`。
- **Query 参数**：`resultType`（可选，EXAM / LAB）、`keyword`（可选）
- **响应字段 `data`**：

```json
[
  {
    "id": 1,
    "resultType": "LAB",
    "itemName": "血常规",
    "indicatorName": "白细胞",
    "riskLevel": "中风险",
    "enabled": true
  }
]
```

### POST /api/admin/indicator-rule/save

- **用途**：保存检查/检验指标规则。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "id": 1,
  "resultType": "LAB",
  "itemName": "血常规",
  "indicatorName": "白细胞",
  "normalRange": "4-10 x10^9/L",
  "abnormalKeywords": "白细胞偏高,WBC升高",
  "riskLevel": "中风险",
  "explanation": "提示可能存在感染或炎症反应",
  "suggestion": "建议结合临床症状复查",
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "id": 1,
  "resultType": "LAB",
  "enabled": true
}
```

### POST /api/admin/indicator-rule/status

- **用途**：启用或停用检查/检验指标规则。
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

