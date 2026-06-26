# 通用接口

> Extracted from doctor-api.md

## 通用接口（所有角色共用）

### POST /api/doctor/login

- **用途**：医生端统一登录。
- **Token**：不需要。
- **请求字段**：

```json
{
  "username": "doctor001",
  "password": "123456"
}
```

- **响应字段 `data`**：

```json
{
  "token": "doctor-jwt",
  "doctor": {
    "id": 1,
    "username": "doctor001",
    "name": "张明远",
    "roleId": "doctor",
    "roleName": "门诊医生",
    "departmentName": "神经内科",
    "title": "主任医师",
    "linkedDoctorId": 1,
    "enabled": true
  }
}
```

### GET /api/doctor/workbench

- **用途**：医生端工作台，门诊医生、检查医生、检验医生、药房角色共用。
- **Token**：`doctorToken`。
- **Query 参数**：`roleId`（可选，`doctor` / `exam` / `lab` / `pharmacy`）
- **响应字段 `data`**：

```json
{
  "stats": {
    "pendingCount": 8,
    "completedCount": 3,
    "highRiskCount": 1,
    "pendingPrescriptionReviewCount": 2
  },
  "recentPatients": [
    {
      "registrationId": 1,
      "patientName": "王小明",
      "age": 22,
      "gender": "男",
      "riskLevel": "中风险",
      "chiefComplaint": "胸闷气短 2 天",
      "status": "PENDING"
    }
  ],
  "tasks": []
}
```

### GET /api/doctor/today-statistics

- **用途**：今日统计。
- **Token**：`doctorToken`。
- **响应字段 `data`**：

```json
{
  "pendingCount": 8,
  "inProgressCount": 2,
  "completedCount": 3,
  "highRiskCount": 1
}
```

### GET /api/notifications

- **用途**：医生端通知列表与未读数。
- **Token**：`doctorToken`。
- **响应字段 `data`**：同患者端 `GET /api/notifications`。

### POST /api/notifications/{id}/read

- **用途**：医生端标记通知已读。
- **Token**：`doctorToken`。
- **路径参数**：`id` — 通知 ID
- **响应字段 `data`**：同患者端 `POST /api/notifications/{id}/read`。

---
