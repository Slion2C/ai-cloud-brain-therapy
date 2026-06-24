# 前端接口联调 — 通用说明

> 更新时间：2026-06-23  
> 后端统一入口：`http://localhost:8080`。

## 1. 联调总入口

| 项目 | 地址 |
|---|---|
| API Gateway | `http://localhost:8080` |
| Knife4j / Swagger | `http://localhost:8080/doc.html` |
| 患者端 | `http://127.0.0.1:5173` |
| 医生端 | `http://127.0.0.1:5174` |
| 管理端 | `http://127.0.0.1:5175` 或 Vite 实际端口 |

所有前端请求都走 Gateway，不直连后端微服务端口。

## 2. 统一响应与错误处理

普通 JSON 接口统一响应：

```json
{
  "code": 200,
  "message": "success",
  "data": {}
}
```

前端只消费 `data`。建议处理规则：

| HTTP / code | 前端处理 |
|---|---|
| `200` | 使用 `data` 渲染 |
| `400` | 表单参数错误，展示 `message` |
| `401` | token 失效或未登录，清理当前端登录态并跳转登录页 |
| `403` | 角色不允许访问，展示无权限 |
| `404` | 数据不存在，展示空态 |
| `409` | 状态冲突，例如重复开方、已完成后再次操作 |
| `500` | 后端异常，展示通用错误并保留重试按钮 |

需要登录的接口统一请求头：

```http
Authorization: Bearer <token>
```

## 3. Token、账号与角色

| 端 | 登录接口 | 本地存储建议 key |
|---|---|---|
| 患者端 | `POST /api/patient/login` | `patientToken` |
| 医生端 | `POST /api/doctor/login` | `doctorToken` |
| 管理端 | `POST /api/admin/login` | `adminToken` |

演示账号：

| 账号 | 密码 | 角色 |
|---|---|---|
| `patient001` | `123456` | 患者 |
| `doctor001` | `123456` | 门诊医生，当前绑定张明远 |
| `doctor002` | `123456` | 门诊医生，当前绑定呼吸内科张医生 |
| `exam001` | `123456` | 检查医生 |
| `lab001` | `123456` | 检验医生 |
| `pharmacy001` | `123456` | 药房管理员 |
| `admin` | `123456` | 系统管理员 |
| `ops001` | `123456` | 运维管理员 |
| `audit001` | `123456` | 审计管理员 |

## 4. SSE 流式协议

流式接口统一使用 `POST + fetch`，不要用原生 `EventSource`，因为需要携带 JWT Header。

```http
POST <stream-api>
Accept: text/event-stream
Authorization: Bearer <token>
```

事件类型：

| event | 含义 | 前端处理 |
|---|---|---|
| `start` | 开始生成 | 开启 loading |
| `delta` | 分段文本 | 追加显示 |
| `final` | 完整结构化结果 | 填充最终表单、审核结果或建议卡片 |
| `error` | 错误信息 | 展示错误，可回退同步接口 |
| `done` | 流结束 | 关闭 loading |

如果连接异常但已经收到 `final`，按成功处理；如果未收到 `final`，回退同步接口或提示重试。

## 5. WebSocket 通知

WebSocket 地址：

```text
ws://localhost:8080/ws/notifications
```

使用 STOMP。连接时携带：

```http
Authorization: Bearer <token>
```

订阅：

```text
/user/queue/notifications
```

客户端发送：

```text
/app/notifications/read
/app/notifications/ack
/app/notifications/ping
```

前端规则：

- 登录后连接 WebSocket，退出登录时断开。
- 收到通知后按 `id` 或 `eventId` 去重。
- 收到通知后发送 ACK。
- WebSocket 失败不影响主流程，使用 REST 通知列表兜底。

## 6. 状态枚举

挂号状态：

```text
PENDING       待就诊
IN_PROGRESS   就诊中
COMPLETED     已完成
CANCELLED     已取消
```

检查/检验申请状态：

```text
PENDING       待处理
PROCESSING    处理中
COMPLETED     已完成
CANCELLED     已取消
```

处方状态：

```text
PENDING_DISPENSE  待发药
DISPENSED         已发药
RETURNED          已退药
```

通知投递状态：

```text
PENDING
DELIVERED
ACKED
FAILED
```

风险等级：

```text
高风险
中风险
低风险
未评估
```

## 7. 数据库交接口径

前端 worker 不需要直接操作数据库，但需要理解数据归属和状态来源。

| 环境 | 数据库 |
|---|---|
| 运行库 | `cloudbrain` |
| 测试库 | `cloudbrain_test` |

Flyway 迁移脚本位置：

```text
backend/admin-service/src/main/resources/db/migration
```

主要表与服务归属：

| 服务 | 表 |
|---|---|
| `auth-service` | `patient`、`doctor_account`、`admin_account` |
| `registration-service` | `department`、`doctor`、`doctor_schedule`、`registration` |
| `outpatient-service` | `consultation_record`、`medical_record` |
| `prescription-service` | `prescription`、`prescription_item`、`pharmacy_inventory`、`pharmacy_transaction` |
| `inspection-service` | `exam_item`、`lab_item`、`exam_order`、`lab_order`、`exam_result`、`lab_result` |
| `ai-service` | `triage_session`、`triage_message`、`triage_result`、`ai_call_log`、`ai_prompt_template`、`rag_knowledge`、`rag_document`、`rag_chunk`、`ai_provider_config`、`disease_rule`、`clinical_indicator_rule` |
| `notification-service` | `notification_message`、`notification_template` |
| `admin-service` | 管理端 facade，不直接拥有跨业务表；Flyway 迁移脚本统一放在 admin-service |
