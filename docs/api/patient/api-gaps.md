# 患者端 — 后端问题清单

> 记录后端需要修复的问题，供后端团队处理。
> 前端已全部实现 Mock 降级，补齐后无需前端改动。

## □ 1. AI 分诊响应缺少 doctorId

**接口**：`POST /api/ai/consult/chat`

**问题**：响应中只返回 `recommendedDoctor`（名字），未返回 `doctorId`，导致前端无法直接跳转医生详情和挂号。

**建议**：响应体增加可选字段 `doctorId`（number）。

**优先级**：高

**前端降级**：Mock 中已模拟返回 `doctorId`；真实接口 `doctorId` 不存在时按名称匹配。

## □ 2. 缺少医生详情查询接口

**接口**：`GET /api/doctor/{doctorId}`

**问题**：仅有 `GET /api/doctor/list`（全量/按科室过滤），无单医生详情接口。

**建议**：新增 `GET /api/doctor/{doctorId}`，返回含 `title`、`specialty`、`queueCount`、`estimatedWaitMinutes`、`timeSlots` 的详情。

**优先级**：中

## □ 3. 登录接口文档未同步

**接口**：`POST /api/patient/login`

**问题**：后端 `PatientLoginRequest` 实际要求 `deviceId`（`@NotBlank` 必填）和 `rememberPassword`（可选），但 `docs/api/patient/endpoints.md` 未列出。

**需修改**：更新 `endpoints.md` 补充请求字段说明。

**优先级**：高

## □ 4. business-service 未部署，四个患者接口无法访问

### 根因

`PatientProfileController.java` 已在 `business-service` 中完整实现了患者接口，但该项目未纳入 Docker 部署且网关路由指向错误。

| 接口 | 当前路由到 | 实际报错 |
| ------ | ----------- | -------- |
| `GET /api/patient/info` | `auth-service` | 401 |
| `PUT /api/patient/info` | `auth-service` | 401 |
| `GET /api/patient/home/summary` | `registration-service` | 500 |
| `GET /api/patient/health-trend` | 无路由 | - |

### 后端需要处理

在 `gateway-service.yml` 中：
1. 新增 `business-service` 路由，将患者接口指向该服务
2. 从 `auth-service` 路由中移除 `/api/patient/info`
3. 从 `registration-service` 路由中移除 `/api/patient/home/**`

### 前端 Mock 降级

在接口补齐前，前端已自动降级：

```
POST /api/ai/consult/chat      → doctorId 存在则查医生详情，否则按名称匹配
GET /api/patient/home/summary   → 后端未实现 → HomeView 静默降级，首页显示空状态
```

Mock 已覆盖：`POST /api/ai/consult/chat`、`GET /api/doctor/*`、`GET /api/patient/home/summary`

> 后端补齐接口后，前端无需任何代码改动。

## □ 5. 各微服务 Spring Security 未放行患者 API

各业务微服务（registration、outpatient、prescription、inspection）的 `AuthSecurityConfig` 均使用 `anyRequest().authenticated()` 但未添加 JWT 解析 Filter，网关透传的 `Authorization` 头下游无法识别。

**建议方案 A（推荐）**：添加 JWT 解析 Filter 设置 Security 上下文。
**建议方案 B（临时）**：将患者路径加入 `permitAll()`，依赖网关校验。

## ✅ 6. 挂号页缺少 `GET /api/registration/schedules`（已修复）

> **状态**：前端已修复 ✓ | 后端接口可用 ✓ | 种子数据已补充 ✓

**接口**：`GET /api/registration/schedules?departmentId=&visitDate=`

**修复记录**：
1. `useRegistration.ts` 新增 `getSchedules()` 调用该接口
2. `RegistrationView.vue` 选科室/日期后调用 `loadSchedules()`
3. `types/index.ts` 新增 `Schedule`、`Slot` 类型
4. `deploy/db/seed-feature-data.sql` 写入 15 个排班记录（含 30 分钟间隔号源时段）
