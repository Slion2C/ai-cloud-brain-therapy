# AI 智慧云脑诊疗平台 — Docker 部署

使用 Docker Compose 一键启动后端全部微服务及依赖基础设施。

---

## 目录结构

```
deploy/
├── .env                   # 环境变量配置（默认值，可按需修改）
├── Dockerfile             # 多阶段构建：Maven 编译 → JRE 运行镜像
├── docker-compose.yml     # 16 容器：11 个微服务 + admin-web + MySQL + Redis + Chroma + MinIO
├── docker-compose.https.yml # 公网 HTTPS 与证书续期服务，首次签发后启用
├── admin-web.conf          # 首次部署的 HTTP 入口与 ACME 验证
├── admin-web.https.conf    # HTTPS 入口、HTTP 跳转与 ACME 验证
├── admin-web.locations.conf # 四个前端、API 和 WebSocket 的共享路由
├── renew-public-https.sh   # 续期证书并检查、重载 Nginx
├── systemd/               # 公网证书续期 service 与 timer
├── docker-entrypoint.sh   # 容器入口脚本（按 SERVICE_NAME 选择 JAR）
└── README.md              # 本文件
```

## 架构图

```
                        ┌─────────────┐
                        │   Gateway   │  ← 8080
                        └──────┬──────┘
          ┌─────────────────────┼─────────────────────┐
          │         │           │           │         │
    ┌─────┴──┐ ┌───┴───┐ ┌────┴────┐ ┌───┴───┐ ┌────┴────┐
    │ Auth   │ │ AI    │ │Registrat│ │Outpat.│ │Prescrip.│
    │:8082   │ │:8083  │ │:8085    │ │:8086  │ │:8087    │
    └────┬───┘ └───┬───┘ └────┬────┘ └───┬───┘ └────┬────┘
         │         │          │          │          │
    ┌────┴───┐ ┌───┴────┐ ┌──┴─────┐ ┌──┴────┐ ┌───┴──────┐
    │Notific.│ │Insp.   │ │Admin   │ │Config │ │ Registry │
    │:8084   │ │:8088   │ │:8089   │ │:8888  │ │ :8761    │
    └────┬───┘ └───┬────┘ └───┬────┘ └───────┘ └──────────┘
         │         │          │
    ┌────┴──┐ ┌───┴────┐ ┌───┴──────┐
    │ Redis │ │MySQL   │ │ Chroma   │
    │ :6379 │ │:3309   │ │ :8000    │
    └───────┘ └────────┘ └──────────┘
```

## 前置条件

- **Docker** 24.0+（含 Docker Compose v2）
- **系统**: Ubuntu 22.04/24.04 x86_64（其他 Linux 需自行确认 Docker 与架构兼容）
- **CPU**: 最低 2 核，推荐 4 核（在 VM 上执行 `deploy/release.sh` 构建镜像时更稳）
- **内存**: 运行服务至少 8 GB 可用（全部服务约占 4-6 GB）；若同时在该 VM 上构建镜像，建议 12-16 GB 或配置 4 GB swap
- **磁盘**: 运行至少 20 GB 可用，构建发布建议 40 GB 以上（含 Maven 依赖缓存、镜像与回执）
- **网络**: 公网部署需固定公网 IP，并放行 TCP 80/443；GPU 推理主机不是必需，CPU 演示模式保持 `DEMO_ONLY`，远程 GPU 主机单独通过 SSH 隧道接入

## 快速启动

```bash
# 1. 进入 deploy 目录
cd deploy

# 2. 编辑 .env 修改配置
#    评测或公网部署必须开启内部鉴权，并替换示例密钥：
#    INTERNAL_AUTH_ENABLED=true
#    INTERNAL_SERVICE_AUTH_ENABLED=true
#    INTERNAL_AUTH_SECRET=<secret-manager 注入>    # 必须与 INTERNAL_SERVICE_SECRET 完全一致
#    INTERNAL_SERVICE_SECRET=<secret-manager 注入>
#    INTERNAL_SIGNATURE_SECRET=<secret-manager 注入>  # 内部互调独立密钥，勿复用
#    至少需要设置 AI API Key：
#    LLM_API_KEY=your_siliconflow_api_key
#    SILICONFLOW_API_KEY=your_siliconflow_api_key

# 3. 构建并启动全部服务
docker compose --env-file .env up -d

# 4. 查看启动日志
docker compose logs -f

# 5. 检查服务状态
docker compose ps
```

### 可追溯发布

评测或公网部署使用 `release.sh`，不要直接用 `latest` 覆盖运行版本：

```bash
cd ~/cloudbrain-app
chmod 700 deploy/release.sh
deploy/release.sh
```

脚本使用 Git 提交 SHA 作为镜像标签，写入镜像 OCI labels，并在
`/data/deploy-receipts/` 保存不含密钥的提交、镜像、模型、规则和索引版本收据。
如果部署目录不是 Git checkout，必须预先设置 `BUILD_COMMIT`；没有提交标识时脚本会拒绝发布。

`BUILD_COMMIT` 必须是 40 位 hex SHA。发布构建严格按服务逐个执行
（`docker compose build <service>`），避免 Compose v5.6+ buildx bake 忽略
`COMPOSE_PARALLEL_LIMIT` 后全量并发编译 Java 服务导致小内存 VM OOM；构建完成后
用 `up -d --no-build --pull never` 启动。需要跳过构建、仅恢复启动时，先确认所有
目标镜像的 `org.opencontainers.image.revision` 等于 `BUILD_COMMIT`，再执行
`SKIP_BUILD=1 deploy/release.sh`。

### GitHub Actions 自动部署

仓库提供 `.github/workflows/deploy.yml`，在 GitHub Actions 页面手动触发并输入
`deploy` 后，会 SSH 到目标 VM 拉取当前提交并执行 `deploy/release.sh`。首次使用前在
GitHub 仓库 `Settings → Secrets and variables → Actions` 配置：

| Secret | 必填 | 说明 |
|---|---|---|
| `DEPLOY_HOST` | 是 | 目标 VM 的 IP 或域名 |
| `DEPLOY_USER` | 是 | SSH 登录用户（需有 Docker 权限并能写部署目录） |
| `DEPLOY_SSH_KEY` | 是 | 对应用户的私钥（建议专用部署密钥） |
| `DEPLOY_PATH` | 是 | VM 上的仓库目录，例如 `/home/azureuser/cloudbrain-app` |
| `DEPLOY_PORT` | 否 | SSH 端口，默认 `22` |
| `DEPLOY_KNOWN_HOSTS` | 否 | 固定的 host key；不填时由 workflow 用 `ssh-keyscan` 获取 |
| `DEPLOY_GIT_URL` | 否 | VM 拉取代码的 Git 地址，默认仓库 GitHub HTTPS 地址 |

部署前 VM 必须已安装 Docker 24+/Compose v2，存在 `DEPLOY_PATH` 对应的 Git 仓库目录，
并已按上面说明配置好未跟踪的 `deploy/.env`（含模型 Key、内部鉴权密钥和 HTTPS 配置）。
自动化只构建和发布，不会把任何密钥写入仓库或日志。

## 启动顺序

Docker Compose 会自动按依赖顺序启动，但首次启动需等待各服务就绪：

| 步骤 | 服务 | 预计时间 | 说明 |
|------|------|----------|------|
| 1 | MySQL / Redis / Chroma / MinIO | 30s | 基础设施（数据库、缓存、向量库、对象存储） |
| 2 | registry-service (Eureka) | 15s | 服务注册中心 |
| 3 | config-service | 15s | 配置中心（读取 config-repo/） |
| 4 | gateway-service | 20s | API 网关 |
| 5 | admin-service + Flyway | 30s | 运行业务数据库迁移 |
| 6 | auth-service 等业务服务 | 30s | 其余 7 个业务微服务 |

**总预计时间**: 约 2-3 分钟（首次需拉取基础镜像）

## 访问入口

| 服务 | 地址 |
|------|------|
| **LandingPage（公网入口）** | `https://<VM_PUBLIC_IP>/` |
| **患者端** | `https://<VM_PUBLIC_IP>/patient/` |
| **医生端** | `https://<VM_PUBLIC_IP>/doctor/` |
| **管理端** | `https://<VM_PUBLIC_IP>/admin/` |
| **API 网关** | http://localhost:8080 |
| **Eureka 注册中心** | http://localhost:8761 |
| **Swagger 文档** | http://localhost:8080/doc.html |
| **MySQL** | localhost:3309 |
| **Redis** | localhost:6379 |
| **Chroma** | http://localhost:8000 |

`admin-web` 使用同一个 Nginx 容器托管四个 SPA：根路径 `/` 是 LandingPage，患者端、医生端和管理端分别位于 `/patient/`、`/doctor/`、`/admin/`。四者的 `/api/` 请求都由 Nginx 转发到 Docker 网络内的 `gateway-service:8080`。不需要对公网开放 5173、5174 或 8080 端口。

### 胸部 CT 双环境演示

Azure VM 使用 `docker-compose.lesion-vm.yml` 时，影像网关默认运行轻量 CPU 演示模式：
`LESION_EXECUTION_MODE=local`。演示资产通过 `LESION_DEMO_MANIFEST` 和
`LESION_DEMO_INDEX_DIR` 指定，结果必须保留 `DEMO_ONLY` 标识，不能当作临床性能结论。

需要调用另一台 GPU 研究主机时，先把 SSH 私钥和固定 `known_hosts` 放到未跟踪的
`deploy/lesion-secrets/`，再在受保护的环境文件中显式设置
`LESION_EXECUTION_MODE=remote`、`LESION_GPU_TOKEN`，并启动 `remote-gpu` profile：

```bash
docker compose --env-file .env \
  -f docker-compose.yml -f docker-compose.lesion-vm.yml \
  --profile remote-gpu up -d --no-build lesion-gateway lesion-tunnel
```

`lesion-tunnel` 不发布公网端口，只在网关容器网络命名空间内提供
`127.0.0.1:18097`（检测）和 `127.0.0.1:18098`（影像库）转发。研究 GPU 主机可用时，VM 覆盖使用
`LESION_REMOTE_GPU_HOST_STATUS=AVAILABLE`。需要暂停远程调用时改为 `UNAVAILABLE`：远程模式会在发起网络请求前拒绝调用，健康检查报告 `REMOTE_GPU_UNAVAILABLE`，不会回退到 CPU 演示，也不会生成模拟结果。修改后只重建 `cloudbrain-lesion-gateway`。切回 VM 演示模式时将
`LESION_EXECUTION_MODE=local`。

上述公网地址需要完成下面的 HTTPS 配置。基础 Compose 默认只提供 HTTP，`ADMIN_WEB_PORT` 默认是 `4000`；公网部署在 `.env` 中设置 `ADMIN_WEB_PORT=80`。本地开发的 `http://localhost` 与 `http://127.0.0.1` 可被浏览器视为可信本地来源，但公网 IP 的 HTTP 地址不具备这个例外。

## 公网 IP 的 HTTPS 与麦克风

比赛演示可直接为固定公网 IP 申请受信任证书，不需要先购买域名。以下以 `20.205.126.0` 和 Azure VM 上的 `~/cloudbrain-app/deploy` 为例。更换公网 IP 时，需要用新 IP 重新签发证书，并同步网关、通知服务允许的 Origin；新旧协议和地址不是同一个 Origin。

### 首次签发与启用

前提：公网 IP 已绑定当前 VM，云安全组和主机防火墙允许 TCP `80`、`443`，且 `.env` 已设置 `ADMIN_WEB_PORT=80`。HTTP `80` 必须保持可访问，以便首次签发和后续的 HTTP-01 验证。

先使用基础配置启动 HTTP 入口。此时不要给 Nginx 启用 HTTPS 配置，因为证书文件还不存在。下面的 `-f docker-compose.yml` 会显式选择基础配置，不自动加载 override：

```bash
cd ~/cloudbrain-app/deploy
docker compose --env-file .env -f docker-compose.yml up -d --no-deps --build admin-web
```

使用 Certbot `5.8.0` 的 IP 证书和短期证书配置申请证书。证书写入 `cloudbrain-letsencrypt` 命名卷，验证文件写入与 Nginx 共用的 `cloudbrain-acme-webroot` 卷。这里仅启动 Certbot，不启动 HTTPS 入口：

```bash
docker compose --env-file .env -f docker-compose.yml -f docker-compose.https.yml \
  run --rm --no-deps certbot certonly \
  --webroot -w /var/www/acme \
  --ip-address 20.205.126.0 \
  --cert-name cloudbrain-public \
  --required-profile shortlived \
  --non-interactive --agree-tos --register-unsafely-without-email
```

命令成功后才启用 HTTPS。`admin-web.https.conf` 使用固定证书名称 `cloudbrain-public`，因此申请命令中的 `--cert-name` 必须一致：

```bash
# 此链接只需创建一次。若已有同名文件，先检查并保留其中的其他配置。
ln -s docker-compose.https.yml docker-compose.override.yml
docker compose --env-file .env up -d --no-deps admin-web
docker compose exec -T admin-web nginx -t
curl -I https://20.205.126.0/patient/
curl -I http://20.205.126.0/patient/
```

HTTPS 应能通过正常证书验证并返回页面，HTTP 页面应返回 `308` 跳转。不要使用 `curl -k` 作为证书验收依据。ACME 验证路径 `/.well-known/acme-challenge/` 保持 HTTP 可用，其余 HTTP 路径转到相同 IP、相同路径的 HTTPS 地址。

此后在 `deploy/` 目录使用不带 `-f` 的常规 `docker compose` 命令，会自动加载该 override，保留 `443`、证书挂载和 HTTPS 配置。显式指定 `-f docker-compose.yml` 的运维命令需同时带上 `-f docker-compose.https.yml`，避免把服务改回仅 HTTP。

### 短期证书续期

此 IP 证书约 **160 小时（6 天 16 小时）**有效，必须自动续期。部署时为 `renew-public-https.sh` 安装 systemd 定时任务，每 12 小时运行一次；Certbot 会根据证书的续期窗口决定是否重新签发，脚本随后检查并重载 Nginx。命名卷内的 ACME 账户和续期配置需要保留，不能随常规更新删除。

仓库中的 service 使用用户 `azureuser`、附加组 `docker` 和目录 `/home/azureuser/cloudbrain-app/deploy`。部署路径或用户名不同时，先调整 service。脚本和 unit 文件使用 Unix LF 换行保存。安装并启用：

```bash
cd ~/cloudbrain-app/deploy
sudo install -m 644 systemd/cloudbrain-https-renew.service systemd/cloudbrain-https-renew.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now cloudbrain-https-renew.timer
sudo systemctl start cloudbrain-https-renew.service
systemctl list-timers cloudbrain-https-renew.timer
sudo journalctl -u cloudbrain-https-renew.service -n 50 --no-pager
```

定时任务按主机时区的 `00:00` 和 `12:00` 触发，附加最多 15 分钟随机延迟；`Persistent=true` 会在主机恢复后补执行错过的任务。一次性 service 正常执行后可以显示 `inactive`，应检查上次执行是否成功及 timer 是否仍为 active。

手动验证续期流程：

```bash
cd ~/cloudbrain-app/deploy
bash renew-public-https.sh
docker compose -f docker-compose.yml -f docker-compose.https.yml \
  run --rm --no-deps certbot certificates
```

续期需要 VM 运行、Docker 可用、外网访问正常及 HTTP `80` 可达。Azure 自动关机期间任务无法执行；比赛前应启动 VM，检查定时任务运行结果和实际证书到期时间。若 VM 停机超过证书有效期，恢复运行后先执行续期脚本，再验证 HTTPS。上述示例使用无邮件的 ACME 账户，不会依赖邮件提醒续期。

### 患者端语音验收

患者端语音入口是 `https://20.205.126.0/patient/triage`。HTTP 与 HTTPS 的浏览器存储相互独立，从旧 HTTP 地址迁移后需要重新登录；这不代表数据库账号丢失。

- 首次点击麦克风时，页面调用 `getUserMedia({ audio: true })` 请求权限，并在等待期间阻止重复请求。浏览器已保存允许或拒绝决定时，可能不再弹窗，应查看地址栏的网站权限。
- 仍在公网 HTTP、证书不可信或受限制的嵌入环境中时，浏览器可能禁止申请权限；页面会说明安全连接要求。请使用有效 HTTPS，不要通过关闭浏览器安全检查来验收。
- 同意权限后，预检录音流立即释放，浏览器语音识别负责后续录音。识别结果只进入症状输入框，患者点击“发送”后才提交。
- HTTPS 只满足安全上下文要求，不保证浏览器支持 `SpeechRecognition`，也不保证其语音识别服务能连接。识别服务可能依赖浏览器供应商的网络服务；服务不可用、网络错误、无设备、设备占用和权限拒绝分别显示对应提示，患者仍可使用文字输入。

验证真实语音时应使用合成演示内容，同时检查患者端 API 与通知连接继续通过同源 HTTPS / WSS 访问。

## 环境变量说明

### 必需设置

| 变量 | 说明 |
|------|------|
| `LLM_API_KEY` | SiliconFlow API Key（大语言模型） |
| `SILICONFLOW_API_KEY` | SiliconFlow API Key（向量嵌入，若与 LLM 相同则填同样值） |

启用真实手机号验证码时，先开通阿里云号码认证的短信认证服务，并在[赠送签名配置](https://dypns.console.aliyun.com/smsCertParamsConfig/sign)和[赠送模板配置](https://dypns.console.aliyun.com/smsCertParamsConfig/template)选择适用的签名、模板。在服务器 `deploy/.env` 中配置 `CAPTCHA_PROVIDER=aliyun`、`ALIYUN_SMS_ENABLED=true`、专用 RAM 用户的 AccessKey、`ALIYUN_DYPNS_SIGN_NAME` 和 `ALIYUN_DYPNS_TEMPLATE_CODE`。`ALIYUN_DYPNS_SCHEME_NAME` 可以留空，发送和核验都使用默认方案；填写时两次请求使用相同方案。AccessKey Secret 只写入服务器或 Key Vault，不要提交到 Git，也不要放入前端环境变量。未配置时保持本地 Mock 验证码模式。

验证码明确使用 6 位数字、300 秒有效期和 60 秒发送间隔，短信模板参数默认是 `{"code":"##code##","min":"5"}`。选择模板时确认其变量为 `code`、`min`。验证码验证仅在阿里云响应的 `Model.VerifyResult=PASS` 时通过，接口调用成功本身不代表验证码正确。参数以[官方发送接口](https://help.aliyun.com/zh/pnvs/developer-reference/api-dypnsapi-2017-05-25-sendsmsverifycode)和[核验接口](https://help.aliyun.com/zh/pnvs/developer-reference/api-dypnsapi-2017-05-25-checksmsverifycode)为准。

可在 Azure VM 上使用交互式脚本写入配置并重启认证服务：

```bash
chmod 700 deploy/configure-aliyun-sms.sh
deploy/configure-aliyun-sms.sh
```

在 Azure VM 上配置真实 SiliconFlow Key 时，不要把密钥写进命令行参数或提交到 Git。运行仓库中的交互式脚本即可：

```bash
cd ~/cloudbrain-app
chmod 700 deploy/configure-siliconflow-key.sh
deploy/configure-siliconflow-key.sh
```

脚本会隐藏输入内容，把同一个 Key 写入 `LLM_API_KEY` 和 `SILICONFLOW_API_KEY`，将 `deploy/.env` 限制为 600，并重建 AI、门诊和检查服务。`VISION_API_KEY` 留空时影像模型会复用 `LLM_API_KEY`。

### 常用可选

| 变量 | 默认值 | 说明 |
|------|--------|------|
| `JWT_SECRET` | `cloudbrain-demo-...` | JWT 签名密钥（生产环境**必须修改**） |
| `INTERNAL_SERVICE_SECRET` | `cloudbrain-demo-...` | 内部服务间通信密钥（生产环境**必须修改**） |
| `MYSQL_ROOT_PASSWORD` | `root` | MySQL root 密码 |
| `MYSQL_PASSWORD` | `cloudbrain123` | 应用数据库用户密码 |
| `GATEWAY_PORT` | `8080` | API 网关端口 |
| `LLM_MODEL` | `Qwen/Qwen2.5-72B-Instruct` | 大语言模型 |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | `update` | 表结构策略（首次用 update，稳定后可改 validate） |

### 内部服务鉴权密钥

网关转发到业务服务的内部调用，以及业务服务之间的互调，使用以下相互独立的密钥：

| 变量 | 用途 | 要求 |
|------|------|------|
| `INTERNAL_SERVICE_SECRET` | 网关（gateway-service）对业务服务发起内部调用时用于 HMAC 签名 | 生产环境必须修改 |
| `INTERNAL_AUTH_SECRET` | 业务服务校验来自网关的内部调用 | **必须与 `INTERNAL_SERVICE_SECRET` 完全一致**，否则网关签名无法通过校验（403） |
| `INTERNAL_SIGNATURE_SECRET` | 业务服务间互调的签名密钥 | **独立密钥**，不要与上述两个密钥复用 |

## 常用命令

```bash
# 构建镜像（不启动）
docker compose --env-file .env build

# 指定配置文件启动
docker compose --env-file .env up -d

# 查看实时日志
docker compose logs -f

# 查看特定服务日志
docker compose logs -f gateway-service

# 重启单个服务
docker compose restart auth-service

# 停止所有服务
docker compose down

# 停止并删除数据卷（⚠️ 会丢失数据库数据）
docker compose down -v

# 重新构建并启动（代码变更后）
docker compose --env-file .env up -d --build

# 只启动基础设施（用于开发调试）
docker compose up -d mysql redis chroma
```

## 种子数据

首次部署后，数据库为空表（仅 Flyway 迁移写入科室、检查项目等参考数据）。
**测试功能需要执行种子数据脚本**，覆盖医生排班、号源、患者、挂号、病历、处方等全功能场景：

```bash
# 确保所有服务已就绪（MySQL 已接受连接）
docker compose exec mysql mysqladmin ping -u root -proot

# 导入全功能测试种子数据
docker exec -i cloudbrain-mysql mysql -u root -proot --default-character-set=utf8mb4 cloudbrain < deploy/seed-data.sql

# 验证导入成功（末尾的 SELECT 会列出各表数量）
```

执行成功后可用以下测试账号登录：

| 角色 | 用户名 | 密码 | 说明 |
| --- | --- | --- | --- |
| **患者** | `patient001` | `123456` | 王小明，22 岁，有挂号/病历/处方历史 |
| **患者** | `patient002` | `123456` | 李秀英，58 岁，有慢病记录 |
| **患者** | `patient003` | `123456` | 张国强，45 岁，有用药记录 |
| **医生** | `doctor001` | `123456` | 张明远，神经内科主任医师 |
| **医生** | `doctor002` | `123456` | 刘伟，心内科主任医师 |
| **管理员** | `admin` | `admin123` | 系统管理员 |

### 数据覆盖范围

- **5 个科室** × 7 名医生，含完整排班和 30 分钟间隔号源（当前日 + 未来 2 天）
- **3 名患者**，含健康趋势数据
- **挂号记录**（历史完成 + 今日待就诊）
- **病历**（AI 生成 + 医生确认）
- **处方**（含药品明细）
- **检查/检验订单与结果**
- **AI 分诊会话与分诊结果**
- **通知消息**
- **药房库存与批次**
- **RAG 知识条目**（含过敏处方审核规则）

## 数据持久化

数据存储在 Docker 命名卷中：

| 卷名 | 用途 |
|------|------|
| `cloudbrain-mysql-data` | MySQL 数据库文件 |
| `cloudbrain-redis-data` | Redis 持久化数据 |
| `cloudbrain-chroma-data` | Chroma 向量数据库 |

`docker compose down -v` 会删除这些卷，**谨慎操作**。

## 常见问题

### 1. MySQL 连接失败

确保 MySQL 已完全就绪再启动业务服务：

```bash
docker compose logs mysql
# 看到 "ready for connections" 即就绪
```

如果反复失败，手动重启依赖 MySQL 的服务：

```bash
docker compose restart auth-service admin-service
```

### 2. AI 服务调用报错

检查 SiliconFlow API Key 是否正确设置：

```bash
# 检查 ai-service 日志
docker compose logs ai-service
```

### 3. 服务启动后立刻退出

查看具体服务的日志定位原因：

```bash
docker compose logs <service-name>
```

常见原因：端口被占用、MySQL 连接被拒、Config Server 不可用。

### 4. 构建失败（Maven）

如果 Maven 构建失败，尝试清理后重试：

```bash
docker compose build --no-cache
```

### 5. 端口冲突

修改 `.env` 中对应端口变量，然后重新创建容器：

```bash
# 例：将网关端口改为 8081
# 修改 .env: GATEWAY_PORT=8081
docker compose up -d
```

## 实训学习记录

`TRAINING_LEARNING_ENABLED` 默认 `false`。开启后，真实病例的阶段1、3提供证据整理与确认，全部阶段提交后提供独立修订及不计分复评。

升级时先更新管理服务并确认 Flyway `V81__training_learning_records.sql` 成功，再更新 AI、检查服务和学生端，最后在部署环境设置 `TRAINING_LEARNING_ENABLED=true` 并重建检查服务容器。模型使用现有 `TRAINING_FLOW_MODEL` 和 `TRAINING_MODEL` 配置。

验收需覆盖未开放阶段不可读取、正文变化后确认失效、修订版本不可覆盖、重复提交幂等，以及首次作答和成绩不变。教师依据缺失时保留 `UNSCORABLE`；学生确认表达不代表医学判断正确。

回退时关闭开关并恢复原应用镜像，保留两张新增表及其中的学习记录，不回滚或删除首次作答。

## 生产环境注意事项

1. **修改密钥**: `JWT_SECRET`、`INTERNAL_SERVICE_SECRET`、`AES_SECRET` 等必须改为强随机字符串
2. **修改密码**: `MYSQL_ROOT_PASSWORD`、`MYSQL_PASSWORD` 等数据库密码
3. **SSL/TLS**: 按上面的公网 IP HTTPS 流程在 Nginx 终止 TLS，并启用短期证书自动续期；更换域名或 IP 后同步证书与 Origin 白名单
4. **资源限制**: 建议为每个服务设置 CPU/内存 limits
5. **日志**: 配置外部日志收集（如 ELK、Loki）
6. **监控**: 对接 Prometheus + Grafana
