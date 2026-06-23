# 患者端 — 后端 API 缺失记录

> 对照文档：`前端worker交接文档.md`
> 前端基础设施（mock handler / composable / types / SSE）已全部补齐，
> 以下仅记录后端（真实服务端）尚未提供或有变动的 API 项。

## 后端待提供 API

| API | 状态 | 说明 |
| --- | --- | --- |
| `POST /api/auth/captcha/send` | ✅ Mock 已就绪 | 等待后端实现 |
| `POST /api/auth/captcha/verify` | ✅ Mock 已就绪 | 等待后端实现 |
| `POST /api/patient/register` | ✅ Mock 已就绪 | 等待后端实现 |
| `POST /api/patient/login` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/patient/info` | ✅ Mock 已就绪 | 等待后端实现 |
| `PUT /api/patient/info` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/patient/home/summary` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/patient/health-trend` | ✅ Mock 已就绪 | 等待后端实现 |
| `POST /api/ai/consult/chat` | ✅ Mock 已就绪 | 等待后端实现 |
| `POST /api/ai/consult/chat/stream` | ✅ Mock 已就绪 | 等待后端实现 |
| `POST /api/triage/consult` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/triage/result/{triageId}` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/department/list` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/doctor/list` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/registration/queue-estimate` | ✅ Mock 已就绪 | 等待后端实现 |
| `POST /api/registration/create` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/registration/detail/{registrationId}` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/registration/list` | ✅ Mock 已就绪 | 等待后端实现 |
| `POST /api/registration/cancel` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/medical-record/list` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/medical-record/detail/{recordId}` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/prescription/list` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/prescription/detail/{prescriptionId}` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/exam-result/list` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/exam-result/detail/{examId}` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/lab-result/list` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/lab-result/detail/{labId}` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/health-advice/latest` | ✅ Mock 已就绪 | 等待后端实现 |
| `POST /api/ai/health-advice/generate` | ✅ Mock 已就绪 | 等待后端实现 |
| `POST /api/ai/health-advice/generate/stream` | ✅ Mock 已就绪 | 等待后端实现 |
| `GET /api/notifications` | ✅ Mock 已就绪 | 等待后端实现 |
| `POST /api/notifications/{id}/read` | ✅ Mock 已就绪 | 等待后端实现 |
| `ws://localhost:8080/ws/notifications` (STOMP) | ✅ 客户端已实现 | 等待后端 WebSocket 端点就绪 |

## 说明

- 前端已全量覆盖 **32 个患者端 API + 1 个 WebSocket** 的 Mock 处理器
- `VITE_USE_MOCK=true` 时走 Mock 数据，`VITE_USE_MOCK=false` 时请求真实后端
- SSE 流式接口已实现 POST + fetch 客户端（`src/api/streamClient.ts`），支持 start/delta/final/error/done 事件
- WebSocket STOMP 客户端已实现（`src/api/notificationSocket.ts`），连接后自动订阅 `/user/queue/notifications`
