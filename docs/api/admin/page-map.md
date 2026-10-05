# 页面与接口对应关系

> Extracted from admin-api.md

## 页面与接口对应关系

| 页面 | 主要接口 |
|---|---|
| 登录 | `POST /api/admin/login` |
| 首页概览 | `GET /api/admin/users/patients`、`GET /api/admin/users/doctors`、`GET /api/admin/departments`、`GET /api/admin/drugs`、`GET /api/admin/ai-logs` |
| 患者管理 | `GET /api/admin/users/patients`、`POST /api/admin/patient/save`、`POST /api/admin/patient/status` |
| 医生账号管理 | `GET /api/admin/users/doctors`、`POST /api/admin/doctor-account/save`、`POST /api/admin/doctor-account/status` |
| 教学总览 | `GET /api/admin/training/overview`、`GET /api/admin/training/export.csv` |
| 实训案例 | `GET /api/admin/training/cases`、`POST /api/admin/training/cases/{caseId}/retire` |
| 场次与邀请码 | `GET/POST /api/admin/training/invites`、`PUT /api/admin/training/invites/{inviteId}` |
| 实训学生 | `GET /api/admin/training/students`、`POST /api/admin/training/students/{doctorAccountId}/status` |
| 科室管理 | `GET /api/admin/departments`、`POST /api/admin/department/save`、`POST /api/admin/department/status` |
| 排班管理 | `GET /api/admin/doctors`、`GET /api/admin/schedules`、`POST /api/admin/schedule/save`、`POST /api/admin/schedule/status`、`POST /api/admin/schedule/ai-generate` |
| 药品/库存管理 | `GET /api/admin/drugs`、`POST /api/admin/drug/save`、`POST /api/admin/drug/status` |
| 检查/检验项目 | `GET /api/admin/exam-items`、`GET /api/admin/lab-items` |
| 知识库 Prompt | `GET /api/admin/ai-prompts`、`POST /api/admin/ai-prompts/save`、`POST /api/admin/ai-prompts/status` |
| RAG 文档 | `GET /api/admin/rag-documents`、`GET /api/admin/rag-documents/{documentId}`、`GET /api/admin/rag-documents/{documentId}/chunks`、`POST /api/admin/rag-documents/upload`、`POST /api/admin/rag-documents/{documentId}/status`、`POST /api/admin/rag-documents/{documentId}/resync` |
| 规则库 | `GET /api/admin/disease-rules`、`POST /api/admin/disease-rule/save`、`POST /api/admin/disease-rule/status`、`GET /api/admin/indicator-rules`、`POST /api/admin/indicator-rule/save`、`POST /api/admin/indicator-rule/status` |
| AI 配置 | `GET /api/admin/ai-config`、`POST /api/admin/ai-config/save` |
| 通知模板 | `GET /api/admin/notification-templates`、`GET /api/admin/notification-templates/{id}`、`POST /api/admin/notification-templates/save`、`POST /api/admin/notification-templates/status` |
| 通知审计 | `GET /api/admin/notification-audit` |

<!-- five-extension-admin:start -->
