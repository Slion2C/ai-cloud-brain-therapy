# GAP-02 排班查询性能报告

目标接口：`GET /api/registration/schedules?departmentId={id}&visitDate={yyyy-MM-DD}`。

本轮的阶梯数据来自本机直连 registration-service，不是页面操作。文末另有一次经网关的单请求，以及一次患者页面验收。这两次都不并入分位。SQL 计时单独列出，不代替 HTTP 指标。数字都来自实测，没有估算补数。

## 环境

| 项 | 值 |
| --- | --- |
| 日期 | 2026-12-18 |
| 优化前代码 | `0708bc7`，临时工作副本，端口 8086 |
| 优化后代码 | 分支 `perf/gap-02-performance`，端口 8085 |
| Docker | Desktop 4.100.1，Engine 29.9.3，context `desktop-linux` |
| MySQL | 容器 `cloudbrain-mysql`，镜像 `mysql:8.0`，宿主机端口 3309 |
| Redis | 容器 `cloudbrain-redis`，镜像 `redis:7-alpine`，宿主机端口 6379 |
| 迁移 | 索引决策在 `V83__schedule_availability_indexes.sql`。`V82` 预留给 Track B #19 的 `V82__agent_memory_and_sessions.sql`，本变更不占用 V82 |
| 压测工具 | Node.js v26.13.1 跑了 `scripts/performance/schedule-availability.mjs`。本机没有 k6，`schedule-availability.k6.js` 未实跑。该脚本不用 `Intl`，按固定 UTC+8 计算明天，也可用 `VISIT_DATE` 覆盖。业务失败计入 `business_error_rate`，不只看 `http_req_failed` |
| 鉴权 | 患者 JWT，只从环境变量传入。仓库和原始 JSON 里没有令牌 |

`deploy/.env` 不在仓库里。两个进程用临时环境变量连接已启动的 MySQL 和 Redis，并关闭 Eureka、配置中心、RAG、LLM 和通知集群。业务口令不写入本报告。

2026-12-18 查询本机 `cloudbrain` 库时，没有 `flyway_schema_history` 表。演练数据是直接执行 SQL。如果别的库曾经执行过未提交的草案 `V82__schedule_availability_indexes.sql`，历史表会留下 version 82、script 为该文件名的记录。Track B #19 放入 `V82__agent_memory_and_sessions.sql` 之前，要删掉那条记录或对该库做 Flyway repair。当前仓库的 V83 不会自动改掉这条旧记录。

## 数据与口径

`scripts/performance/seed-schedule-availability.sql` 只写演练科室和演练医生，没有患者：

- 8 个科室（9101–9108），每科 30 名医生
- 从测量日的明天起 14 天，每天上午、下午各一班
- 上午 8 个 30 分钟号段，下午 6 个
- 测量日当天全库 480 条排班。科室 9101、就诊日 2026-12-19 有 60 条可预约排班，号段 `left_visit_count` 合计 420

HTTP 两侧使用同一库、同一脚本、同一阶梯：`DEPARTMENT_ID=9101`，`VISIT_DATE=2026-12-19`，`STAGES=10,30,50`，`DURATION=8s`，`WARMUP=20`。脚本读完响应体，要求 HTTP 200、`Result.code` 200，且 `data` 非空。预热失败不计入样本。测量窗口约 8 秒，在途请求会让 `elapsedMs` 略长于 8000。优化前先单独探活：HTTP 200、`code` 200、60 条、响应体 84205 字节。

优化后的测量窗口是预热之后的缓存命中。每次命中仍执行 1 次科室查询。优化前没有这层缓存，每次请求都走原来的 N+1。这是稳态对比，不是冷启动分位。单独一次冷未命中用 PowerShell `Invoke-WebRequest` 测得 174.49 ms（删掉 Redis 键之后，HTTP 200，60 条）。该值包含 PowerShell 客户端开销，不进入 JSON 分位。

## 瓶颈

优化前 `RegistrationService.availableSchedules`：

1. 按就诊日取出当天全部排班，SQL 不带科室条件
2. 在 Java 里按科室、启用状态和剩余号源过滤
3. 对留下的每条排班再查一次号段

加上读科室，应用侧大约 62 次 SQL（1 次当天排班 + 60 次号段 + 1 次科室）。号段次数随命中排班数增加。

## 改动

- 排班按科室、日期、启用状态和剩余号源一次查出，并抓取医生和科室
- 号段按排班 ID 绑定 IN 列表批量查询，每批 500。空 ID 列表不发 `IN ()`。不用子查询套 IN
- 服务层仍过滤启用、剩余号源，并在每次读取时按诊室时钟去掉已结束号段。缓存里可以含已结束号段，过滤发生在读出之后
- 诊室时钟是可注入的 `Clock`，默认 `Asia/Shanghai`。测试用固定时钟
- Redis 键 `cloudbrain:registration:available-schedules:v1:{departmentId}:{visitDate}`，TTL 正好 3 分钟。超过今天 31 天的日期不写入缓存
- 命令超时和连接超时都是 500 ms。Redis 失败只记异常类名，请求继续走 MySQL
- 排班保存（含改科室、改日期时的旧键）、启停、删除、批量生成，以及挂号创建、取消、改期，在事务提交后删键。回滚不删。管理端失效入口自己接住运行时异常，不让业务响应失败
- 过去日期和已停用科室直接返回空列表，不读缓存。科室启用状态每次现查，所以停用立即生效。科室改名、医生停用最多陈旧 3 分钟
- `V83` 不新建索引。草案 `idx_doctor_schedule_date_enabled_doctor` 和 `idx_doctor_schedule_slot_bookable` 没有出现在捕获到的计划里，迁移只在它们已存在时删除。保留 `idx_doctor_schedule_date`、`uk_doctor_schedule_slot`、`uk_doctor_schedule_slot_time`

## 捕获到的 Hibernate SQL

2026-12-18 20:05，优化后进程冷未命中，`org.hibernate.SQL` DEBUG。三次语句：

1. `select ... from department d1_0 where d1_0.id=?`
2. `doctor_schedule ds1_0 join doctor d1_0 on d1_0.id=ds1_0.doctor_id left join department d2_0 on d2_0.id=d1_0.department_id`，条件是 `ds1_0.schedule_date=? and d1_0.department_id=? and ds1_0.enabled=1 and d1_0.enabled=1 and ds1_0.left_visit_count>0`，排序 `schedule_date, time_slot`
3. `doctor_schedule_slot dss1_0 join doctor_schedule s1_0 on s1_0.id=dss1_0.schedule_id`，`schedule_id in` 60 个绑定参数，`enabled=1 and left_visit_count>0`，排序 `schedule_id, slot_start_time`

同一日志里，后续命中只再出现科室 `select`，没有排班和号段语句。

MySQL 8.0 上对这两条语句的 `EXPLAIN`（完整表在 `docs/performance/GAP-02-sql-comparison.txt` 开头）：

| 语句 | 驱动 | 键 | 行数估计 | Extra |
| --- | --- | --- | --- | --- |
| 排班 | `doctor d1_0` | `idx_doctor_department` | 30，filtered 10% | Using where; Using temporary; Using filesort |
| 排班 | `doctor_schedule ds1_0` | `uk_doctor_schedule_slot` | 2，filtered 3.33% | Using where |
| 排班 | `department d2_0` | PRIMARY | 1 | 无 |
| 号段 | `doctor_schedule s1_0` | PRIMARY range | 60 | Using where; Using temporary; Using filesort |
| 号段 | `doctor_schedule_slot dss1_0` | `uk_doctor_schedule_slot_time` | 6，filtered 3.33% | Using where |

两条计划都有 filesort。草案索引没有被选中，所以没有留下。

`scripts/performance/explain-schedule-availability.sql` 和 `bench-schedule-availability.sql` 是实体列近似：按 `department.id` 内连接，并用派生表包一层给存储过程计时。它们不是上面的 Hibernate 语句，也不是 HTTP。文件头已标明。其库内计时（热缓冲池，不含 JDBC）为：

| 模式 | 次数 | 平均 |
| --- | --- | --- |
| 当天全部排班 `schedule_all_departments_entity` | 30 | 3.19 ms，480 行 |
| 单科室排班 `schedule_one_department_entity` | 30 | 0.57 ms，60 行 |
| 绑定 IN 号段 `slots_in_list_entity` | 20 | 1.59 ms，420 行 |
| 每班一条号段 `slots_per_schedule_entity` | 20 轮、每轮 60 次 | 3.80 ms / 轮 |

只加排班和号段、不含科室主键和 JDBC：优化前约 6.99 ms、61 次；优化后未命中约 2.16 ms、2 次。加上科室查询，应用往返是优化前约 62 次、未命中 3 次、命中 1 次。超过 500 条排班时号段会再分批。

## HTTP 对比

原始结果：

- 优化前：`docs/performance/GAP-02-http-before.json`
- 优化后：`docs/performance/GAP-02-http-after.json`

下表分位取两位小数，完整值在 JSON 里。错误率两侧都是 0。

| 并发 | 版本 | 完成数 | QPS | 平均 ms | P50 | P95 | P99 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 10 | 优化前 8086 | 265 | 32.18 | 307.44 | 291.66 | 461.88 | 519.76 |
| 10 | 优化后 8085，热缓存 | 1737 | 216.57 | 46.10 | 39.81 | 91.87 | 124.39 |
| 30 | 优化前 | 278 | 31.34 | 916.48 | 907.84 | 1292.71 | 1423.80 |
| 30 | 优化后，热缓存 | 2085 | 259.57 | 115.28 | 114.08 | 181.00 | 206.91 |
| 50 | 优化前 | 289 | 30.62 | 1493.79 | 1480.64 | 2163.20 | 3084.08 |
| 50 | 优化后，热缓存 | 2100 | 260.82 | 191.22 | 192.24 | 301.09 | 338.77 |

10 并发时，P50 从 291.66 ms 到 39.81 ms，P95 从 461.88 ms 到 91.87 ms，QPS 从 32.18 到 216.57。优化前在 30 和 50 并发下 QPS 停在 30 左右，延迟随并发上升。优化后 50 并发的 P99 是 338.77 ms，错误率 0。该窗口只有 8 秒，机器是开发机，不能当成生产容量。

复现：

```powershell
cd D:\project\ai-cloud-brain-therapy
$env:BASE_URL = "http://127.0.0.1:8085"
$env:DEPARTMENT_ID = "9101"
$env:VISIT_DATE = "2026-12-19"
$env:STAGES = "10,30,50"
$env:DURATION = "8s"
$env:WARMUP = "20"
$env:AUTH_TOKEN = "<patient-access-token>"
$env:OUT_FILE = "docs/performance/GAP-02-http-after.json"
node scripts/performance/schedule-availability.mjs
```

优化前把 `BASE_URL` 指到按 `0708bc7` 启动的进程。`node scripts/performance/schedule-availability.mjs --self-test` 于本轮再次通过（P50=50.5，P95=95.05，P99=99.01）。默认就诊日是 Asia/Shanghai 的明天。k6 脚本的默认日期是同一天的固定 UTC+8 计算，不调用 `Intl.DateTimeFormat`。一次迭代里，HTTP 状态、`Result.code` 或非空 `data` 任一失败都会给 `business_error_rate` 加 1，阈值是 `rate==0`。`errorRate` 取的是这个比率。`httpReqFailedRate` 仍只表示传输失败。本机没有 k6，这段没有实跑。

## 测试

在 `backend` 目录、JDK 25 上执行，JaCoCo 跳过。本地 JDK 25 需要 Byte Buddy 实验开关；本次跳过 JaCoCo 后 argLine 为空，测试仍然通过：

```text
cd backend
mvn -pl registration-service -am -Djacoco.skip=true -Dsurefire.failIfNoSpecifiedTests=false ^
  -Dtest=AvailableSchedulePerformanceTest,ScheduleAvailabilityCacheTest,ScheduleAvailabilityCacheSpringTest,InternalAdminScheduleCacheTest,RegistrationServiceTest,PatientPortalRegistrationTest test
```

2026-12-18T20:15:51+08:00：Tests run: 33, Failures: 0, Errors: 0。覆盖 Spring 对 `ScheduleAvailabilityCache` 的构造注入、固定时钟、缓存命中仍调用 `departmentRepository.findById` 且不再查排班和号段、500 与 1 的分批、31 天外不缓存、Redis 往返与损坏 JSON、回滚不失效、改期新旧日期失效、保存旧科室和旧日期失效。

## Issue #3 验收映射

| 清单项 | 状态 |
| --- | --- |
| 选定接口、并发、数据和口径 | 完成。本文件环境、数据与口径两节 |
| 基线的均值、P95、P99、QPS、错误率 | 完成。`GAP-02-http-before.json` |
| 用 EXPLAIN 定位问题 | 完成。N+1，以及捕获 SQL 的 filesort |
| SQL、缓存和失效 | 完成。见改动一节 |
| 优化后复测和原始结果 | 完成。`GAP-02-http-after.json`。热缓存稳态，不是冷未命中分位 |
| AI 长任务单独记录 | 对本 Issue 为 N/A，不阻塞关闭。目标接口是普通排班查询，上表没有混入 AI 等待。清单保持未勾选，避免把未测量记成已测量。异步阶段、等待时间和 120 秒上限应另建或归入 AI 性能任务 |
| 脚本进仓库且无患者数据和密钥 | 完成。`scripts/performance/` |
| 前后对比且指标改善 | 完成。10 并发 P95 和 QPS 见上表 |
| 环境、数据、脚本、原始结果可复现 | 完成，限制见下节 |
| 普通接口达到目标且页面无卡死 | 完成。接口侧沿用上面的直连阶梯：50 并发、8 秒窗口 P99 338.77 ms、错误率 0，这次没有新的压测。页面侧是 2026-12-18 一次 headless Chrome 会话，见下节 |

Issue 保持打开，状态 In review，等复核确认后再关闭。AI 长任务仍是 N/A，清单保持未勾选。

## 网关单请求与页面条件

2026-12-18 20:24，本机同时启动 gateway-service（8080，`REGISTRATION_SERVICE_URI` 默认 `http://localhost:8085`）和 registration-service（8085）。Eureka 和配置中心关闭。同一患者令牌各发一次 PowerShell 请求，科室 9101，就诊日 2026-12-19：

| 路径 | HTTP | `Result.code` | 条数 | 字节 | 耗时 |
| --- | --- | --- | --- | --- | --- |
| 直连 `127.0.0.1:8085` | 200 | 200 | 60 | 84205 | 3194.21 ms |
| 经网关 `127.0.0.1:8080` | 200 | 200 | 60 | 84205 | 1006.52 ms |

这是各一条请求，含 PowerShell 开销。直连那条还碰上进程刚启动后的第一次查询。它们不是阶梯分位，不能和前面的 P50/P95/P99 并列。

患者端代码相对 `0708bc7` 没有改动。`useRegistration.ts` 仍请求 `/api/registration/schedules`。下面这一节是同日补上的真实页面会话。

## 患者页面路径（2026-12-18）

这是一次 headless Chrome 操作，不是新的 HTTP 阶梯，也不能和前面的 P50/P95/P99 并列。

| 项 | 值 |
| --- | --- |
| 前端 | `frontend/ai-cloud-brain-therapy`，Vite `http://127.0.0.1:5173/`。`.env` 里 `VITE_USE_MOCK=false`，`VITE_API_BASE_URL` 为空，`/api` 代理到 `http://localhost:8080` |
| 后端 | auth-service 8082、gateway-service 8080、registration-service 8085。Eureka 和配置中心关闭 |
| 浏览器 | headless Chrome，CDP `127.0.0.1:9222`，视口 1440×1600 |
| 账号 | 本地库合成账号 `patient001`，页面显示「性能演练患者」。本机原先没有这行，只补了登录所需的一行，没有导入病历。密码和令牌不入库 |
| 科室 / 日期 | 性能演练科室 9101，就诊日 2026-12-19 |
| 是否提交预约 | 否。点到确认页后点「上一步」，没有点「确认预约」 |

auth-service 第一次启动失败：`EncryptedApiFilter` 有两个构造器，Spring 6.1 找不到默认构造。本次只在 `EncryptedApiFilter(AuthProperties)` 上加了 `@Autowired`。没有 `X-Api-Encrypted` 时仍按明文放行。

操作顺序：打开 `/login`，切到「账号密码」并登录，落到 `/`；再打开 `/registration`，搜索并选择科室 9101；进入选医生步骤后点击日期条 `12-19`；点第一个号段，下一步到确认页，再返回号段列表。

`docs/performance/GAP-02-page-validation.json`：

- 排班接口响应体 `data.length` 为 60。进入选医生步骤时页面会先拉当天号源，随后再拉 2026-12-19；两天在种子数据里都是 60 条，所以这个长度不能单独证明是哪一天。日期以页面为准
- 点中 `12-19` 并等号段按钮出现后，DOM 有 30 张医生卡、420 个号段按钮。正文含 `2026-12-19`，没有「该日期暂无可预约号源」或「号源加载失败」
- 从点击科室步骤的「下一步」到「选择医生与时间」出现、且「正在获取可预约号源」消失：1367 ms。这一步对应的是进入该步骤时的默认日期 2026-12-18，不是 12-19 的单独计时。12-19 的加载没有单独记时
- 点号段到侧栏离开「待选择」：13 ms。这也是脚本墙钟
- 确认页同时出现「性能演练科室9101」和 `2026-12-19`。返回后号段按钮仍在

截图：

- `docs/performance/GAP-02-page-confirm.png`：确认页，科室「性能演练科室9101」，医生「演练医生920016」，就诊时间 `2026-12-19 08:00-08:30`。截这张图时候诊估计还停在「正在估算候诊情况...」
- `docs/performance/GAP-02-page-schedules.png`：返回后的号段页。日期条选中周六 `12-19`，`08:00-08:30` 仍为选中，侧栏已写出「当前该时段待诊 0 人」。视口里能看到第二名医生和滚动条。30 名医生、420 个号段来自 DOM 计数，不是这一张视口截图的目视数量

页面在查询完成、点选号段、进入确认页和返回之后都可以继续操作。

## 限制

- 阶梯压测是开发机直连 registration-service，只有 8 秒。网关只补了上面那一条请求，没有阶梯，也没有 k6 实跑
- 优化后分位是预热后的缓存命中。冷未命中只有一次 PowerShell 采样，不能和表中的分位并列
- 缓存旁路在两次失效之间最多陈旧 3 分钟。没有单飞，也没有 TTL 抖动。挂号写入仍在数据库里检查号源
- 管理端直接取消挂号的既有实现不归还号源，因此不删排班缓存
- 医生启停不在 registration-service 内，启用状态最多陈旧 3 分钟。科室改名同样。科室停用是立即的，因为启用状态在缓存外检查
- `business-service` 里仍有一份旧查询。当前 Compose 把该接口路由到 registration-service，这次没有改那份旧代码
- 实体近似 SQL 计时不含 JDBC，也不能代替上表
- 捕获到的计划仍有 filesort。V83 不声称去掉了 filesort
- AI 长任务对本 Issue 为 N/A。没有 120 秒异步阶段数据，该项不作为关闭条件
- 曾套用草案 `V82__schedule_availability_indexes.sql` 的库，要在 Track B 的 V82 合并前清理 `flyway_schema_history`。本机这次查询的库没有该表
- 页面验收是一次 headless 会话。1367 ms 和 13 ms 是脚本墙钟，分别对应进入选医生步骤和点中号段，不是 2026-12-19 的接口分位。确认页截图落在候诊估计完成之前；返回后的截图里估计已经完成。没有提交预约
