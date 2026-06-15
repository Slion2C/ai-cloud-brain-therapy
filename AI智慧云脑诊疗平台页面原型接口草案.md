# AI 智慧云脑诊疗平台页面原型接口草案

## 1. 文档说明

本文档用于页面原型设计阶段，作为 Figma 页面接口标注依据。当前接口为原型草案，不等同于最终 Swagger 文档，后续后端开发时可根据实际实体类、数据库字段和权限设计进一步调整。

## 2. 通用约定

### 2.1 接口前缀

建议接口统一使用以下前缀：

```text
/api
```

### 2.2 通用返回格式

```json
{
  "code": 200,
  "message": "success",
  "data": {}
}
```

### 2.3 通用异常码

| 状态码 | 含义 | 页面处理 |
|---|---|---|
| 200 | 请求成功 | 正常展示数据 |
| 400 | 请求参数错误 | 表单字段提示 |
| 401 | 未登录或 token 失效 | 跳转登录页 |
| 403 | 无权限 | 显示无权限提示 |
| 404 | 数据不存在 | 显示空状态 |
| 500 | 系统异常 | 显示错误提示，可重试 |
| 503 | AI 服务不可用 | 启用 Mock 降级或人工填写 |

### 2.4 通用页面状态

所有涉及接口请求的页面至少需要设计以下状态：

- 默认状态
- 加载中状态
- 请求成功状态
- 空数据状态
- 请求失败状态
- 无权限状态

涉及 AI 的页面还需要增加：

- AI 生成中
- AI 生成成功
- AI 生成失败
- Mock 降级结果
- 用户取消生成

## 3. 患者端接口草案

患者端仅设计 PC Web 页面，不单独设计移动端接口。患者认证支持账号、密码和验证码等方式，原型阶段重点体现账号密码登录与验证码校验入口。

### 3.1 患者注册页

页面路径：

```text
/patient/register
```

主要接口：

```text
POST /api/patient/register
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| username | string | 是 | 登录账号 |
| password | string | 是 | 登录密码 |
| name | string | 是 | 患者姓名 |
| phone | string | 是 | 手机号 |
| gender | string | 否 | 性别 |
| age | number | 否 | 年龄 |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| patientId | number | 患者 ID |
| username | string | 登录账号 |
| token | string | 登录令牌 |

页面状态：

- 注册中
- 注册成功
- 账号已存在
- 手机号格式错误
- 密码格式不符合要求

### 3.2 患者登录页

页面路径：

```text
/patient/login
```

主要接口：

```text
POST /api/patient/login
POST /api/auth/captcha/send
POST /api/auth/captcha/verify
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| username | string | 是 | 登录账号 |
| password | string | 是 | 登录密码 |
| captchaCode | string | 否 | 验证码，患者端可启用 |
| captchaToken | string | 否 | 验证码校验凭证 |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| token | string | JWT 登录令牌 |
| patientId | number | 患者 ID |
| name | string | 患者姓名 |
| role | string | 用户角色 |

页面状态：

- 登录中
- 登录成功
- 账号或密码错误
- 验证码错误或过期
- token 存储失败

### 3.3 患者首页

页面路径：

```text
/patient/home
```

主要接口：

```text
GET /api/patient/home/summary
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| patientId | number | 是 | 患者 ID |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| pendingRegistrationCount | number | 待就诊挂号数 |
| latestRegistration | object | 最近挂号信息 |
| latestMedicalRecord | object | 最近病历摘要 |
| latestPrescription | object | 最近处方摘要 |
| healthTrendSummary | object | 健康趋势摘要 |

页面状态：

- 首页加载中
- 无近期记录
- 有待就诊提醒
- 加载失败

### 3.4 智能分诊页

页面路径：

```text
/patient/triage
```

主要接口：

```text
POST /api/triage/consult
POST /api/ai/consult/chat
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| sessionId | string | 是 | AI 多轮问诊会话 ID |
| patientId | number | 是 | 患者 ID |
| symptomDescription | string | 是 | 症状描述 |
| duration | string | 是 | 症状持续时间 |
| age | number | 是 | 年龄 |
| gender | string | 是 | 性别 |
| pastHistory | string | 否 | 既往病史 |
| allergyHistory | string | 否 | 过敏史 |
| currentMedication | string | 否 | 当前用药 |
| fever | boolean | 否 | 是否发热 |
| temperature | number | 否 | 体温 |
| painLevel | number | 否 | 疼痛等级，建议 0-10 |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| sessionId | string | AI 多轮问诊会话 ID |
| triageId | number | 分诊记录 ID |
| recommendedDepartment | object | 推荐科室 |
| recommendedDoctorList | array | 推荐医生列表 |
| riskLevel | string | 风险等级 |
| reason | string | AI 分析依据 |
| suggestions | array | 注意事项 |
| mockUsed | boolean | 是否使用 Mock |

页面状态：

- 信息填写中
- AI 问诊中
- 多轮追问中
- AI 分诊成功
- AI 分诊失败
- Mock 降级
- 重新分诊

### 3.5 科室/医生推荐页

页面路径：

```text
/patient/triage/result
```

主要接口：

```text
GET /api/triage/result/{triageId}
GET /api/department/list
GET /api/doctor/list
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| triageId | number | 是 | 分诊记录 ID |
| departmentId | number | 否 | 科室 ID |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| recommendedDepartment | object | 推荐科室 |
| recommendedDoctorList | array | 推荐医生 |
| riskLevel | string | 风险等级 |
| reason | string | 推荐原因 |
| noticeList | array | 注意事项 |

页面状态：

- 推荐结果加载中
- 有推荐结果
- 无合适医生
- 患者手动改选医生

### 3.6 在线挂号页

页面路径：

```text
/patient/registration/create
```

主要接口：

```text
GET /api/department/list
GET /api/doctor/list
GET /api/registration/queue-estimate
POST /api/registration/create
```

说明：

- 挂号时间段由系统动态估算。
- 估算依据为医生从叫当前号到叫下一个号之间的平均耗时。
- 管理员不需要预设固定时间段规则。

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| patientId | number | 是 | 患者 ID |
| departmentId | number | 是 | 科室 ID |
| doctorId | number | 是 | 医生 ID |
| triageId | number | 否 | 分诊记录 ID |
| description | string | 是 | 病情描述 |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| registrationId | number | 挂号 ID |
| queueNumber | number | 排队号 |
| estimatedWaitTime | string | 预计等待时间 |
| estimatedStartTime | string | 动态估算开始就诊时间 |
| visitLocation | string | 就诊地点 |
| mapGuideUrl | string | 地图导航地址 |
| paymentDisplayOnly | boolean | 支付方式是否仅原型展示 |

页面状态：

- 科室加载中
- 医生加载中
- 队列估算中
- 挂号提交中
- 支付方式原型展示
- 挂号成功
- 挂号失败

### 3.7 挂号详情页

页面路径：

```text
/patient/registration/detail
```

主要接口：

```text
GET /api/registration/detail/{registrationId}
```

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| registrationId | number | 挂号 ID |
| departmentName | string | 科室名称 |
| doctorName | string | 医生姓名 |
| queueNumber | number | 排队号 |
| status | string | 挂号状态 |
| estimatedWaitTime | string | 预计等待时间 |
| floor | string | 楼层 |
| room | string | 诊室 |
| mapGuideUrl | string | 地图导航地址 |

页面状态：

- 详情加载中
- 待就诊
- 就诊中
- 已完成
- 已取消

### 3.8 我的挂号记录

页面路径：

```text
/patient/registration/list
```

主要接口：

```text
GET /api/registration/list
POST /api/registration/cancel
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| patientId | number | 是 | 患者 ID |
| status | string | 否 | 挂号状态 |
| page | number | 否 | 页码 |
| size | number | 否 | 每页数量 |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| records | array | 挂号记录列表 |
| total | number | 总数 |

页面状态：

- 列表加载中
- 空记录
- 取消挂号确认
- 取消成功
- 取消失败

### 3.9 我的电子病历

页面路径：

```text
/patient/medical-record/list
```

主要接口：

```text
GET /api/medical-record/list
GET /api/medical-record/detail/{recordId}
```

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| recordId | number | 病历 ID |
| chiefComplaint | string | 主诉 |
| presentIllness | string | 现病史 |
| pastHistory | string | 既往史 |
| physicalExam | string | 体格检查 |
| diagnosis | string | 初步诊断 |
| treatmentAdvice | string | 治疗意见 |
| doctorConfirmed | boolean | 医生是否确认 |
| aiGenerated | boolean | 是否 AI 生成 |

页面状态：

- 病历加载中
- 无病历
- 查看详情
- 医生未确认提示

### 3.10 我的处方记录

页面路径：

```text
/patient/prescription/list
```

主要接口：

```text
GET /api/prescription/list
GET /api/prescription/detail/{prescriptionId}
```

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| prescriptionId | number | 处方 ID |
| medicineList | array | 药品列表 |
| riskLevel | string | AI 审核风险等级 |
| checkResult | object | AI 审核结果 |
| createdAt | string | 开具时间 |

页面状态：

- 处方加载中
- 无处方
- 查看处方详情
- 查看 AI 审核结果

### 3.11 检查结果页

页面路径：

```text
/patient/exam-result/list
```

主要接口：

```text
GET /api/exam-result/list
GET /api/exam-result/detail/{examId}
POST /api/exam-result/mock-sync
```

说明：

- 检查结果采用模拟医院检查系统同步方式。
- 原型中不设计医生手工录入检查结果流程。

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| examId | number | 检查结果 ID |
| examName | string | 检查项目 |
| examTime | string | 检查时间 |
| resultSummary | string | 检查结果摘要 |
| abnormalFlag | boolean | 是否异常 |
| doctorInterpretation | string | 医生解读 |
| aiExplanation | string | AI 辅助解释 |
| syncSource | string | 同步来源，原型阶段为模拟同步 |

页面状态：

- 检查结果加载中
- 无检查结果
- 异常指标提示

### 3.12 生活与 Diet 推荐页

页面路径：

```text
/patient/health-advice
```

主要接口：

```text
GET /api/health-advice/latest
POST /api/ai/health-advice/generate
```

说明：

- 生活与 diet 推荐不保存历史记录。
- 页面只展示当前最近一次就诊或检查后的推荐内容。

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| dietAdvice | array | 饮食建议 |
| lifestyleAdvice | array | 生活建议 |
| exerciseAdvice | array | 运动建议 |
| medicationNotice | array | 用药注意事项 |
| followUpNotice | string | 复诊提醒 |
| mockUsed | boolean | 是否使用 Mock |

页面状态：

- 建议加载中
- AI 建议生成中
- 建议生成成功
- AI 失败，展示基础建议

### 3.13 个人中心与健康变化

页面路径：

```text
/patient/profile
```

主要接口：

```text
GET /api/patient/info
PUT /api/patient/info
GET /api/patient/health-trend
```

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| patientInfo | object | 患者基本信息 |
| allergyHistory | string | 过敏史 |
| pastHistory | string | 既往史 |
| currentMedication | string | 当前用药 |
| healthTrend | array | 健康趋势数据 |

页面状态：

- 个人信息加载中
- 编辑中
- 保存成功
- 保存失败
- 健康趋势为空

## 4. 医生端接口草案

医生端仅支持账号密码登录。医生账号由管理员创建，不开放医生自主注册，也不要求验证码登录。

### 4.1 医生登录页

页面路径：

```text
/doctor/login
```

主要接口：

```text
POST /api/doctor/login
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| username | string | 是 | 医生账号 |
| password | string | 是 | 登录密码 |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| token | string | JWT 登录令牌 |
| doctorId | number | 医生 ID |
| name | string | 医生姓名 |
| departmentName | string | 所属科室 |
| role | string | 用户角色 |

页面状态：

- 登录中
- 登录成功
- 账号或密码错误

### 4.2 医生工作台首页

页面路径：

```text
/doctor/workbench
```

主要接口：

```text
GET /api/doctor/workbench
GET /api/doctor/today-statistics
```

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| waitingCount | number | 今日待诊人数 |
| completedCount | number | 已完成就诊人数 |
| highRiskCount | number | 高风险提醒数量 |
| recentPatients | array | 最近患者 |
| pendingPrescriptionCheck | number | 待处理处方审核数量 |
| notifications | array | 系统通知 |

页面状态：

- 工作台加载中
- 无待诊患者
- 有高风险提醒
- 加载失败

### 4.3 今日挂号患者列表

页面路径：

```text
/doctor/registration/today
```

主要接口：

```text
GET /api/registration/doctor/list
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| doctorId | number | 是 | 医生 ID |
| status | string | 否 | 就诊状态 |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| registrationId | number | 挂号 ID |
| patientId | number | 患者 ID |
| patientName | string | 患者姓名 |
| gender | string | 性别 |
| age | number | 年龄 |
| chiefComplaint | string | 主诉摘要 |
| riskLevel | string | 分诊风险等级 |
| status | string | 就诊状态 |

页面状态：

- 患者列表加载中
- 无患者
- 高风险患者标记
- 开始问诊

### 4.4 患者详情页

页面路径：

```text
/doctor/patient/detail
```

主要接口：

```text
GET /api/patient/info
GET /api/registration/detail/{registrationId}
GET /api/medical-record/list
GET /api/prescription/list
GET /api/triage/result/{triageId}
```

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| patientInfo | object | 患者基本信息 |
| registrationInfo | object | 挂号信息 |
| triageResult | object | 分诊结果 |
| medicalRecordList | array | 历史病历 |
| prescriptionList | array | 历史处方 |
| aiRiskNotice | array | AI 风险提醒 |

页面状态：

- 详情加载中
- 数据缺失
- 高风险提醒
- 进入问诊

### 4.5 问诊记录录入页

页面路径：

```text
/doctor/consultation/edit
```

主要接口：

```text
POST /api/consultation/save
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| registrationId | number | 是 | 挂号 ID |
| patientId | number | 是 | 患者 ID |
| doctorId | number | 是 | 医生 ID |
| chiefComplaint | string | 是 | 主诉 |
| presentIllness | string | 否 | 现病史 |
| pastHistory | string | 否 | 既往史 |
| physicalExam | string | 否 | 体格检查 |
| initialDiagnosis | string | 否 | 初步诊断 |
| note | string | 否 | 问诊备注 |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| consultationId | number | 问诊记录 ID |
| generateRecordTaskId | string | AI 病历生成任务 ID |

页面状态：

- 编辑中
- 保存中
- 保存成功并触发 AI 病历生成
- 保存失败，保留表单内容

### 4.6 AI 病历生成页

页面路径：

```text
/doctor/medical-record/generate
```

主要接口：

```text
POST /api/medical-record/generate
POST /api/medical-record/save
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| consultationId | number | 是 | 问诊记录 ID |
| patientId | number | 是 | 患者 ID |
| doctorId | number | 是 | 医生 ID |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| recordDraftId | number | 病历草稿 ID |
| chiefComplaint | string | 主诉 |
| presentIllness | string | 现病史 |
| pastHistory | string | 既往史 |
| physicalExam | string | 体格检查 |
| diagnosis | string | 初步诊断 |
| treatmentAdvice | string | 治疗意见 |
| mockUsed | boolean | 是否使用 Mock |

页面状态：

- AI 生成中
- 生成成功
- 医生编辑中
- 医生确认保存
- AI 失败，允许人工填写
- Mock 降级

### 4.7 处方开具页

页面路径：

```text
/doctor/prescription/create
```

主要接口：

```text
GET /api/medicine/list
POST /api/prescription/check
POST /api/prescription/create
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| patientId | number | 是 | 患者 ID |
| doctorId | number | 是 | 医生 ID |
| recordId | number | 是 | 病历 ID |
| medicineList | array | 是 | 药品明细 |
| note | string | 否 | 医生备注 |

药品明细字段：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| medicineId | number | 是 | 药品 ID |
| medicineName | string | 是 | 药品名称 |
| specification | string | 是 | 规格 |
| dosage | string | 是 | 用量 |
| frequency | string | 是 | 频次 |
| usageMethod | string | 是 | 用法 |
| quantity | number | 是 | 数量 |
| notice | string | 否 | 注意事项 |

页面状态：

- 药品加载中
- 处方编辑中
- 提交处方
- AI 审核中
- 审核通过
- 审核风险提示

### 4.8 AI 处方审核结果页

页面路径：

```text
/doctor/prescription/check-result
```

主要接口：

```text
POST /api/prescription/check
POST /api/prescription/confirm
```

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| checkId | number | 审核记录 ID |
| riskLevel | string | 风险等级 |
| interactionWarnings | array | 药物相互作用 |
| contraindicationWarnings | array | 禁忌提醒 |
| medicationAdvice | array | 用药建议 |
| modificationAdvice | array | 修改建议 |
| allowSubmit | boolean | 是否允许提交 |
| mockUsed | boolean | 是否使用 Mock |

页面状态：

- 审核中
- 低风险，可确认提交
- 中风险，建议谨慎确认
- 高风险，建议返回修改
- AI 审核失败

### 4.9 历史病历查看页

页面路径：

```text
/doctor/medical-record/history
```

主要接口：

```text
GET /api/medical-record/list
GET /api/medical-record/detail/{recordId}
```

页面状态：

- 病历加载中
- 无历史病历
- 查看详情
- 数据加载失败

### 4.10 实习生/规培生评估页

说明：

- 实习生/规培生评估暂不作为第一版正式模块。
- 原型阶段可不绘制该页面；如时间充足，可作为拓展页面或预留入口。

页面路径：

```text
/doctor/intern/evaluation
```

主要接口：

```text
GET /api/intern/list
GET /api/intern/detail/{internId}
POST /api/intern/evaluate
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| internId | number | 是 | 实习生/规培生 ID |
| doctorId | number | 是 | 评价医生 ID |
| score | number | 是 | 评分 |
| comment | string | 否 | 评语 |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| internId | number | 实习生 ID |
| name | string | 姓名 |
| departmentName | string | 所属科室 |
| caseCount | number | 参与病例数 |
| evaluationStatus | string | 评价状态 |

页面状态：

- 名单加载中
- 待评价
- 已评价
- 提交评价成功

## 5. 管理端接口草案

管理端仅支持账号密码登录。管理员账号由系统初始化或后台维护，不开放前台注册，也不要求验证码登录。

### 5.1 管理员登录页

页面路径：

```text
/admin/login
```

主要接口：

```text
POST /api/admin/login
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| username | string | 是 | 管理员账号 |
| password | string | 是 | 登录密码 |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| token | string | JWT 登录令牌 |
| adminId | number | 管理员 ID |
| name | string | 管理员姓名 |
| role | string | 角色 |

页面状态：

- 登录中
- 登录成功
- 账号或密码错误

### 5.2 用户管理页

页面路径：

```text
/admin/user
```

主要接口：

```text
GET /api/admin/user/list
POST /api/admin/user/create
PUT /api/admin/user/update
PUT /api/admin/user/status
```

请求参数：

| 字段 | 类型 | 必填 | 说明 |
|---|---|---|---|
| keyword | string | 否 | 搜索关键词 |
| role | string | 否 | 角色筛选 |
| status | string | 否 | 状态筛选 |
| page | number | 否 | 页码 |
| size | number | 否 | 每页数量 |

返回字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| records | array | 用户列表 |
| total | number | 总数 |

页面状态：

- 用户列表加载中
- 无用户
- 新增用户
- 编辑用户
- 禁用/启用用户

### 5.3 医生管理页

页面路径：

```text
/admin/doctor
```

主要接口：

```text
GET /api/admin/doctor/list
POST /api/admin/doctor/create
PUT /api/admin/doctor/update
PUT /api/admin/doctor/status
```

字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| doctorId | number | 医生 ID |
| name | string | 医生姓名 |
| departmentId | number | 科室 ID |
| title | string | 职称 |
| specialty | string | 擅长方向 |
| status | string | 状态 |

页面状态：

- 医生列表加载中
- 新增医生
- 编辑医生
- 停用医生

### 5.4 科室管理页

页面路径：

```text
/admin/department
```

主要接口：

```text
GET /api/admin/department/list
POST /api/admin/department/create
PUT /api/admin/department/update
PUT /api/admin/department/status
```

字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| departmentId | number | 科室 ID |
| departmentName | string | 科室名称 |
| parentId | number | 上级科室 ID |
| description | string | 科室介绍 |
| status | string | 状态 |

页面状态：

- 科室列表加载中
- 新增科室
- 编辑科室
- 禁用科室

### 5.5 排班管理页

页面路径：

```text
/admin/schedule
```

主要接口：

```text
GET /api/admin/schedule/list
POST /api/admin/schedule/create
PUT /api/admin/schedule/update
DELETE /api/admin/schedule/delete
```

字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| scheduleId | number | 排班 ID |
| doctorId | number | 医生 ID |
| departmentId | number | 科室 ID |
| workDate | string | 出诊日期 |
| timeRange | string | 出诊时间段 |
| maxPatientCount | number | 最大接诊数 |
| status | string | 排班状态 |

页面状态：

- 排班列表加载中
- 新增排班
- 编辑排班
- 删除确认

### 5.6 药品管理页

页面路径：

```text
/admin/medicine
```

主要接口：

```text
GET /api/admin/medicine/list
POST /api/admin/medicine/create
PUT /api/admin/medicine/update
PUT /api/admin/medicine/status
```

字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| medicineId | number | 药品 ID |
| medicineName | string | 药品名称 |
| specification | string | 规格 |
| usageMethod | string | 用法 |
| contraindication | string | 禁忌 |
| notice | string | 注意事项 |
| stockStatus | string | 库存状态 |

页面状态：

- 药品列表加载中
- 新增药品
- 编辑药品
- 停用药品

### 5.7 知识库管理页

页面路径：

```text
/admin/rag
```

主要接口：

```text
POST /api/admin/rag/document/upload
GET /api/admin/rag/document/list
POST /api/admin/rag/document/vectorize
DELETE /api/admin/rag/document/delete
```

字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| documentId | number | 文档 ID |
| fileName | string | 文件名 |
| category | string | 分类 |
| chunkStatus | string | 分片状态 |
| vectorStatus | string | 向量化状态 |
| enabled | boolean | 是否启用 |

页面状态：

- 文档上传中
- 上传成功
- 分片处理中
- 向量化处理中
- 启用/禁用
- 删除确认

### 5.8 AI 调用日志页

页面路径：

```text
/admin/ai-log
```

主要接口：

```text
GET /api/admin/ai-log/list
GET /api/admin/ai-log/detail/{logId}
```

字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| logId | number | 日志 ID |
| moduleName | string | 调用模块 |
| userRole | string | 用户角色 |
| requestSummary | string | 请求摘要 |
| responseStatus | string | 响应状态 |
| durationMs | number | 耗时 |
| mockUsed | boolean | 是否使用 Mock |
| errorMessage | string | 错误信息 |
| createdAt | string | 调用时间 |

页面状态：

- 日志加载中
- 无日志
- 查看详情
- 失败日志筛选

### 5.9 系统配置页

页面路径：

```text
/admin/system-config
```

主要接口：

```text
GET /api/admin/config
PUT /api/admin/config/update
```

字段：

| 字段 | 类型 | 说明 |
|---|---|---|
| aiEnabled | boolean | AI 服务是否启用 |
| mockEnabled | boolean | Mock 模式是否启用 |
| modelProvider | string | 模型服务提供方 |
| modelEndpoint | string | 模型服务地址 |
| timeoutSeconds | number | 超时时间 |
| retryCount | number | 重试次数 |
| highRiskThreshold | number | 高风险阈值 |
| systemNotice | string | 系统公告 |

页面状态：

- 配置加载中
- 编辑配置
- 保存成功
- 保存失败

## 6. AI 与 Mock 接口说明

### 6.1 Mock 使用原则

Mock 用于在真实 AI 服务不可用时保证页面流程可演示。页面原型中建议明确体现：

- AI 正常返回
- AI 超时
- AI 不可用
- 使用 Mock 结果继续流程

### 6.2 AI 分诊 Mock 返回示例

```json
{
  "recommendedDepartment": {
    "departmentId": 1,
    "departmentName": "心内科"
  },
  "recommendedDoctorList": [
    {
      "doctorId": 101,
      "doctorName": "张医生",
      "title": "主任医师"
    }
  ],
  "riskLevel": "中风险",
  "reason": "患者描述胸闷气短，建议优先选择心内科就诊。",
  "suggestions": [
    "如出现持续胸痛或呼吸困难，请及时就医。",
    "挂号时建议选择心内科。"
  ],
  "mockUsed": true
}
```

### 6.3 AI 病历生成 Mock 返回示例

```json
{
  "chiefComplaint": "胸闷气短 2 天",
  "presentIllness": "患者近 2 天出现胸闷、气短症状，活动后加重。",
  "pastHistory": "既往体健，否认重大疾病史。",
  "physicalExam": "一般情况可，生命体征平稳。",
  "diagnosis": "胸闷待查",
  "treatmentAdvice": "建议完善心电图、血常规等检查。",
  "mockUsed": true
}
```

### 6.4 AI 处方审核 Mock 返回示例

```json
{
  "riskLevel": "低风险",
  "interactionWarnings": [],
  "contraindicationWarnings": [],
  "medicationAdvice": [
    "建议饭后服用。",
    "注意观察不良反应。"
  ],
  "modificationAdvice": [],
  "allowSubmit": true,
  "mockUsed": true
}
```

## 7. 原型标注建议

每个 Figma 页面旁边建议增加接口标注区域，统一使用以下格式：

```text
页面名称：
页面路径：
主要接口：
请求参数：
返回字段：
页面状态：
异常处理：
备注：
```

示例：

```text
页面名称：智能分诊页
页面路径：/patient/triage
主要接口：POST /api/triage/consult
请求参数：symptomDescription、duration、pastHistory、allergyHistory、currentMedication、painLevel
返回字段：recommendedDepartment、recommendedDoctorList、riskLevel、reason、suggestions
页面状态：填写中、AI 生成中、生成成功、生成失败、Mock 降级
异常处理：AI 超时后显示提示，并允许使用 Mock 结果继续流程
备注：疼痛等级需要提供明确解释，避免用户误填
```

## 8. 已确认接口决策

| 序号 | 问题 | 决策 |
|---|---|---|
| 1 | 移动端是否需要单独接口或只复用 PC Web 接口 | 只做 PC Web，不单独设计移动端接口 |
| 2 | 患者端、医生端、管理端是否使用同一个认证体系 | 患者端支持账号、密码、验证码等；医生端和管理端仅使用密码登录 |
| 3 | AI 问诊是否需要支持多轮会话 ID | 需要，AI 问诊接口必须携带 `sessionId` |
| 4 | 挂号时间段是否完全由系统动态估算 | 动态估算，依据医生从叫当前号到叫下一个号之间的耗时 |
| 5 | 支付方式是否需要真实支付接口 | 暂时只做原型展示，不接真实支付接口 |
| 6 | 检查结果来源 | 模拟医院检查系统同步，不设计医生手工录入流程 |
| 7 | 生活与 diet 推荐是否保存历史记录 | 不保存历史记录，仅展示当前推荐 |
| 8 | 实习生/规培生评估是否作为第一版正式模块 | 暂不进入第一版正式模块 |

## 9. 后续仍需确认事项

1. 患者验证码使用短信验证码、图形验证码，还是两者都展示。
2. AI 多轮问诊会话是否需要支持主动结束、重新开启和历史会话查看。
3. 动态叫号估算是否需要展示“预计等待人数”和“预计等待时间”的计算说明。
4. 检查结果模拟同步的数据是否需要按检查类型分类，例如血常规、影像检查、心电图。
5. 生活与 diet 推荐是否只展示在患者端，还是医生端也能查看。
