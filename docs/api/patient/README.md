# Patient API — 患者端接口文档索引

> 患者端 API 文档，按领域拆分。Base URL: `/api`（开发环境可通过 `config.useMock` 开启 Mock 模式）。

Base URL: `/api`（开发环境可通过 `config.useMock` 开启 Mock 模式）。

---

## 认证方式

- **登录前**：验证码接口无需 Token
- **登录后**：所有请求需要在 `Authorization` 头携带 `Bearer {patientToken}`，Token 存于 `localStorage.patientToken`
- **过期处理**：后端返回 `401` 时自动清除 Token 并跳转到登录页

## 通用响应格式

```json
{
  "code": 200,
  "message": "success",
  "data": { /* 业务数据 */ }
}
```

- `code` 为 `200` 时请求成功，非 `200` 时为错误
- 详细接口定义见 [endpoints.md](endpoints.md)

---

## 端点总览

### 认证 `POST /api/auth/*`
| 方法 | 路径 | 用途 | Token |
|------|------|------|-------|
| POST | `/api/auth/captcha/send` | 发送验证码 | 否 |
| POST | `/api/auth/captcha/verify` | 校验验证码 | 否 |

### 患者 `POST /api/patient/*`
| 方法 | 路径 | 用途 | Token |
|------|------|------|-------|
| POST | `/api/patient/register` | 患者注册 | 否 |
| POST | `/api/patient/login` | 患者登录 | 否 |
| GET | `/api/patient/info` | 获取患者信息 | 是 |
| PUT | `/api/patient/info` | 更新患者信息 | 是 |

### 首页 `GET /api/patient/home/*`
| 方法 | 路径 | 用途 | Token |
|------|------|------|-------|
| GET | `/api/patient/home/summary` | 首页聚合摘要 | 是 |
| GET | `/api/patient/health-trend` | 健康趋势数据 | 是 |

### AI 分诊 `POST/GET /api/(ai|triage)/*`
| 方法 | 路径 | 用途 | Token |
|------|------|------|-------|
| POST | `/api/ai/consult/chat` | AI 分诊对话 | 是 |
| POST | `/api/triage/consult` | 确认分诊草稿 | 是 |
| GET | `/api/triage/result/{triageId}` | 查询分诊结果 | 是 |

### 科室与医生 `GET /api/(department|doctor)/*`
| 方法 | 路径 | 用途 | Token |
|------|------|------|-------|
| GET | `/api/department/list` | 科室列表 | 是 |
| GET | `/api/doctor/list?departmentId=` | 医生列表（可选筛选） | 是 |
| GET | `/api/doctor/{doctorId}?visitDate=` | 医生详情与可约号源 | 是 |

### 挂号 `POST/GET /api/registration/*`
| 方法 | 路径 | 用途 | Token |
|------|------|------|-------|
| GET | `/api/registration/queue-estimate` | 排队预估（Query: doctorId, visitDate, timeSlot） | 是 |
| POST | `/api/registration/create` | 创建挂号 | 是 |
| GET | `/api/registration/detail/{registrationId}` | 挂号详情 | 是 |
| GET | `/api/registration/list` | 挂号记录列表 | 是 |
| POST | `/api/registration/cancel` | 取消挂号 | 是 |

### 病历 `GET /api/medical-record/*`
| 方法 | 路径 | 用途 | Token |
|------|------|------|-------|
| GET | `/api/medical-record/list` | 病历列表 | 是 |
| GET | `/api/medical-record/detail/{recordId}` | 病历详情 | 是 |

### 处方 `GET /api/prescription/*`
| 方法 | 路径 | 用途 | Token |
|------|------|------|-------|
| GET | `/api/prescription/list` | 处方列表 | 是 |
| GET | `/api/prescription/detail/{prescriptionId}` | 处方详情 | 是 |

### 检查/检验结果 `GET /api/(exam-result|lab-result)/*`
| 方法 | 路径 | 用途 | Token |
|------|------|------|-------|
| GET | `/api/exam-result/list` | 检查结果列表 | 是 |
| GET | `/api/exam-result/detail/{examId}` | 检查结果详情 | 是 |
| GET | `/api/exam-result/detail/{examId}/lesion-view` | 胸部 CT 病灶三维视图 | 是 |
| GET | `/api/lab-result/list` | 检验结果列表 | 是 |
| GET | `/api/lab-result/detail/{labId}` | 检验结果详情 | 是 |

### 健康建议 `GET/POST /api/(health-advice|ai/health-advice)/*`
| 方法 | 路径 | 用途 | Token |
|------|------|------|-------|
| GET | `/api/health-advice/latest` | 最新健康建议 | 是 |
| POST | `/api/ai/health-advice/generate` | 生成健康建议 | 是 |

### 通知 `GET/POST /api/notifications/*`
| 方法 | 路径 | 用途 | Token |
|------|------|------|-------|
| GET | `/api/notifications` | 通知列表与未读数 | 是 |
| POST | `/api/notifications/{id}/read` | 标记通知已读 | 是 |

---

## Mock 模式

项目使用 Mock 模式开发，所有端点实现在 `src/api/mockHandlers.ts` 中。开启方式：`config.useMock = true`。

- Mock 数据严格对齐类型定义（见 `src/types/index.ts`）
- 调试日志以 `[Mock]` 前缀输出到浏览器控制台

---

## 详细文档

| 文档 | 内容 |
|------|------|
| [endpoints.md](endpoints.md) | 各接口完整请求/响应示例 |
| [page-map.md](page-map.md) | 页面与接口对应关系 |
