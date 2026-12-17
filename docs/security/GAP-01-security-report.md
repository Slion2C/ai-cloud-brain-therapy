# GAP-01 安全专项实施与验证记录（Issue #2）

- **日期**：2026-12-18
- **分支**：`fix/gap-01-security`
- **对应 Issue**：GitHub #2（`[Gap][GAP-01][P0][安全] 接口加密、MD5 完整性校验与越权/暴力破解/Web 安全专项验证`）
- **范围**：登录暴力破解防护、账号枚举修复、越权回归测试、接口 AES-GCM 加密、MD5 数据完整性校验、Web 安全测试与配置加固。

## 1. 现状与风险清单

| 编号 | 风险/缺口 | 严重度 | 处理状态 |
|---|---|---|---|
| R-01 | 患者/医生/管理员密码登录无失败次数限制，可被暴力破解 | 高 | 已修复：`LoginAttemptService`，5 次失败 / 10 分钟窗口锁定 10 分钟，按 scope+账号+客户端 IP 隔离，成功后清零 |
| R-02 | 登录错误提示区分“账号不存在/未设置密码/账号不可用/密码错误”，可枚举账号 | 中 | 已修复：患者密码登录、医生登录、管理员登录统一返回“账号或密码错误” |
| R-03 | 无接口级加密实现；`AesCryptoService` 在多个服务重复且未被业务调用 | 中 | 已补：公共 `ApiCryptoService`（AES-256-GCM，随机 IV，密钥由环境变量派生）+ `EncryptedApiFilter` 对敏感认证接口报文加密/解密 |
| R-04 | 无 MD5 完整性校验 | 中 | 已补：`DataIntegrityService`（MD5，仅用于完整性校验）；加密响应通过 `X-Content-MD5` 返回明文摘要供客户端校验 |
| R-05 | 公共接口资源归属依赖手工检查，缺少回归用例 | 中 | 已补回归：挂号详情/签到、病历患者端详情、医生端详情越权测试 |
| R-06 | Gateway 默认公开路径包含 `/actuator/**`，auth-service 同样全放行 | 低 | 已收紧为仅 `/actuator/health` 与 `/actuator/health/**` |
| R-07 | 登录/注册参数校验与恶意输入反射无专项测试 | 低 | 已补 MockMvc 校验测试（缺失字段、畸形 JSON、SQLi/XSS 载荷不反射） |
| R-08 | 患者手机号验证码登录 / 医生学生注册已有局部限流与验证码 | — | 保留；未改动既有机制 |

> 约束确认：MD5 仅用于非凭证数据的完整性校验，不用于密码、Token 或加密；密码仍为 BCrypt，Token 为 HMAC/JWT，敏感报文为 AES-GCM。

## 2. 代码改动

### 后端公共库（common-service-lib）
- `backend/common-service-lib/src/main/java/com/cloudbrain/common/security/ApiCryptoService.java`
  - AES-256-GCM，wire format = Base64(12 字节 IV || ciphertext || 16 字节 tag)，随机 IV，密钥 = SHA-256(secret)。
- `backend/common-service-lib/src/main/java/com/cloudbrain/common/security/DataIntegrityService.java`
  - MD5（`md5Hex` / `verifyMd5`），常量时间比较摘要，仅用于完整性校验。

### 认证服务（auth-service）
- `backend/auth-service/src/main/java/com/cloudbrain/auth/service/LoginAttemptService.java`
  - 登录失败限流/锁定（5 次失败/10 分钟窗口/10 分钟锁定，内存实现，支持注入 Clock 测试）。
- `backend/auth-service/src/main/java/com/cloudbrain/auth/service/ClientIpResolver.java`
  - 从 `X-Forwarded-For` 最后一跳/remoteAddr 解析可信客户端 IP。
- `backend/auth-service/src/main/java/com/cloudbrain/patient/service/PatientAuthService.java`
  - 登录接入限流；密码登录统一“账号或密码错误”，不再区分不存在/未设置密码/禁用/密码错误。
- `backend/auth-service/src/main/java/com/cloudbrain/doctor/service/DoctorAuthService.java`
  - 登录接入限流；统一“账号或密码错误”。
- `backend/auth-service/src/main/java/com/cloudbrain/admin/service/AdminAuthService.java`
  - 登录接入限流；统一“账号或密码错误”。
- `backend/auth-service/src/main/java/com/cloudbrain/patient/controller/PatientAuthController.java`
- `backend/auth-service/src/main/java/com/cloudbrain/doctor/controller/DoctorController.java`
- `backend/auth-service/src/main/java/com/cloudbrain/admin/controller/AdminAuthController.java`
  - 登录入口传入客户端 IP。
- `backend/auth-service/src/main/java/com/cloudbrain/config/EncryptedApiFilter.java`
  - 可选 AES-GCM 接口加密过滤器；支持 `X-Api-Encrypted: AES-GCM`，加密范围：`/api/patient/login`、`/api/patient/register`、`/api/doctor/login`、`/api/admin/login`、`/api/patient/info`、`/api/patient/account-security`、`/api/patient/account-credentials`；无该头时保持明文兼容。
- `backend/auth-service/src/main/java/com/cloudbrain/config/AuthProperties.java`、`application.yml`、`backend/config-repo/auth-service.yml`、`deploy/.env.example`
  - 新增 `API_ENCRYPTION_SECRET` 配置。
- `backend/auth-service/src/main/java/com/cloudbrain/config/AuthSecurityConfig.java`
  - `/actuator/**` 收窄为 `/actuator/health`、`/actuator/health/**`。

### Gateway
- `backend/gateway-service/src/main/java/com/cloudbrain/gateway/config/GatewayAuthProperties.java`
- `backend/config-repo/gateway-service.yml`
  - 默认公开路径收窄为健康检查路径。

### 前端/验证脚本
- `scripts/security/api-encryption-smoke.mjs`
  - 与 Java 端兼容的 AES-GCM 加密请求/解密响应验证脚本，并校验 `X-Content-MD5`；支持 `--self-test`。

## 3. 测试用例与结果

| 编号 | 场景 | 测试文件 | 结果 |
|---|---|---|---|
| TC-01 | MD5 标准向量、篡改检测、空值 | `common-service-lib/.../DataIntegrityServiceTest` | 通过（3） |
| TC-02 | AES-GCM 加解密、随机 IV、篡改/错误密钥拒绝 | `common-service-lib/.../ApiCryptoServiceTest` | 通过（4） |
| TC-03 | 5 次失败锁定、锁定过期解锁、成功清零、账号/IP 隔离、窗口过期 | `auth-service/.../LoginAttemptServiceTest` | 通过（4） |
| TC-04 | 患者/医生/管理员登录统一错误提示与锁定 | `auth-service/.../LoginSecurityHardeningTest` | 通过（5） |
| TC-05 | 加密请求解密、加密响应、MD5 校验、篡改/非法算法拒绝、明文兼容 | `auth-service/.../EncryptedApiFilterTest` | 通过（5） |
| TC-06 | 登录参数缺失、畸形 JSON、SQLi/XSS 载荷不反射 | `auth-service/.../PatientLoginWebSecurityTest` | 通过（4） |
| TC-07 | 登录/登出/隐私同意等既有患者认证回归 | `PatientAuthServiceTest`、`PatientAuthControllerTest`、`PatientPhoneOnboardingIntegrationTest` 等 | 通过 |
| TC-08 | 挂号详情/签到跨患者访问返回 403 | `registration-service/.../RegistrationServiceTest` | 通过（5） |
| TC-09 | 患者跨患者访问病历 403；医生跨医生访问病历 403；缺失病历 404 | `outpatient-service/.../MedicalRecordServiceSecurityTest` | 通过（5） |
| TC-10 | Gateway 伪造签名/过期 token 401、角色越权 403、学生白名单、公开路径校验 | `gateway-service/.../GatewayJwtAuthenticationFilterTest` | 通过（94） |
| TC-11 | Node 端 AES-GCM 加解密与篡改拒绝自检 | `node scripts/security/api-encryption-smoke.mjs --self-test` | 通过 |

### 实际执行命令与结果

> 说明：当前环境自带 JDK 25，项目目标为 Java 17；本机临时使用 Maven 3.9.9，并通过 `-Djacoco.skip=true`（JaCoCo 0.8.12 不兼容 JDK 25）与 `-Dnet.bytebuddy.experimental=true`（Mockito/ByteBuddy 兼容 JDK 25）运行测试。CI 的 JDK 17 环境请使用标准命令。

```bash
# common-service-lib
mvn -pl common-service-lib -Dtest=ApiCryptoServiceTest,DataIntegrityServiceTest test
# 结果：Tests run: 7, Failures: 0, Errors: 0

# auth-service（全量）
mvn -pl auth-service -am test
# 结果：Tests run: 149, Failures: 0, Errors: 0

# gateway-service（全量）
mvn -pl gateway-service -am test
# 结果：Tests run: 94, Failures: 0, Errors: 0

# registration-service 定向
mvn -pl registration-service -am -Dtest=RegistrationServiceTest test
# 结果：Tests run: 5, Failures: 0, Errors: 0

# outpatient-service 定向
mvn -pl outpatient-service -am -Dtest=MedicalRecordServiceSecurityTest test
# 结果：Tests run: 5, Failures: 0, Errors: 0

# 前端/脚本自检
node scripts/security/api-encryption-smoke.mjs --self-test
```

## 4. 接口加密使用说明（联调/攻防验证）

启用环境变量（auth-service 与验证脚本使用相同值）：

```bash
API_ENCRYPTION_SECRET=<32+字节随机密钥>
```

加密请求：

```
POST /api/patient/login
Content-Type: text/plain;charset=UTF-8
X-Api-Encrypted: AES-GCM

<Base64(IV||ciphertext||tag)>
```

加密响应同样带 `X-Api-Encrypted: AES-GCM`、`X-Content-MD5: <明文响应 MD5>`，响应体为加密后的 Base64 文本。前端现有明文请求在未发送 `X-Api-Encrypted` 时不受影响；生产部署仍需网关/入口 HTTPS。

## 5. 攻击/验证记录（本地可复现）

1. **暴力破解**：对同一账号+IP 连续 5 次错误密码后，第 6 次返回 429“登录失败次数过多，请稍后再试”；等待锁定窗口后可重新尝试。
2. **账号枚举**：不存在账号、错误密码、未设置密码账号、禁用账号在密码登录时均返回相同 400 文案“账号或密码错误”。
3. **水平越权**：患者 A 使用自己的 JWT 请求患者 B 的挂号/病历详情，返回 403；医生 A 请求医生 B 的病历返回 403。
4. **垂直越权**：患者/学生 token 访问医生/管理/教师接口由 Gateway 返回 403；伪造签名、过期 token 返回 401（Gateway 测试覆盖）。
5. **接口加密**：使用 `api-encryption-smoke.mjs` 发送加密登录请求，响应可解密并通过 `X-Content-MD5` 校验；篡改密文返回 400“请求报文解密失败”；不支持的算法返回 400。
6. **输入安全**：登录接口对缺失字段/畸形 JSON 返回 400；SQL 注入/XSS 载荷被当作普通字符串处理，响应不回显载荷。

## 6. 已知限制与后续

- 登录锁定为单实例内存实现；多副本部署时的改造见第 7 节「可行性修改 F-01」。
- 接口加密为客户端可选协议，尚未默认强制；现行前端未发送 `X-Api-Encrypted`，保持兼容。后续可在网关/前端接入或生产 Nginx 强制 HTTPS。
- MD5 仅用于完整性演示与校验，不可用于安全认证；正式安全场景应使用 SHA-256/HMAC。
- 本次未对所有业务 Controller 做穷举式越权测试，重点覆盖登录、挂号、病历模块；其余模块建议在后续安全迭代中按同一用例模板补测。

## 7. 可行性修改（后续可选，当前不实施）

### F-01 多副本部署时将登录限流迁移到 Redis

- **现状**：`deploy/docker-compose.yml` 中 `auth-service` 仅 1 个容器实例，`LoginAttemptService` 使用内存 `ConcurrentHashMap` 记录失败计数和锁定时间；`auth-service/pom.xml` 未引入 Redis 依赖。
- **为什么需要修改**：多副本部署时网关将请求分发到不同 `auth-service` 实例，各实例内存不共享：同一账号在同一 IP 连续失败 5 次可能被分散到多个实例，导致永远无法触发锁定；锁也只在单个实例生效。
- **建议方案**：
  1. `auth-service` 引入 `spring-boot-starter-data-redis`，配置沿用现有 Redis 地址/密码环境变量。
  2. 保留 `LoginAttemptService` 对外接口，新增 Redis 实现：失败 key `login:fail:{scope}:{username}:{ip}` 使用 `INCR + EXPIRE 600s`；达到 5 次写 `login:lock:{scope}:{username}:{ip}` 设置 600s TTL；`checkAllowed` 先查锁；`recordSuccess` 删除 fail/lock。
  3. 明确 Redis 故障降级策略（建议记录告警并按风险选择 fail-closed 或限制性放行），补充 Redis 不可用/过期/并发测试。
- **涉及范围**：`backend/auth-service/pom.xml`、`LoginAttemptService`（接口与 Redis 实现）、`config-repo/auth-service.yml`、`deploy/.env.example`、相关测试；不改变登录接口与客户端。
- **触发条件**：`auth-service` 实际采用多副本部署或网关多实例负载均衡时。
- **评估结论**：可行，预估 0.5–1 人日；当前单实例演示/实训部署不实施，作为最后一项后续待办保留。
