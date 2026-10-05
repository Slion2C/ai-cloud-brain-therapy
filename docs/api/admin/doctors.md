# 医生账号管理

> Extracted from admin-api.md

## 医生账号管理

### GET /api/admin/users/doctors

- **用途**：医生账号列表（院内人员）。不含实训学生（`roleId = student`），学生见 [training.md](training.md) 的 `GET /api/admin/training/students`。
- **Token**：`adminToken`。
- **响应字段 `data`**：

```json
[
  {
    "doctorAccountId": 1,
    "username": "doctor001",
    "name": "张明远",
    "roleId": "doctor",
    "roleName": "门诊医生",
    "departmentName": "神经内科",
    "title": "主任医师",
    "linkedDoctorId": 1,
    "enabled": true
  }
]
```

### POST /api/admin/doctor-account/save

- **用途**：新增或编辑医生端账号。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "doctorAccountId": 1,
  "username": "doctor001",
  "password": "123456",
  "name": "张明远",
  "roleId": "doctor",
  "roleName": "门诊医生",
  "departmentName": "神经内科",
  "title": "主任医师",
  "linkedDoctorId": 1
}
```

- **响应字段 `data`**：

```json
{
  "doctorAccountId": 1,
  "username": "doctor001",
  "roleId": "doctor",
  "enabled": true
}
```

### POST /api/admin/doctor-account/status

- **用途**：启用或停用医生端账号。
- **Token**：`adminToken`。
- **请求字段**：

```json
{
  "doctorAccountId": 1,
  "enabled": true
}
```

- **响应字段 `data`**：

```json
{
  "doctorAccountId": 1,
  "enabled": true
}
```

---

