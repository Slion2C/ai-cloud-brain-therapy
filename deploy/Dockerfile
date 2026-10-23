# ==============================================
# AI 智慧云脑诊疗平台 — 多阶段 Dockerfile
# ==============================================
# 每个服务有独立的 runtime stage，支持独立构建：
#   docker compose build <service-name>
# 或全部构建：
#   docker compose build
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

# Small deployment VMs build one image at a time. Keep Maven's heap bounded so
# the builder cannot consume the memory needed by the running services. The
# release script can override this through --build-arg MAVEN_OPTS=... when a
# larger builder is available.
ARG MAVEN_OPTS="-Xmx768m -XX:MaxMetaspaceSize=256m -XX:+UseSerialGC"
ENV MAVEN_OPTS="${MAVEN_OPTS}"

# 2. 预下载依赖（缓存层）
RUN --mount=type=cache,target=/root/.m2 \
    mvn dependency:resolve -q 2>/dev/null || true

# 3. 复制全部源代码
COPY backend/ ./

# 4. 编译（跳过测试）
# 默认保留完整 reactor 构建；单服务镜像可以通过 BUILD_MODULE 只编译自身及其依赖，
# 避免无关模块阻塞目标服务的镜像发布。
ARG BUILD_MODULE=all
RUN --mount=type=cache,target=/root/.m2 \
    if [ "$BUILD_MODULE" = "all" ]; then \
      mvn clean package spring-boot:repackage -DskipTests -q; \
    else \
      mvn -pl "$BUILD_MODULE" -am clean package spring-boot:repackage -DskipTests -q; \
    fi

# ══════════════════════════════════════════
# 各服务 runtime stage（JRE 17 精简镜像）
# ══════════════════════════════════════════

FROM eclipse-temurin:17-jre-alpine AS runtime-base
WORKDIR /app
RUN apk add --no-cache tini dos2unix
ARG BUILD_COMMIT=unknown
ARG BUILD_TIME=unknown
ARG MODEL_MANIFEST_SHA=unknown
ARG RULESET_VERSION=unknown
ARG INDEX_VERSION=unknown
LABEL org.opencontainers.image.revision="$BUILD_COMMIT" \
      org.opencontainers.image.created="$BUILD_TIME" \
      io.cloudbrain.model-manifest-sha="$MODEL_MANIFEST_SHA" \
      io.cloudbrain.ruleset-version="$RULESET_VERSION" \
      io.cloudbrain.index-version="$INDEX_VERSION"
ENV CLOUDBRAIN_BUILD_COMMIT="$BUILD_COMMIT" \
    CLOUDBRAIN_BUILD_TIME="$BUILD_TIME" \
    CLOUDBRAIN_MODEL_MANIFEST_SHA="$MODEL_MANIFEST_SHA" \
    CLOUDBRAIN_RULESET_VERSION="$RULESET_VERSION" \
    CLOUDBRAIN_INDEX_VERSION="$INDEX_VERSION"
COPY deploy/docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh
RUN dos2unix /usr/local/bin/docker-entrypoint.sh && chmod +x /usr/local/bin/docker-entrypoint.sh
COPY backend/config-repo ./config-repo
ENTRYPOINT ["tini", "--", "docker-entrypoint.sh"]

# ─── registry-service ────────────────────
FROM runtime-base AS registry-service
COPY --from=build /build/registry-service/target/registry-service-*.jar ./services/registry-service.jar

# ─── config-service ──────────────────────
FROM runtime-base AS config-service
COPY --from=build /build/config-service/target/config-service-*.jar ./services/config-service.jar

# ─── gateway-service ─────────────────────
FROM runtime-base AS gateway-service
COPY --from=build /build/gateway-service/target/gateway-service-*.jar ./services/gateway-service.jar

# ─── auth-service ────────────────────────
FROM runtime-base AS auth-service
COPY --from=build /build/auth-service/target/auth-service-*.jar ./services/auth-service.jar

# ─── ai-service ──────────────────────────
FROM runtime-base AS ai-service
COPY --from=build /build/ai-service/target/ai-service-*.jar ./services/ai-service.jar

# ─── notification-service ────────────────
FROM runtime-base AS notification-service
COPY --from=build /build/notification-service/target/notification-service-*.jar ./services/notification-service.jar

# ─── registration-service ────────────────
FROM runtime-base AS registration-service
COPY --from=build /build/registration-service/target/registration-service-*.jar ./services/registration-service.jar

# ─── outpatient-service ──────────────────
FROM runtime-base AS outpatient-service
COPY --from=build /build/outpatient-service/target/outpatient-service-*.jar ./services/outpatient-service.jar

# ─── prescription-service ────────────────
FROM runtime-base AS prescription-service
COPY --from=build /build/prescription-service/target/prescription-service-*.jar ./services/prescription-service.jar

# ─── inspection-service ──────────────────
FROM runtime-base AS inspection-service
COPY --from=build /build/inspection-service/target/inspection-service-*.jar ./services/inspection-service.jar

# ─── admin-service ───────────────────────
FROM runtime-base AS admin-service
COPY --from=build /build/admin-service/target/admin-service-*.jar ./services/admin-service.jar
