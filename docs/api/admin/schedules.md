# 排班管理

> Extracted from admin-api.md

## 排班管理

### GET /api/admin/doctors

- **用途**：可挂号医生列表，用于排班选择。
- **Token**：`adminToken`。
- **响应字段 `data`**：

```json
[
  {
    "doctorId": 1,
    "name": "张医生",
    "departmentId": 1,
    "departmentName": "呼吸内科",
    "title": "副主任医师",
    "specialty": "呼吸系统疾病",
    "enabled": true
  }
]
```

### GET /api/admin/schedules

- **用途**：排班列表。
- **Token**：`adminToken`。
- **Query 参数**：`doctorId`（可选）、`dateFrom`（可选，开始日期）、`dateTo`（可选，结束日期）
- **响应字段 `data`**：

```json
[
  {
    "scheduleId": 1,
    "doctorId": 1,
    "doctorName": "张医生",
    "scheduleDate": "2026-06-23",
    "timeSlot": "09:30",
    "totalQuota": 30,
    "leftQuota": 20,
    "enabled": true
  }
]
```

### POST /api/admin/schedule/save

- **用途**：保存排班。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "scheduleId": 1,
  "doctorId": 1,
  "scheduleDate": "2026-06-23",
  "timeSlot": "09:30",
  "totalQuota": 30,
  "leftQuota": 30,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "scheduleId": 1,
  "doctorId": 1,
  "scheduleDate": "2026-06-23",
  "timeSlot": "09:30",
  "enabled": true
}
```

### POST /api/admin/schedule/status

- **用途**：启用或停用排班。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "scheduleId": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "scheduleId": 1,
  "enabled": true
}
```

### POST /api/admin/schedule/ai-generate

- **用途**：AI / 规则生成排班建议。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "doctorId": 1,
  "startDate": "2026-06-23",
  "days": 7,
  "totalQuota": 30,
  "timeSlots": ["09:30", "14:00"]
}
```

- **响应字段 `data`**：

```json
[
  {
    "doctorId": 1,
    "scheduleDate": "2026-06-23",
    "timeSlot": "09:30",
    "totalQuota": 30,
    "suggestionReason": "按常规门诊容量生成"
  }
]
```

---

