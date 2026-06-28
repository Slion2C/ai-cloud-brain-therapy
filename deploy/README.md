# AI 智慧云脑诊疗平台 — Docker 部署

使用 Docker Compose 一键启动后端全部微服务及依赖基础设施。

---

## 目录结构

```
deploy/
├── .env                   # 环境变量配置（默认值，可按需修改）
├── Dockerfile             # 多阶段构建：Maven 编译 → JRE 运行镜像
├── docker-compose.yml     # 13 个微服务 + MySQL + Redis + Chroma 编排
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
    │ :6379 │ │:3306   │ │ :8000    │
    └───────┘ └────────┘ └──────────┘
```

## 前置条件

- **Docker** 24.0+（含 Docker Compose v2）
- **内存**: 至少 8 GB 可用（全部服务约占 4-6 GB）
- **磁盘**: 至少 10 GB 可用（含 Maven 依赖缓存和容器镜像）

## 快速启动

```bash
# 1. 进入 deploy 目录
cd deploy

# 2. （可选）编辑 .env 修改配置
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

## 启动顺序

Docker Compose 会自动按依赖顺序启动，但首次启动需等待各服务就绪：

| 步骤 | 服务 | 预计时间 | 说明 |
|------|------|----------|------|
| 1 | MySQL / Redis / Chroma | 30s | 基础设施数据库 |
| 2 | registry-service (Eureka) | 15s | 服务注册中心 |
| 3 | config-service | 15s | 配置中心（读取 config-repo/） |
| 4 | gateway-service | 20s | API 网关 |
| 5 | admin-service + Flyway | 30s | 运行业务数据库迁移 |
| 6 | auth-service 等业务服务 | 30s | 其余 7 个业务微服务 |

**总预计时间**: 约 2-3 分钟（首次需拉取基础镜像）

## 访问入口

| 服务 | 地址 |
|------|------|
| **API 网关** | http://localhost:8080 |
| **Eureka 注册中心** | http://localhost:8761 |
| **Swagger 文档** | http://localhost:8080/doc.html |
| **MySQL** | localhost:3306 |
| **Redis** | localhost:6379 |
| **Chroma** | http://localhost:8000 |

## 环境变量说明

### 必需设置

| 变量 | 说明 |
|------|------|
| `LLM_API_KEY` | SiliconFlow API Key（大语言模型） |
| `SILICONFLOW_API_KEY` | SiliconFlow API Key（向量嵌入，若与 LLM 相同则填同样值） |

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
docker exec -i cloudbrain-mysql mysql -u root -proot --default-character-set=utf8mb4 cloudbrain < deploy/db/seed-feature-data.sql

# 验证导入成功（末尾的 SELECT 会列出各表数量）
```

执行成功后可用以下测试账号登录：

| 角色 | 用户名 | 密码 | 说明 |
| --- | --- | --- | --- |
| **患者** | `patient` | `123456` | 赵大勇，45 岁，有挂号/病历/处方历史 |
| **患者** | `wangtao` | `123456` | 王涛，32 岁，有今日挂号 |
| **医生** | `zhangsan` | `123456` | 张三，神经内科主任医师 |
| **医生** | `lisi` | `123456` | 李四，心内科主任医师 |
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

## 生产环境注意事项

1. **修改密钥**: `JWT_SECRET`、`INTERNAL_SERVICE_SECRET`、`AES_SECRET` 等必须改为强随机字符串
2. **修改密码**: `MYSQL_ROOT_PASSWORD`、`MYSQL_PASSWORD` 等数据库密码
3. **SSL/TLS**: 配置 `SERVER_SSL_KEY_STORE` 等启用 HTTPS
4. **资源限制**: 建议为每个服务设置 CPU/内存 limits
5. **日志**: 配置外部日志收集（如 ELK、Loki）
6. **监控**: 对接 Prometheus + Grafana
