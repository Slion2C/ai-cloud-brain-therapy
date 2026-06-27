# 患者端 API 缺口记录

> 记录当前后端 API 未覆盖但前端已实现 Mock 降级的功能点。

## 1. POST /api/ai/consult/chat 缺少 doctorId

**问题**：AI 分诊推荐医生时只返回医生名字（`recommendedDoctor`），未返回 `doctorId`，导致：

- 前端无法直接通过 ID 查询医生详情
- 确认分诊后跳转挂号时无法直接传入 doctorId

**建议**：响应体中增加 `doctorId` 字段（可选，number），便于后续操作。

**优先级**：高 — 影响 AI 分诊 → 挂号流转效率。

---

## 2. 缺少医生详情查询接口

**问题**：当前仅提供 `GET /api/doctor/list`（全量/按科室过滤），没有按 ID 查询单个医生详情的接口。

**建议**：新增 `GET /api/doctor/{doctorId}`，返回与 `Doctor` 类型一致的详情，包括 `title`、`specialty`、`queueCount`、`estimatedWaitMinutes`、`timeSlots` 等信息。

**优先级**：中 — 当前前端通过 `/api/doctor/list` 按名称匹配降级可用。

---

## 前端 Mock 降级方案

在两个 API 缺口补齐前，前端自动降级：

```
POST /api/ai/consult/chat
  └─ doctorId 存在 → GET /api/doctor/{doctorId}
  └─ doctorId 不存在 → GET /api/doctor/list 按名称匹配
```

Mock 已实现：
- `POST /api/ai/consult/chat` 返回 `doctorId: 1`
- `GET /api/doctor/*` 通配处理器模拟医生详情查询
- `/api/doctor/list` 医生名称与分诊推荐名称一致（张明华、李敏、王丽）

后端补齐以上两个接口后，前端无需任何代码改动。
