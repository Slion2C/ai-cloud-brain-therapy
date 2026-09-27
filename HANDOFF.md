交接日期：**2026-09-26，Asia/Shanghai**。以下运行状态以本轮最后一次验证为准，接手时应先复查。

**1. 工作目录与约束**

当前实际开发目录：

```text
C:\Users\Administrator\Documents\ChatGPT\ai云脑\remote-source-20260925\project
```

工作区还有其他项目副本，避免修改错目录。

- 本轮只更新本地环境，没有部署远程服务器。
- 不修改远程 `/root/cloudbrain-lesion`。
- 保持真实接口和数据库，`VITE_USE_MOCK=false`。
- 不删除、重新生成或覆盖现有业务数据。
- 未明确授权时，不执行 Docker 恢复出厂、删除数据卷、格式化数据盘或注销 WSL。
- 旧模块 `business-service` 保留；涉及对应业务逻辑时需与实际部署模块同步维护。

**2. 当前完成状态**

Docker 已恢复运行。最后检查时，MySQL、Redis、Chroma、MinIO、网关、管理服务、挂号服务及管理前端正常运行，其他业务容器也处于运行状态。

本地管理端：

```text
http://localhost:4000/
http://localhost:4000/statistics/doctors
```

API 网关：

```text
http://localhost:8080/
```

旧 `/admin/` 前缀链接已兼容跳转到根路径，并保留查询参数。例如：

```text
/admin/statistics/doctors?departmentId=3
→ /statistics/doctors?departmentId=3
```

这里只验证了查询参数在跳转中保留，不代表医生排行页面已经实现按该参数筛选。

**3. 统计接口故障与修复**

此前统计接口出现过两类后端问题：

- 挂号服务启动时，数据库缺少 `row_version`，而相关 Flyway 迁移由管理服务执行。此前已调整 Compose 启动依赖及健康检查。
- 部分挂号记录引用了已不存在的医生，统计时访问关联实体名称触发 `EntityNotFoundException`，导致医生排行接口返回 500。

挂号统计服务现在从医生仓库读取现存医生，再按挂号记录中的医生 ID 聚合。对于缺失关联，保留统计并返回“未关联医生”，避免整个统计请求失败。

相关文件均以项目根目录为基准：

```text
backend/registration-service/src/main/java/com/cloudbrain/statistics/service/RegistrationStatisticsService.java
backend/registration-service/src/test/java/com/cloudbrain/statistics/service/RegistrationStatisticsServiceTest.java
deploy/docker-compose.yml
```

最后一次通过本地 `:4000` 登录并请求的结果：

| 接口 | 验证结果 |
|---|---|
| `/api/admin/statistics/doctors` | HTTP 200，业务码 200 |
| `/api/admin/statistics/charts/visit-trend` | HTTP 200，业务码 200 |
| `/api/admin/statistics/charts/department-distribution` | HTTP 200，业务码 200 |
| `/api/admin/statistics/charts/doctor-ranking` | HTTP 200，业务码 200 |

默认统计区间为今日及此前 30 天，按 `visit_date` 统计。本轮数据库核对结果：

| 医生 ID | 挂号量 | 完成门诊量 | 医生关联 |
|---|---:|---:|---|
| 1 | 8 | 2 | 存在 |
| 2 | 3 | 1 | 缺失 |
| 5 | 3 | 2 | 存在 |
| 3 | 2 | 0 | 缺失 |
| 6 | 2 | 0 | 存在 |
| 7 | 1 | 1 | 存在 |
| 8 | 1 | 0 | 存在 |
| 合计 | **20** | **6** | |

这些是验证时的数据快照，不应硬编码进页面或测试。

**4. 医生排行前端修改**

修改文件：

```text
frontend/admin-management/src/composables/useStatistics.ts
frontend/admin-management/src/views/StatisticsDoctorsView.vue
frontend/admin-management/src/__tests__/composables/useStatistics.test.ts
```

已完成：

- 支持实际接口的 `data.items`，以及客户端展开后的 `items`。
- 将客户端返回的 `code: 0` 网络故障识别为错误，不再显示成空列表。
- 区分真实空数据、请求失败和响应格式异常。
- 捕获页面加载错误，增加刷新按钮和加载状态。
- 柱状图直接显示数值。
- 表格展示挂号量、完成门诊量、完成率、处方量、高风险处方数。
- 缺失医生显示“未关联医生（ID …）”，避免多个未知医生无法区分。
- 清理图表实例和窗口监听器。
- 将统计口径标为“挂号量”，避免把含取消记录的数量称为完成接诊量。

注意：共享 `apiRequest` 为兼容旧代码，仍会将部分网络异常解析为 `{ code: 0, message }`。本轮只修复了医生排行调用方；其他统计 composable 尚未逐一整改。

**5. 本地前端部署修复**

本地 Nginx 从根路径提供前端，但此前生产包使用 `/admin/assets/`，存在资源路径不匹配。

已增加：

```text
frontend/admin-management/package.json
  build:local = vite build --base=/

deploy/admin-web.Dockerfile.dockerignore
  仅传入前端 dist 和 Nginx 配置所需文件

deploy/admin-web.conf
  兼容旧 /admin/ 前缀
  absolute_redirect off
```

关闭绝对重定向是为了保留 Docker 对外映射的 `4000` 端口，避免跳转到 `http://localhost/`。

本地部署使用 PowerShell：

```powershell
Set-Location 'C:\Users\Administrator\Documents\ChatGPT\ai云脑\remote-source-20260925\project'

$env:VITE_USE_MOCK = 'false'
$env:VITE_API_BASE_URL = ''

npm --prefix frontend/admin-management run build:local
if ($LASTEXITCODE -ne 0) { throw '前端构建失败' }

$docker = 'C:\Program Files\Docker\Docker\resources\bin\docker.exe'

& $docker compose -p deploy --env-file deploy/.env `
  -f deploy/docker-compose.yml build admin-web
if ($LASTEXITCODE -ne 0) { throw '镜像构建失败' }

& $docker compose -p deploy --env-file deploy/.env `
  -f deploy/docker-compose.yml up -d --no-deps --no-build admin-web
if ($LASTEXITCODE -ne 0) { throw '管理端启动失败' }
```

当前前端镜像标签是 `cloudbrain-admin-web:remote-20260922`。**标签名称是历史命名，不代表其中代码仍是旧版本。**

回滚材料：

```text
镜像标签：
cloudbrain-admin-web:before-statistics-20260926-1038

项目内文件：
artifacts/admin-deploy/20260926-statistics-frontend/previous-html
artifacts/admin-deploy/20260926-statistics-frontend/previous-nginx.conf
artifacts/admin-deploy/20260926-statistics-frontend/build.log
```

**6. Docker 故障与备份**

此前错误：

```text
DockerDesktop/Wsl/ExecError
/dev/sde is apparently in use by the system
detected no file system. Formatting
```

故障期间曾观察到 C 盘只剩约 170–230 MB，WSL 对 Docker 数据盘出现 I/O 错误。接续检查时，磁盘空间已恢复，Docker 和原有业务数据可用。本轮没有执行格式化或重建数据卷。

原数据盘：

```text
C:\Users\Administrator\AppData\Local\Docker\wsl\disk\docker_data.vhdx
```

D 盘存在此前复制的数据盘文件：

```text
D:\cloudbrain-recovery-20260926\docker_data.vhdx
```

**该 VHDX 副本未完成完整性验证，不能当作已验证可恢复的备份。**原盘随后继续运行，两者大小或哈希不同不能直接证明副本损坏。

恢复后另行导出了 MySQL 逻辑备份：

```text
D:\cloudbrain-recovery-20260926\mysql-recovered-103627.sql
```

已确认导出命令成功、文件含完成标记；文件大小为 `226780` 字节。SHA-256：

```text
364EBA62DBFF2D9608FB70F087176A21029E9299554FF5DB0FCD30553803E157
```

尚未执行独立数据库恢复演练。

**7. 验证范围**

本轮已通过：

- 管理端 TypeScript 类型检查。
- 管理端默认构建及根路径本地构建。
- 管理端全量 Vitest：**17 个文件、139 项测试**。
- `RegistrationStatisticsServiceTest`：**7 项测试**。
- Nginx 配置检查。
- 页面、入口 JS、医生排行 JS 资源的 HTTP 检查。
- 已部署首页与本地构建首页的 SHA-256 一致性检查。
- 旧 `/admin/` 路径跳转检查。
- 登录后真实统计接口请求及数据库数量核对。

本轮未完成浏览器视觉与完整交互验收，也未重新执行整个后端的全量测试。

后端定向测试命令：

```powershell
$docker = 'C:\Program Files\Docker\Docker\resources\bin\docker.exe'

& $docker run --rm --name cloudbrain-statistics-test `
  -v "${PWD}:/workspace" `
  -v "${env:USERPROFILE}/.m2:/root/.m2" `
  -w /workspace/backend `
  maven:3.9-eclipse-temurin-17 `
  mvn -B -ntp -pl registration-service -am `
  '-Dtest=RegistrationStatisticsServiceTest' `
  '-Dsurefire.failIfNoSpecifiedTests=false' test
```

这里的成功只证明定向统计测试及所需编译通过，不等于 common 模块或整个后端全量测试通过。

**8. 待处理事项与接手顺序**

1. 先复查 Docker 容器及医生排行接口，确认环境没有再次变化。
2. 浏览器打开 `http://localhost:4000/statistics/doctors`，验证数值、刷新、错误状态及旧链接跳转。
3. 追查医生 ID **2、3** 的历史关联：共涉及 **5 条挂号**。需要依据可信档案或备份确认归属，不能自行猜测姓名、补造医生或改绑记录。
4. 检查其他统计页面是否也把网络失败当作空数据处理。
5. 如继续后端全量回归，留意此前未解决的问题：`LabRulesTest` 失败、AI 测试中 H2 无法解析 V34 的 MySQL 多列 `ALTER TABLE`、部分中文文本测试的编码问题。不要直接修改已应用的 Flyway 迁移来绕过测试。
6. 需要更强恢复保障时，在隔离环境验证 MySQL 备份恢复；不要覆盖当前数据库。
7. 本地验收完成后，如需远程部署，应单独确认部署目标；本轮没有同步远程实例。

此前交接记录还记载了三端权限、临床 RAG、挂号状态及药房闭环等修改，以及 AI“建议与任务”和“成效看板”合并为“行动闭环”。这些不是本轮重新验收的范围，后续修改前应核对实际源码和运行行为。
