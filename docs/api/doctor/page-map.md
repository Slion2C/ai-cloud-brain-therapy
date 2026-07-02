# 页面与接口对应关系

> Extracted from doctor-api.md

## 页面与接口对应关系

| 页面 | 主要接口 |
|---|---|
| 登录 | `POST /api/doctor/login` |
| 工作台 | `GET /api/doctor/workbench`、`GET /api/doctor/today-statistics` |
| 个人中心 | `GET /api/doctor/my-schedule` |
| 患者列表 | `GET /api/registration/doctor/list` |
| 患者详情 | `GET /api/registration/doctor/detail/{registrationId}` |
| 问诊记录 | `POST /api/consultation/save` |
| AI 病历 | `POST /api/medical-record/generate/stream`、`POST /api/medical-record/save` |
| 病历首页 | `GET /api/medical-record/doctor/list`、`GET /api/medical-record/doctor/detail/{recordId}` |
| 开具处方 | `POST /api/prescription/generate`（AI 开方）、`POST /api/prescription/check/stream`、`POST /api/prescription/create`、`GET /api/prescription/doctor/by-registration/{registrationId}`、`GET /api/prescription/doctor/detail/{prescriptionId}` |
| 处方管理 | `GET /api/prescription/doctor/by-registration/{registrationId}`（加载已有处方）、`GET /api/pharmacy/inventory/list`（库存搜索） |
| 检查申请 | `GET /api/exam-item/list`、`POST /api/exam-order/create` |
| 检验申请 | `GET /api/lab-item/list`、`POST /api/lab-order/create` |
| 门诊确认 | `POST /api/registration/doctor/complete` |
| 检查结果 | `GET /api/exam-order/doctor/result-list` |
| 检验结果 | `GET /api/lab-order/doctor/result-list` |
| 检查医生 | `GET /api/exam-order/exam-doctor/list`、`POST /api/exam-order/exam-doctor/start`、`POST /api/exam-order/exam-doctor/complete` |
| 检验医生 | `GET /api/lab-order/lab-doctor/list`、`POST /api/lab-order/lab-doctor/start`、`POST /api/lab-order/lab-doctor/complete` |
| 药房 | `GET /api/pharmacy/dispense/list`、`POST /api/pharmacy/dispense/confirm`、`GET /api/pharmacy/return/list`、`POST /api/pharmacy/return/confirm`、`GET /api/pharmacy/inventory/list`、`PUT /api/pharmacy/inventory/update`、`GET /api/pharmacy/transaction/list` |
| 通知 | `GET /api/notifications`、`POST /api/notifications/{id}/read`、`ws://localhost:8080/ws/notifications` |

<!-- five-extension-doctor:start -->