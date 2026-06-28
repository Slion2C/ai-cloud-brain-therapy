# 患者端 API 缺口收口记录

> 记录患者端 API 文档与前端临时 Mock 降级的收口情况。以下问题已按正式接口契约写入 `endpoints.md`，待后端实现完全对齐后，前端可删除对应 Mock 降级。

## 1. POST /api/ai/consult/chat 推荐医生 ID

**原问题**：AI 分诊推荐医生时只返回医生名字 `recommendedDoctor`，未返回 `doctorId`，导致前端无法直接通过 ID 查询医生详情，也无法在确认分诊后稳定跳转挂号。

**收口契约**：

- `POST /api/ai/consult/chat` 响应 `data` 增加 `departmentId`、`doctorId`。
- `POST /api/ai/consult/chat/stream` 的 `final` 事件 `data` 同步增加 `departmentId`、`doctorId`。
- 后端应优先返回明确 ID；如果真实模型只生成名称，后端需要在返回前按科室/医生名称完成匹配。

**前端临时降级**：

- `doctorId` 存在时，前端直接使用 `GET /api/doctor/{doctorId}` 查询详情。
- `doctorId` 不存在时，前端暂时通过 `GET /api/doctor/list` 按名称匹配。

## 2. GET /api/doctor/{doctorId} 医生详情接口

**原问题**：仅有 `GET /api/doctor/list`，没有按 ID 查询单医生详情接口。

**收口契约**：

- 新增 `GET /api/doctor/{doctorId}`。
- 支持可选 Query 参数 `visitDate`。
- 返回医生基础资料、科室、职称、专长、可用状态、排队估算和 `timeSlots`。
- `timeSlots` 中包含 `scheduleId`、`slotId`、时间段、剩余号源和状态。

**前端临时降级**：

- Mock 中保留 `GET /api/doctor/*` 通配处理器，直到后端真实接口稳定可用。

## 3. POST /api/patient/login 旧记住密码字段

**原问题**：旧实现曾要求 `deviceId`，并存在 `rememberPassword` 字段，容易让前端误以为后端仍需要保存可还原密码。

**收口契约**：

- `deviceId` 是历史兼容字段，非必填。
- `rememberPassword` 是历史兼容字段，默认 `false`。
- 后端不再保存、不加密、不返回原始密码或可还原密码。
- 正式记住密码能力交由浏览器原生凭据管理器处理。

**前端处理**：

- 前端可以暂时继续传本地生成的 `deviceId` 兼容旧后端。
- 后端完成收口后，前端可移除该兼容字段。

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
