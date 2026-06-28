# 页面与接口对应关系

> Extracted from patient-api.md

## 页面与接口对应关系

| 页面 | 主要接口 |
|---|---|
| 登录/注册 | `POST /api/auth/captcha/send`、`POST /api/patient/login`、`POST /api/patient/register` |
| 首页 | `GET /api/patient/home/summary` |
| AI 分诊 | `POST /api/ai/consult/chat/stream`、`POST /api/triage/consult`、`GET /api/triage/result/{triageId}` |
| 挂号 | `GET /api/department/list`、`GET /api/doctor/list`、`GET /api/doctor/{doctorId}`、`GET /api/registration/queue-estimate`、`POST /api/registration/create` |
| 挂号记录 | `GET /api/registration/list`、`GET /api/registration/detail/{registrationId}`、`POST /api/registration/cancel` |
| 病历 | `GET /api/medical-record/list`、`GET /api/medical-record/detail/{recordId}` |
| 处方 | `GET /api/prescription/list`、`GET /api/prescription/detail/{prescriptionId}` |
| 检查/检验结果 | `GET /api/exam-result/list`、`GET /api/exam-result/detail/{examId}`、`GET /api/lab-result/list`、`GET /api/lab-result/detail/{labId}` |
| 健康建议 | `GET /api/health-advice/latest`、`POST /api/ai/health-advice/generate/stream` |
| 通知 | `GET /api/notifications`、`POST /api/notifications/{id}/read`、`ws://localhost:8080/ws/notifications` |

<!-- five-extension-patient:start -->
