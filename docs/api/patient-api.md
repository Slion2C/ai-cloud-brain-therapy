# 患者端 API 文档

> 更新时间：2026-10-08
> 患者端统一使用 `patientToken`。无 token 的接口只有注册、登录和验证码。

## 接口列表

### POST /api/auth/captcha/send

- **用途**：发送验证码，患者登录页使用。
- **Token**：不需要。
- **请求字段**：

```json
{
  "phone": "13800000000"
}
```

- **响应字段 `data`**：

```json
{
  "captchaToken": "CAPTCHA-xxx",
  "expiresInSeconds": 300
}
```

### POST /api/auth/captcha/verify

- **用途**：校验验证码。
- **Token**：不需要。
- **请求字段**：

```json
{
  "captchaToken": "CAPTCHA-xxx",
  "code": "123456"
}
```

- **响应字段 `data`**：

```json
{
  "verified": true
}
```

### POST /api/patient/register

- **用途**：保留账号密码手工注册；推荐直接使用手机号验证码登录并在首次登录后完善患者资料。
- **Token**：不需要。
- **请求字段**：

```json
{
  "username": "13800000000",
  "password": "123456",
  "name": "王小明",
  "phone": "13800000000",
  "gender": "男",
  "age": 22,
  "allergyHistory": "青霉素过敏",
  "pastHistory": "无重大既往史",
  "currentMedication": "无",
  "privacyConsent": true,
  "sensitiveDataConsent": true,
  "captchaToken": "CAPTCHA-xxx",
  "captchaCode": "123456"
}
```

`privacyConsent` 和 `sensitiveDataConsent` 必须分别为 `true`。注册页面链接到《隐私与敏感个人信息处理说明》（`/privacy`）；服务端记录政策版本和同意时间，任一项未确认都拒绝注册。

手工注册必须同时提交手机号对应的 `captchaToken` 和6位 `captchaCode`。服务端先验证手机号所有权，再创建账号和唯一手机号绑定；验证码缺失、错误或手机号已被绑定时拒绝注册。已有账号的密码登录方式保持兼容。

- **响应字段 `data`**：

```json
{
  "patientId": 1,
  "username": "13800000000",
  "name": "王小明",
  "phone": "138****0000",
  "role": "PATIENT",
  "profileCompleted": true
}
```

### POST /api/patient/login

- **用途**：患者登录。
- **Token**：不需要。
- **请求字段**：

```json
{
  "loginMode": "PHONE_CODE",
  "username": "13800000000",
  "captchaToken": "CAPTCHA-xxx",
  "captchaCode": "123456",
  "privacyConsent": true
}
```

- **字段说明**：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| loginMode | string | 否 | `PASSWORD`（默认）或 `PHONE_CODE`。 |
| username | string | 是 | 密码模式为账号；验证码模式为11位手机号，首次使用可自动创建患者账号。 |
| password | string | 条件 | 仅密码模式必填；验证码模式无需密码。 |
| captchaToken | string | 否 | 手机号登录时使用的验证码 token，由 `POST /api/auth/captcha/send` 返回；账号密码登录可不传。 |
| captchaCode | string | 否 | 手机号登录时填写短信中的验证码；账号密码登录可不传。 |
| privacyConsent | boolean | 条件 | 首次使用未知手机号时必须为 `true`；已绑定账号登录不强制重复同意。 |
| deviceId | string | 否 | 历史兼容字段，来源于旧“记住密码”方案；正式接口不应强制要求，前端可不传。 |
| rememberPassword | boolean | 否 | 历史兼容字段，默认 `false`；后端不再保存或返回可还原密码。 |

验证码模式必须同时提供 `captchaToken` 和6位 `captchaCode`。验证通过后，已绑定唯一患者账号的手机号直接登录；未绑定手机号在 `privacyConsent=true` 时自动创建最小患者账号，姓名和健康资料保持空白，不设置默认密码。并发登录同一手机号只创建一个账号。历史手机号绑定多个账号时拒绝手机号登录，可继续使用账号密码登录。同一手机号60秒内重复发送返回429；登录提交不会自动发送短信。

登录响应中的 `newlyRegistered` 标识本次是否创建账号，`profileCompletionRequired` 标识是否需要完善患者信息，`patient.profileCompleted` 为持久化完成状态。新账号及尚未完成资料的返回账号跳转 `/patient/profile?onboarding=1`；保存有效资料后才能预约就诊。已有完成资料的患者直接进入原目标页。

兼容旧页面：未传 `loginMode` 时，同时提交11位手机号、验证码凭证和验证码的请求按 `PHONE_CODE` 处理，仍必须通过服务端短信校验。

- **响应字段 `data`**：

```json
{
  "token": "patient-jwt",
  "tokenType": "Bearer",
  "expiresIn": 7200,
  "newlyRegistered": false,
  "profileCompletionRequired": false,
  "patient": {
    "patientId": 1,
    "username": "patient001",
    "name": "王小明",
    "gender": "男",
    "age": 22,
    "phone": "138****5678",
    "allergyHistory": "青霉素过敏",
    "pastHistory": "无重大既往史",
    "currentMedication": "无",
    "profileCompleted": true
  }
}
```

### GET /api/patient/account-security

- **用途**：读取当前患者的账号密码设置状态，入口为“个人资料 → 账号与安全”。
- **Token**：必须为患者 Token，患者资料需已完善。
- **响应 `data`**：`username`、当前手机号 `phone`、`passwordLoginEnabled`、`usernameConfigurable`、`phoneBindingRequired`、`phoneEditable`。`phoneBindingRequired` 表示本次保存需完成首次绑定；仅无有效原手机号且无冲突绑定时，`phoneEditable` 为 `true`。
- 手机号首次注册账号在设置密码前禁用密码登录；界面隐藏系统生成的内部账号。

### POST /api/patient/account-credentials

- **用途**：验证当前绑定手机号后设置或修改密码。
- **Token**：必须为患者 Token；患者 ID 从认证信息取得。
- **请求**：`username`（仅首次设置必填）、`password`、新获取的 `captchaToken`、6位 `captchaCode`、`phone`（无有效原手机号的首次绑定必填）。已有有效原号必须验证原号；更换手机号通过个人资料页完成。
- 首次绑定与账号密码更新在同一事务中完成；验证码错误时不会改变手机号、绑定关系或密码。输入手机号变化后，前端清除旧验证码凭证并要求重新获取验证码。
- **规则**：首次账号为4–32位，以字母开头，仅使用字母、数字、下划线；保存后不可改名。密码为8–64位，包含字母和数字，UTF-8编码不超过72字节。已有账号可以修改密码。
- **响应**：与登录响应相同，前端更新当前会话；患者 ID 和就诊记录保持关联，手机号验证码登录继续可用。现有 JWT 的其他设备会话仍按原到期时间失效。
- **失败**：验证码无效、手机号绑定异常、资料未完善或账号已被占用时拒绝保存；账号占用返回409。

### GET /api/patient/info

- **用途**：获取当前患者资料。
- **Token**：`patientToken`。
- **响应字段 `data`**：

```json
{
  "patientId": 1,
  "username": "patient001",
  "name": "王小明",
  "gender": "男",
  "age": 22,
  "phone": "13800000000",
  "allergyHistory": "青霉素过敏",
  "pastHistory": "无重大既往史",
  "currentMedication": "无",
  "profileCompleted": true
}
```

### PUT /api/patient/info

- **用途**：修改当前患者资料。
- **Token**：`patientToken`。
- **必填字段**：姓名 `name`（最多32字）、11位手机号 `phone`；年龄、性别和健康资料选填。
- **首次补全**：`profileCompleted=false` 时必须分别提交 `privacyConsent=true`、`sensitiveDataConsent=true`。服务端记录政策版本和同意时间，并在有效保存后设置 `profileCompleted=true`；普通后续编辑不清除或重写已有授权记录。
- **手机号绑定**：首次资料页保持已验证的登录手机号。需要更换手机号时，必须提交新手机号对应的 `captchaToken`、`captchaCode`，并通过短信校验；其他患者已占用的手机号不能绑定。管理员不能直接改登录手机号，必须由患者本人验证。
- **请求字段**：

```json
{
  "name": "王小明",
  "gender": "男",
  "age": 22,
  "phone": "13800000000",
  "allergyHistory": "青霉素过敏",
  "pastHistory": "无重大既往史",
  "currentMedication": "无",
  "privacyConsent": true,
  "sensitiveDataConsent": true
}
```

- **响应字段 `data`**：

```json
{
  "patientId": 1,
  "name": "王小明",
  "phone": "13800000000",
  "allergyHistory": "青霉素过敏",
  "pastHistory": "无重大既往史",
  "currentMedication": "无",
  "profileCompleted": true
}
```

### GET /api/patient/home/summary

- **用途**：患者首页聚合摘要。
- **Token**：`patientToken`。
- **响应字段 `data`**：

```json
{
  "patientName": "王小明",
  "pendingRegistrationCount": 1,
  "latestRegistration": {
    "registrationId": 1,
    "departmentName": "呼吸内科",
    "doctorName": "张医生",
    "queueNo": "A001",
    "status": "PENDING",
    "statusText": "待就诊"
  },
  "latestMedicalRecord": {
    "recordId": 1,
    "diagnosis": "胸闷待查",
    "visitTime": "2026-06-23 10:00"
  },
  "latestPrescription": {
    "prescriptionId": 1,
    "prescriptionNo": "RX202606230001",
    "status": "PENDING_DISPENSE"
  }
}
```

### GET /api/patient/health-trend

- **用途**：患者健康趋势。
- **Token**：`patientToken`。
- **响应字段 `data`**：

```json
[
  {
    "date": "2026-06-23",
    "metricName": "血压",
    "metricValue": "120/80",
    "unit": "mmHg",
    "status": "NORMAL"
  }
]
```

### POST /api/ai/consult/chat

- **用途**：AI 分诊同步接口。
- **Token**：`patientToken`。
- **请求字段**：

```json
{
  "sessionId": "triage-session-1",
  "message": "胸闷气短 2 天，伴心悸",
  "answers": [
    {
      "question": "是否发热？",
      "answer": "无发热"
    }
  ]
}
```

- **响应字段 `data`**：

```json
{
  "reply": "建议优先选择呼吸内科或心内科进一步评估。",
  "draftTriageId": 1,
  "departmentId": 1,
  "recommendedDepartment": "呼吸内科",
  "doctorId": 2,
  "recommendedDoctor": "张医生",
  "riskLevel": "中风险",
  "evidence": "命中胸闷、气短关键词",
  "modelUsed": false,
  "mockUsed": true,
  "ragHit": true
}
```

- **前端处理说明**：
  - `departmentId`、`doctorId` 用于 AI 分诊后直接跳转挂号并预选科室/医生。
  - 后端应优先返回明确 ID；如果真实模型只生成名称，后端需要在返回前按科室/医生名称完成匹配。
  - 前端可以保留按名称匹配的降级逻辑，但不应把名称匹配作为正式接口契约。

### POST /api/ai/consult/chat/stream

- **用途**：AI 分诊流式接口。
- **Token**：`patientToken`。
- **请求字段**：同 `POST /api/ai/consult/chat`。
- **响应字段**：SSE 事件；`final` 事件的 `data` 字段如下。

```json
{
  "reply": "建议优先选择呼吸内科进一步评估。",
  "draftTriageId": 1,
  "departmentId": 1,
  "recommendedDepartment": "呼吸内科",
  "doctorId": 2,
  "recommendedDoctor": "张医生",
  "riskLevel": "中风险",
  "modelUsed": false,
  "mockUsed": true
}
```

### POST /api/triage/consult

- **用途**：确认 AI 分诊草稿，生成正式分诊结果。
- **Token**：`patientToken`。
- **请求字段**：

```json
{
  "draftTriageId": 1
}
```

- **响应字段 `data`**：

```json
{
  "triageId": 1,
  "patientId": 1,
  "departmentName": "呼吸内科",
  "doctorName": "张医生",
  "riskLevel": "中风险",
  "chiefComplaint": "胸闷气短 2 天",
  "confirmed": true
}
```

### GET /api/triage/result/{triageId}

- **用途**：查询分诊结果详情。
- **Token**：`patientToken`。
- **路径参数**：`triageId` — 分诊结果 ID
- **响应字段 `data`**：

```json
{
  "triageId": 1,
  "chiefComplaint": "胸闷气短 2 天",
  "recommendedDepartment": "呼吸内科",
  "recommendedDoctor": "张医生",
  "riskLevel": "中风险",
  "basis": "胸闷、气短、心悸",
  "attention": "如胸痛加重或呼吸困难，请及时急诊。"
}
```

分诊响应可选返回 `evidenceSummary`，用于展示证据状态，不包含患者来源 ID、原始输入或模型内部内容：

```json
{
  "gate": "READY_FOR_REVIEW | REVIEW_REQUIRED | BLOCKED",
  "evidenceMode": "RULE | RAG | VISION | MIXED | NONE",
  "claimCount": 1,
  "supportedClaimCount": 1,
  "validSourceCount": 1,
  "conflict": false,
  "reasonCodes": [],
  "traceId": "opaque-trace-id"
}
```

`READY_FOR_REVIEW` 仍表示需要医生确认；无可验证来源、来源冲突或来源失效时会进入 `REVIEW_REQUIRED` 或 `BLOCKED`。患者端只显示简化的参考依据和就医提示。

### GET /api/department/list

- **用途**：挂号页科室列表。
- **Token**：`patientToken`。
- **响应字段 `data`**：

```json
[
  {
    "id": 1,
    "name": "呼吸内科",
    "description": "呼吸系统相关疾病诊疗",
    "enabled": true
  }
]
```

### GET /api/doctor/list

- **用途**：挂号页医生列表。
- **Token**：`patientToken`。
- **Query 参数**：`departmentId`（可选，科室 ID）
- **响应字段 `data`**：

```json
[
  {
    "doctorId": 1,
    "name": "张医生",
    "departmentId": 1,
    "departmentName": "呼吸内科",
    "title": "副主任医师",
    "specialty": "呼吸系统疾病",
    "available": true,
    "queueCount": 3,
    "estimatedWaitMinutes": 30,
    "timeSlots": ["09:30", "10:00"]
  }
]
```

### GET /api/doctor/{doctorId}

- **用途**：患者端根据医生 ID 查询单医生详情，用于 AI 分诊推荐医生后跳转挂号、医生详情展示和号源确认。
- **Token**：`patientToken`。
- **请求字段**：无。

```json
{}
```

- **路径参数**：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| doctorId | number | 是 | 医生 ID。 |

- **Query 参数**：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| visitDate | string | 否 | 就诊日期，格式 `yyyy-MM-dd`；传入后返回该日期的排班、号源和排队估算。 |

- **响应字段 `data`**：

```json
{
  "doctorId": 2,
  "name": "张医生",
  "departmentId": 1,
  "departmentName": "呼吸内科",
  "title": "副主任医师",
  "specialty": "呼吸系统疾病",
  "available": true,
  "queueCount": 3,
  "estimatedWaitMinutes": 30,
  "timeSlots": [
    {
      "scheduleId": 10,
      "slotId": 101,
      "timeSlot": "09:00",
      "slotStartTime": "09:00:00",
      "slotEndTime": "09:30:00",
      "leftCount": 4,
      "status": "OPEN"
    }
  ]
}
```

- **前端处理说明**：
  - AI 分诊返回 `doctorId` 时，前端优先调用该接口加载医生详情。
  - `visitDate` 未传时可只展示医生基础资料；排队人数和号源可返回 `0` 或空数组。
  - 医生不存在、停诊或无可用号源时，按后端 `message` 展示提示，不再使用 Mock 医生详情。

### GET /api/registration/queue-estimate

- **用途**：挂号前排队估算。
- **Token**：`patientToken`。
- **Query 参数**：

```text
doctorId: 医生 ID
visitDate: 就诊日期，如 2026-06-23
timeSlot: 就诊时间段，如 09:30
```

- **响应字段 `data`**：

```json
{
  "doctorId": 1,
  "queueCount": 3,
  "estimatedWaitMinutes": 30,
  "available": true
}
```

### POST /api/registration/create

- **用途**：创建挂号。
- **Token**：`patientToken`。
- **请求字段**：

```json
{
  "doctorId": 1,
  "departmentId": 1,
  "visitDate": "2026-06-23",
  "visitTime": "09:30",
  "paymentMethod": "SELF_PAY",
  "triageId": 1
}
```

- **响应字段 `data`**：

```json
{
  "registrationId": 1,
  "registrationNo": "REG202606230001D01",
  "patientId": 1,
  "patientName": "王小明",
  "doctorId": 1,
  "doctorName": "张医生",
  "departmentName": "呼吸内科",
  "queueNo": "A001",
  "status": "PENDING",
  "statusText": "待就诊",
  "visitDate": "2026-06-23",
  "visitTime": "09:30"
}
```

### GET /api/registration/detail/{registrationId}

- **用途**：患者端挂号详情。
- **Token**：`patientToken`。
- **路径参数**：`registrationId` — 挂号 ID
- **响应字段 `data`**：

```json
{
  "registrationId": 1,
  "registrationNo": "REG202606230001D01",
  "departmentName": "呼吸内科",
  "doctorName": "张医生",
  "queueNo": "A001",
  "status": "PENDING",
  "statusText": "待就诊",
  "visitDate": "2026-06-23",
  "visitTime": "09:30",
  "clinicRoom": "门诊楼 3 层 301 诊室"
}
```

### GET /api/registration/list

- **用途**：患者端挂号记录列表。
- **Token**：`patientToken`。
- **响应字段 `data`**：

```json
[
  {
    "registrationId": 1,
    "registrationNo": "REG202606230001D01",
    "departmentName": "呼吸内科",
    "doctorName": "张医生",
    "queueNo": "A001",
    "status": "PENDING",
    "statusText": "待就诊",
    "visitDate": "2026-06-23",
    "visitTime": "09:30"
  }
]
```

### POST /api/registration/cancel

- **用途**：取消挂号。
- **Token**：`patientToken`。
- **请求字段**：

```json
{
  "registrationId": 1
}
```

- **响应字段 `data`**：

```json
{
  "registrationId": 1,
  "status": "CANCELLED",
  "statusText": "已取消"
}
```

### GET /api/medical-record/list

- **用途**：患者端病历列表。
- **Token**：`patientToken`。
- **响应字段 `data`**：

```json
[
  {
    "recordId": 1,
    "registrationId": 1,
    "chiefComplaint": "胸闷气短",
    "diagnosis": "胸闷待查",
    "doctorName": "张明远",
    "departmentName": "神经内科",
    "visitTime": "2026-06-23 10:00",
    "aiGenerated": true,
    "doctorConfirmed": true
  }
]
```

### GET /api/medical-record/detail/{recordId}

- **用途**：患者端病历详情。
- **Token**：`patientToken`。
- **路径参数**：`recordId` — 病历 ID
- **响应字段 `data`**：

```json
{
  "recordId": 1,
  "registrationId": 1,
  "chiefComplaint": "胸闷气短",
  "presentIllness": "活动后胸闷，休息后缓解",
  "pastHistory": "无重大既往史",
  "physicalExam": "生命体征平稳",
  "diagnosis": "胸闷待查",
  "treatmentAdvice": "建议完善检查并随访",
  "doctorName": "张明远",
  "departmentName": "神经内科",
  "aiGenerated": true,
  "doctorConfirmed": true
}
```

### GET /api/prescription/list

- **用途**：患者端处方列表。
- **Token**：`patientToken`。
- **响应字段 `data`**：

```json
[
  {
    "prescriptionId": 1,
    "prescriptionNo": "RX202606230001",
    "registrationId": 1,
    "diagnosis": "胸闷待查",
    "status": "PENDING_DISPENSE",
    "statusText": "待发药",
    "doctorName": "张明远",
    "createdAt": "2026-06-23 10:20",
    "items": []
  }
]
```

### GET /api/prescription/detail/{prescriptionId}

- **用途**：患者端处方详情。
- **Token**：`patientToken`。
- **路径参数**：`prescriptionId` — 处方 ID
- **响应字段 `data`**：

```json
{
  "prescriptionId": 1,
  "prescriptionNo": "RX202606230001",
  "diagnosis": "胸闷待查",
  "status": "PENDING_DISPENSE",
  "statusText": "待发药",
  "items": [
    {
      "drugName": "阿司匹林肠溶片",
      "specification": "100mg*30片",
      "dosage": "100mg",
      "frequency": "每日 1 次",
      "usageMethod": "口服",
      "quantity": "1"
    }
  ]
}
```

### GET /api/exam-result/list

- **用途**：患者端检查结果列表。
- **Token**：`patientToken`。
- **响应字段 `data`**：

```json
[
  {
    "resultId": 1,
    "type": "EXAM",
    "itemName": "胸部 CT",
    "resultSummary": "胸部 CT 未见明显异常",
    "abnormalFlags": "未见明显异常",
    "doctorInterpretation": "建议结合临床症状随访",
    "aiInterpretation": "AI 辅助解释内容",
    "createdAt": "2026-06-23 11:00"
  }
]
```

### GET /api/exam-result/detail/{examId}

- **用途**：患者端检查结果详情。
- **Token**：`patientToken`。
- **路径参数**：`examId` — 检查结果 ID
- **响应字段 `data`**：

```json
{
  "resultId": 1,
  "examNo": "EXR202606230001",
  "itemName": "胸部 CT",
  "resultSummary": "胸部 CT 未见明显异常",
  "abnormalFlags": "未见明显异常",
  "doctorInterpretation": "建议结合临床症状随访",
  "aiInterpretation": "AI 辅助解释内容",
  "createdAt": "2026-06-23 11:00"
}
```

### GET /api/exam-result/detail/{examId}/lesion-view

- **用途**：患者端查看当前胸部 CT 中已由医生确认并随最终报告发布的病灶三维定位。
- **Token**：`patientToken`。
- **路径参数**：`examId` — 检查结果 ID。
- **说明**：不支持患者写入；坐标为标准人体模型的归一化坐标。`x` 为解剖学右侧到左侧，`y` 为足侧到头侧，`z` 为背侧到前侧，范围均为 `[-1, 1]`。
- **状态**：`READY`、`EMPTY`、`UNSUPPORTED`、`UNAVAILABLE`。

```json
{
  "status": "READY",
  "modelKey": "human-neutral-v1",
  "coordinateSystem": "ANATOMICAL_NORMALIZED_V1",
  "lesions": [
    {
      "lesionId": "L1",
      "organ": "LUNG",
      "side": "LEFT",
      "positionLabel": "左肺上叶",
      "coordinates": { "x": 0.24, "y": 0.54, "z": 0.12 },
      "measurementText": "最大径约 7 mm",
      "description": "左肺上叶结节样高密度影",
      "doctorNote": "建议结合临床情况随访",
      "source": "DOCTOR_CONFIRMED",
      "status": "CONFIRMED"
    }
  ]
}
```

### GET /api/lab-result/list

- **用途**：患者端检验结果列表。
- **Token**：`patientToken`。
- **响应字段 `data`**：

```json
[
  {
    "resultId": 1,
    "type": "LAB",
    "itemName": "血常规",
    "resultSummary": "白细胞轻度升高",
    "abnormalFlags": "白细胞偏高",
    "doctorInterpretation": "提示可能存在感染或炎症反应",
    "aiInterpretation": "AI 辅助解释内容",
    "createdAt": "2026-06-23 11:30"
  }
]
```

### GET /api/lab-result/detail/{labId}

- **用途**：患者端检验结果详情。
- **Token**：`patientToken`。
- **路径参数**：`labId` — 检验结果 ID
- **响应字段 `data`**：

```json
{
  "resultId": 1,
  "labNo": "LAB202606230001",
  "itemName": "血常规",
  "sampleType": "静脉血",
  "resultSummary": "白细胞轻度升高",
  "abnormalFlags": "白细胞偏高",
  "doctorInterpretation": "提示可能存在感染或炎症反应",
  "aiInterpretation": "AI 辅助解释内容",
  "createdAt": "2026-06-23 11:30"
}
```

### GET /api/health-advice/latest

- **用途**：患者端生活方式建议页加载最新建议。
- **Token**：`patientToken`。
- **响应字段 `data`**：

```json
{
  "dietAdvice": "清淡饮食，避免高盐高脂。",
  "exerciseAdvice": "症状稳定后进行低强度有氧运动。",
  "lifestyleAdvice": "规律作息，避免熬夜。",
  "followUpReminder": "胸闷加重时及时复诊。",
  "modelUsed": false,
  "mockUsed": true
}
```

### POST /api/ai/health-advice/generate/stream

- **用途**：患者端流式生成健康建议。
- **Token**：`patientToken`。
- **请求字段**：

```json
{
  "focus": "饮食和运动建议"
}
```

- **响应字段**：SSE 事件；`final` 事件 `data` 字段同 `GET /api/health-advice/latest`。

### POST /api/ai/health-advice/generate

- **用途**：患者端同步生成健康建议。
- **Token**：`patientToken`。
- **请求字段**：

```json
{
  "focus": "饮食和运动建议"
}
```

- **响应字段 `data`**：同 `GET /api/health-advice/latest`。

### POST /api/ai/patient/companion/plan

- **用途**：患者端健康副驾。将近期就诊信息与患者当下感受整理为带依据、置信度和安全边界的今日行动计划。
- **Token**：`patientToken`。
- **请求字段**：

```json
{
  "feeling": "昨晚睡得不太好，下午有一点胸闷，休息后缓解。",
  "focus": "症状观察",
  "completedActionIds": ["medication"]
}
```

- **响应字段 `data`**：

```json
{
  "greeting": "我注意到你提到了不适，先把今天的状态照顾好。",
  "summary": "建议先观察变化，再决定是否需要提前联系医生。",
  "focus": "症状观察",
  "confidence": 82,
  "generatedAt": "2026-06-24T09:30:00Z",
  "actions": [
    {
      "id": "check-in",
      "title": "完成一次状态记录",
      "description": "用 30 秒记录症状强度和出现时间。",
      "duration": "30 秒",
      "type": "observe"
    }
  ],
  "signals": ["症状是否在休息后缓解"],
  "questions": ["这次不适从什么时候开始？"],
  "evidence": [
    { "label": "近期检查", "value": "胸部 CT 未见明显异常", "source": "检查结果 · 2026-06-23" }
  ],
  "safetyNote": "若出现持续胸痛、呼吸困难等情况，请立即前往急诊。",
  "modelUsed": true,
  "mockUsed": false
}
```

### GET /api/notifications

- **用途**：患者端通知列表与未读数。
- **Token**：`patientToken`。
- **响应字段 `data`**：

```json
{
  "unreadCount": 2,
  "items": [
    {
      "id": 1,
      "eventId": "NOTIFY-xxx",
      "messageType": "EXAM_RESULT_COMPLETED",
      "title": "检查结果已完成",
      "content": "胸部 CT 结果已完成",
      "read": false,
      "deliveryStatus": "DELIVERED",
      "createdAt": "2026-06-23 12:00"
    }
  ]
}
```

### POST /api/notifications/{id}/read

- **用途**：患者端标记通知已读。
- **Token**：`patientToken`。
- **路径参数**：`id` — 通知 ID
- **响应字段 `data`**：

```json
{
  "id": 1,
  "read": true,
  "unreadCount": 1
}
```

### 患者授权真实脱敏实训案例

患者授权接口使用当前患者 JWT。列表和详情只返回案例编号、通用脱敏标题、用途、范围、版本和脱敏预览，不返回患者身份、挂号号或原始附件位置。

| Method | Path | 说明 |
|---|---|---|
| GET | `/api/patient/training-consents` | 当前患者的待处理和历史申请 |
| GET | `/api/patient/training-consents/{id}` | 脱敏预览、条款版本、授权范围和有效期 |
| POST | `/api/patient/training-consents/{id}/decision` | `{ decision: "CONSENT" | "DECLINE", scopes: ["TEXT", "MEDIA", "AI_PROCESSING"] }`；TEXT 必选，MEDIA 和 AI_PROCESSING 分别可选，未勾选范围不得使用 |
| POST | `/api/patient/training-consents/{id}/withdraw` | 撤回当前仍有效的已同意授权，并立即下架案例 |

申请有效期为 7 天。拒绝、过期、撤回或病例内容版本变化后不能继续处理旧申请。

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
| 健康副驾 | `POST /api/ai/patient/companion/plan` |
| 通知 | `GET /api/notifications`、`POST /api/notifications/{id}/read`、`ws://localhost:8080/ws/notifications` |
| 教学案例授权 | `GET /api/patient/training-consents`、`GET /api/patient/training-consents/{id}`、`POST /api/patient/training-consents/{id}/decision`、`POST /api/patient/training-consents/{id}/withdraw` |

<!-- five-extension-patient:start -->
## ??????????????? Slot

> ???????????????????????? `doctor_schedule / doctor_schedule_slot` ??????????????????????????????????

### EXT-P1 GET /api/registration/schedules

- 用途：患者端预约挂号选择科室和日期后，查询该科室当日可预约医生、大排班和小时间段号源。
- Token：patientToken。
- 角色要求：患者。
- 请求字段：无。

```json
{}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| departmentId | number | 是 | 科室 ID |
| visitDate | string | 是 | 就诊日期，格式 `yyyy-MM-dd` |

- 响应字段 `data`：

```json
[
  {
    "scheduleId": 1,
    "doctorId": 2,
    "doctorName": "张医生",
    "departmentId": 1,
    "departmentName": "呼吸内科",
    "title": "副主任医师",
    "specialty": "呼吸系统疾病",
    "scheduleDate": "2026-06-24",
    "timeSlot": "08:00-12:00",
    "shiftType": "AM",
    "startTime": "08:00:00",
    "endTime": "12:00:00",
    "totalQuota": 30,
    "leftQuota": 28,
    "maxVisitCount": 30,
    "leftVisitCount": 28,
    "status": "OPEN",
    "slots": [
      {
        "slotId": 101,
        "timeSlot": "08:00:00-08:30:00",
        "slotStartTime": "08:00:00",
        "slotEndTime": "08:30:00",
        "maxVisitCount": 4,
        "leftVisitCount": 3,
        "enabled": true
      }
    ]
  }
]
```

- 前端处理说明：
  - 只展示接口返回的医生和小时间段，不要前端自行生成医生可约时间。
  - 只允许选择 `enabled=true` 且 `leftVisitCount>0` 的 slot。
  - 如果接口返回空数组，展示“该日期暂无可预约排班”。

### EXT-P2 GET /api/registration/queue-estimate

- 用途：患者端选择医生和小时间段后，查询当前排队人数和预计等待时间。
- Token：patientToken。
- 角色要求：患者。
- 请求字段：无。

```json
{}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|
| doctorId | number | 是 | 医生 ID |
| visitDate | string | 是 | 就诊日期，格式 `yyyy-MM-dd` |
| timeSlot | string | 是 | 小时间段，例如 `08:00:00-08:30:00` |

- 响应字段 `data`：

```json
{
  "doctorId": 2,
  "visitDate": "2026-06-24",
  "timeSlot": "08:00:00-08:30:00",
  "queueAheadCount": 2,
  "averageCallIntervalMinutes": 8,
  "estimatedWaitMinutes": 16,
  "estimatedStartTime": "2026-06-24T08:16:00"
}
```

- 前端处理说明：
  - 用于确认挂号页展示预计等待时间。
  - 如果返回 401，说明患者登录态过期，应引导重新登录。
  - 如果接口失败，不应阻塞医生和 slot 选择，但确认挂号前应再次调用或提示稍后重试。

### EXT-P3 POST /api/registration/create

- 用途：患者端确认挂号，绑定具体大排班 `scheduleId` 和小时间段 `slotId`，并在后端事务内扣减大排班和小号源余量。
- Token：patientToken。
- 角色要求：患者。
- 请求字段：

```json
{
  "departmentId": 1,
  "doctorId": 2,
  "scheduleId": 1,
  "slotId": 101,
  "visitDate": "2026-06-24",
  "timeSlot": "08:00:00-08:30:00",
  "symptomDescription": "咳嗽三天，伴轻微发热",
  "paymentMethod": "ONLINE"
}
```

- 路径参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- Query 参数：

| 参数 | 类型 | 必填 | 说明 |
|---|---|---|---|

- 响应字段 `data`：

```json
{
  "registrationId": 14,
  "registrationNo": "REG20260624101030123",
  "patientName": "王五",
  "departmentId": 1,
  "departmentName": "呼吸内科",
  "doctorId": 2,
  "doctorName": "张医生",
  "doctorTitle": "副主任医师",
  "scheduleId": 1,
  "slotId": 101,
  "visitDate": "2026-06-24",
  "timeSlot": "08:00:00-08:30:00",
  "symptomDescription": "咳嗽三天，伴轻微发热",
  "queueNo": "A001",
  "queueAheadCount": 0,
  "estimatedWaitMinutes": 0,
  "estimatedStartTime": "2026-06-24T08:00:00",
  "status": "PENDING",
  "statusLabel": "待就诊",
  "paymentMethod": "ONLINE",
  "paymentStatus": "PAID",
  "feeAmount": 20.00,
  "floor": "门诊楼 3 层",
  "room": "301 诊室",
  "createdAt": "2026-06-24T10:10:30"
}
```

- 前端处理说明：
  - 优先传 `slotId`；为了兼容旧页面，也保留 `scheduleId` 和 `timeSlot`。
  - 创建成功后跳转挂号详情页或展示挂号成功页。
  - 如果 slot 已满或排班停用，后端返回业务错误，前端应提示用户重新选择时间段。
<!-- five-extension-patient:end -->

