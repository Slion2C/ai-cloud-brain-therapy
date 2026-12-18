# 敏感信息脱敏复核与加固记录

- **日期**：2026-12-18
- **分支**：`fix/gap-01-security`
- **范围**：API 响应、业务错误提示、SSE 错误事件、服务日志、AI 提示词、AI 调用日志、前端错误提示与 Mock 日志。

## 1. 复核结论与修复

### 后端
- 新增公共脱敏工具 `com.cloudbrain.common.security.SensitiveDataRedactor`，统一处理：手机号、座机、身份证号、邮箱、Bearer/JWT 令牌、`password/token/apiKey/authorization` 等凭据赋值、带标签的姓名/病历号/证件号/地址。
- 新增 `maskPhone`，医生端检查/检验订单详情与检查档案、检验工作流中的患者电话统一返回掩码格式（如 `138****8000`）。
- 各业务服务 `GlobalExceptionHandler`、控制器自定义异常处理和 SSE 错误事件统一经过 `SensitiveDataRedactor.redact`，包括 `ExamAiInternalController`、`PrescriptionController` 流式审核错误。
- AI 提示词入口 `PromptRedactor` 复用公共脱敏能力，并保留对显式传入的患者姓名、手机号、账号等值的二次脱敏与分隔符容错。
- 修复日志/错误信息泄漏：
  - `HealthAdviceAiResponseParser` 不再记录模型原始正文；
  - `InternalPrescriptionGenerateService`、`SpeakerAttributionService` 不再记录解析异常全文；
  - AI Provider / 工具调用 / 管理智能助手错误，以及检查、检验、通知、附件存储、MinIO、Copilot、RAG 向量同步等失败信息统一脱敏；
  - 异常日志不记录原始异常堆栈，仅记录异常类型与脱敏后的消息。
- AI 调用日志继续保持仅保存脱敏摘要，不保存提示词原文、模型原文和患者病历原文。

### 前端
- `@cloud-brain/http-core` 新增 `redactSensitiveText` 与 `sanitizeErrorMessage`，并导出。
- 管理端、医生端、患者端、落地页 API 客户端对后端错误消息统一脱敏；WebSocket 通知 `ERROR` 帧与各端 Mock 错误/响应日志不再输出完整响应或患者数据，日志路径移除查询参数。

## 2. 新增/扩展测试
- 后端：`SensitiveDataRedactorTest`、`GlobalExceptionHandlerTest`、`PromptPrivacyTest`、`DoctorOrderPhoneMaskingTest`、`outpatient SseStreamServiceTest`。
- 前端：`packages/http-core/src/__tests__/http-core.test.ts` 增加脱敏与错误消息清洗测试。

## 3. 验证结果

| 检查项 | 结果 |
|---|---|
| 后端全量 `mvn -B test -Djacoco.skip=true -Dnet.bytebuddy.experimental=true` | `BUILD SUCCESS`，13 个模块，1132 项测试通过，0 失败/错误 |
| 后端定向测试（脱敏、异常处理、提示词隐私、订单电话、SSE） | 通过 |
| 前端类型检查（`@cloud-brain/http-core`、`doctor-workstation`、`admin-management`、`landing-page`、`ai-cloud-brain-therapy`） | 全部 exit 0 |
| 前端测试（`http-core` 9 / `doctor-workstation` 347 / `admin-management` 158 / `landing-page` 38 / `ai-cloud-brain-therapy` 277） | 全部通过 |
| 前端 4 应用构建（医生端、管理端、落地页、患者端） | 全部成功 |

> 说明：前端全量测试并行执行时曾因本机 CPU 争用出现个别超时；按 workspace 单独重跑后全部通过。`backend/business-service` 为历史遗留模块，不在 `backend/pom.xml` 的默认 reactor 中，未纳入本次全量后端构建。
