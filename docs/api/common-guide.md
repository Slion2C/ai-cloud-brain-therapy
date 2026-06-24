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

<!-- five-extension-common:start -->
## ?????????????????????

> ??????????????????????????????????????????????

## 10. 状态枚举

| 枚举 | 值 | 说明 |
|---|---|---|
| expireStatus | NORMAL | 正常 |
| expireStatus | NEAR_EXPIRE | 近效期 |
| expireStatus | EXPIRED | 已过期 |
| deviceStatus | ENABLED | 启用 |
| deviceStatus | STOPPED | 停用 |
| deviceStatus | MAINTENANCE | 维修中 |
| deviceStatus | ABNORMAL | 异常 |
| chartType | LINE | 折线图 |
| chartType | BAR | 柱状图 |
| chartType | PIE | 饼图 |
| accountType | PATIENT | 患者账号 |
| accountType | DOCTOR | 医生账号 |
| accountType | ADMIN | 管理员账号 |
| shiftType | AM | 上午排班 |
| shiftType | PM | 下午排班 |
| scheduleStatus | OPEN | 可预约 |
| scheduleStatus | STOPPED | 停诊或停用 |
| scheduleStatus | FULL | 号源已满 |
| registrationStatus | PENDING | 待就诊 |
| registrationStatus | IN_PROGRESS | 就诊中 |
| registrationStatus | COMPLETED | 已完成 |
| registrationStatus | CANCELLED | 已取消 |

## 11. 页面与接口对应关系

| 页面 | 接口 |
|---|---|
| 药房库存批次 | `/api/pharmacy/inventory/batches`、`/api/pharmacy/inventory/batch/save` |
| 药房发药 | `/api/pharmacy/dispense/confirm` |
| 药房退药 | `/api/pharmacy/return/confirm` |
| 设备管理 | /api/admin/devices/** |
| 排班管理 | /api/admin/schedules、/api/admin/schedule/save、/api/admin/schedule/status、/api/admin/schedule/ai-generate |
| 患者预约挂号 | /api/registration/schedules、/api/registration/queue-estimate、/api/registration/create |
| 统计首页 | `/api/admin/statistics/**` |
| 图表看板 | `/api/admin/statistics/charts/**` |
| RBAC 管理 | `/api/admin/rbac/**` |

## 12. 数据库交接口径

- 药房批次建议新增 `pharmacy_inventory_batch`，发药/退药流水继续写入药房流水表或新增批次流水表。
- 医疗设备建议新增 medical_device_category、medical_device、medical_device_maintenance、medical_device_usage_record。
- 医生排班沿用 doctor_schedule 作为上午/下午大排班表，使用 doctor_schedule_slot 保存 30 分钟小号源段，registration.schedule_id 和 registration.slot_id 绑定具体排班与号源。
- 患者挂号时必须以数据库中的启用排班和启用 slot 为准，后端事务内同时扣减大排班余量和小号源余量。
- 统计接口优先从挂号、问诊、处方、检查检验、药房、设备表聚合读取。
- RBAC 建议新增角色、菜单、权限、账号角色、角色菜单、角色权限关联表。
- 所有新增表应通过 Flyway 迁移脚本创建，禁止依赖 JPA 自动建表。
<!-- five-extension-common:end -->

