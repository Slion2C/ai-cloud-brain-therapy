# 患者端 API 待修清单

> 记录后端 API 文档与实际实现不一致的问题，以及前端临时绕过方案。
> 待后端修复后关闭对应条目。

---

##  1. `POST /api/ai/consult/chat` 缺少 doctorId

| 项目 | 说明 |
| ------ | ------ |
| **问题** | AI 分诊推荐医生时只返回 `recommendedDoctor`（名字），未返回 `doctorId` |
| **影响** | 前端无法直接查医生详情，确认分诊后跳转挂号无法传入 doctorId |
| **建议** | 响应体中增加可选字段 `doctorId`（number） |
| **优先级** | **高** — 阻塞 AI 分诊 → 挂号流转 |
| **前端绕过** | 已实现 Mock 降级：`doctorId` 不存在时按名称匹配 |

---

##  2. 缺少 `GET /api/doctor/{doctorId}`

| 项目 | 说明 |
| ------ | ------ |
| **问题** | 仅有 `GET /api/doctor/list`（全量/按科室过滤），无单医生详情接口 |
| **建议** | 新增 `GET /api/doctor/{doctorId}`，返回 `Doctor` 详情（含 `title`、`specialty`、`queueCount`、`estimatedWaitMinutes`、`timeSlots`） |
| **优先级** | **中** — 可通过 `/api/doctor/list` 按名称匹配降级 |
| **前端绕过** | Mock 中已实现 `GET /api/doctor/*` 通配处理器模拟详情查询 |

---

##  3. `POST /api/patient/login` 文档未同步实际字段

| 项目 | 说明 |
| ------ | ------ |
| **问题** | 后端 `PatientLoginRequest` 包含 `deviceId`（必填）和 `rememberPassword`（可选），但 `docs/api/patient/endpoints.md` 未列出 |
| **需修改** | `docs/api/patient/endpoints.md` 补充请求字段说明 |
| **优先级** | **高** — 文档与代码不一致，阻塞前端对接 |
| **前端绕过** | `LoginView.vue` 已补发 `deviceId`（自动生成 UUID）和 `rememberPassword`（false） |

### 字段对比

| 字段 | 文档状态 | 后端实际 | 说明 |
| ------ | ------ | ------ | ------ |
| `deviceId` | ❌ 未列出 | ✅ 必填 (`@NotBlank`) | 前端已自动生成 UUID 持久化到 localStorage |
| `rememberPassword` | ❌ 未列出 | ✅ 可选 (`Boolean`) | 前端默认传 `false` |

---

##  4. `GET /api/patient/home/summary` 未实现

| 项目 | 说明 |
| ------ | ------ |
| **问题** | 该接口在 `docs/api/backup/patient-api-full.md` 中有设计定义，但后端 `registration-service` 未编写对应 Controller，返回 `NoResourceFoundException` |
| **文档状态** | 备份文档 ✅ 已设计；`endpoints.md` ❌ 未记录 |
| **后端状态** | ❌ 未实现 — `registration-service` 源码中无此路由 |
| **定义响应** | `{ patientName, pendingRegistrationCount, latestRegistration, latestMedicalRecord, latestPrescription }` |
| **优先级** | **高** — 患者首页核心数据，无此接口首页全空白 |
| **前端绕过** | `HomeView.vue` 中 `getHomeSummary()` 已加 `.catch(() => null)`，不会崩页面但首页无数据 |

### 设计定义的响应结构

```json
{
  "patientName": "王小明",
  "pendingRegistrationCount": 1,
  "latestRegistration": {
    "registrationId": 1,
    "departmentName": "呼吸内科",
    "doctorName": "张医生",
    "queueNo": "A001",
    "status": "PENDING",
    "statusText": "待就诊"
  },
  "latestMedicalRecord": {
    "recordId": 1,
    "diagnosis": "胸闷待查",
    "visitTime": "2026-06-23 10:00"
  },
  "latestPrescription": {
    "prescriptionId": 1,
    "prescriptionNo": "RX202606230001",
    "status": "PENDING_DISPENSE"
  }
}
```

---

## 前端 Mock 降级汇总

在四个 API 缺口补齐前，前端自动降级：

```
POST /api/ai/consult/chat
  └─ doctorId 存在 → GET /api/doctor/{doctorId}
  └─ doctorId 不存在 → GET /api/doctor/list 按名称匹配

GET /api/patient/home/summary
  └─ 后端未实现 → HomeView 静默降级，首页显示空状态
```

Mock 已覆盖：

- `POST /api/ai/consult/chat` — 返回 `doctorId: 1`
- `GET /api/doctor/*` — 通配处理器模拟医生详情
- `/api/doctor/list` — 医生名称与分诊推荐名称一致（张明华、李敏、王丽）
- `GET /api/patient/home/summary` — Mock 返回首页聚合数据

> 后端补齐以上接口后，前端无需任何代码改动。
