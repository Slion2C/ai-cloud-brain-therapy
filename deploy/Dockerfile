# ==============================================
# AI 智慧云脑诊疗平台 — 多阶段 Dockerfile
# ==============================================
# 构建上下文: 项目根目录 (docker build -f deploy/Dockerfile .)
# ==============================================

# ─── Stage 1: 编译 — Maven + JDK 17 ───
FROM maven:3.9-eclipse-temurin-17 AS build

WORKDIR /build

# 1. 复制所有 POM 文件（利用 Docker 层缓存，POM 不变则不重下依赖）
COPY backend/pom.xml ./
COPY backend/common-service-lib/pom.xml ./common-service-lib/pom.xml
COPY backend/registry-service/pom.xml ./registry-service/pom.xml
COPY backend/config-service/pom.xml ./config-service/pom.xml
COPY backend/gateway-service/pom.xml ./gateway-service/pom.xml
COPY backend/auth-service/pom.xml ./auth-service/pom.xml
COPY backend/ai-service/pom.xml ./ai-service/pom.xml
COPY backend/notification-service/pom.xml ./notification-service/pom.xml
COPY backend/registration-service/pom.xml ./registration-service/pom.xml
COPY backend/outpatient-service/pom.xml ./outpatient-service/pom.xml
COPY backend/prescription-service/pom.xml ./prescription-service/pom.xml
COPY backend/inspection-service/pom.xml ./inspection-service/pom.xml
COPY backend/admin-service/pom.xml ./admin-service/pom.xml

# 2. 预下载依赖（缓存层）
RUN mvn dependency:resolve -q 2>/dev/null || true

# 3. 复制全部源代码
COPY backend/ ./

# 4. 完整编译（跳过测试）
# 显式 spring-boot:repackage 确保未配置插件的服务也生成 fat JAR
# common-service-lib（纯库）已配置 <skip>true</skip> 跳过 repackage
RUN mvn clean package spring-boot:repackage -DskipTests -q

# ─── Stage 2: 运行 — JRE 17 精简镜像 ───
FROM eclipse-temurin:17-jre-alpine

WORKDIR /app

# tini：正确处理信号和僵尸进程；dos2unix：修复 Windows CRLF 换行
RUN apk add --no-cache tini dos2unix

# 复制各服务编译产物
COPY --from=build /build/registry-service/target/registry-service-*.jar ./services/registry-service.jar
COPY --from=build /build/config-service/target/config-service-*.jar ./services/config-service.jar
COPY --from=build /build/gateway-service/target/gateway-service-*.jar ./services/gateway-service.jar
COPY --from=build /build/auth-service/target/auth-service-*.jar ./services/auth-service.jar
COPY --from=build /build/ai-service/target/ai-service-*.jar ./services/ai-service.jar
COPY --from=build /build/notification-service/target/notification-service-*.jar ./services/notification-service.jar
COPY --from=build /build/registration-service/target/registration-service-*.jar ./services/registration-service.jar
COPY --from=build /build/outpatient-service/target/outpatient-service-*.jar ./services/outpatient-service.jar
COPY --from=build /build/prescription-service/target/prescription-service-*.jar ./services/prescription-service.jar
COPY --from=build /build/inspection-service/target/inspection-service-*.jar ./services/inspection-service.jar
COPY --from=build /build/admin-service/target/admin-service-*.jar ./services/admin-service.jar

# 复制配置仓库（config-service native 模式需要）
COPY backend/config-repo ./config-repo

# 复制入口脚本（用 dos2unix 确保 LF 换行，兼容 Alpine sh）
COPY deploy/docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh
RUN dos2unix /usr/local/bin/docker-entrypoint.sh && chmod +x /usr/local/bin/docker-entrypoint.sh

ENTRYPOINT ["tini", "--", "docker-entrypoint.sh"]
