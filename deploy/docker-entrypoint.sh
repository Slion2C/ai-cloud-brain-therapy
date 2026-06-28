#!/bin/sh
# ==============================================
# AI 智慧云脑诊疗平台 — 容器入口脚本
# 通过 SERVICE_NAME 环境变量决定启动哪个服务
# ==============================================
set -e

SERVICE_NAME="${SERVICE_NAME:-}"
JAVA_OPTS="${JAVA_OPTS:--Xmx512m}"
JAR_DIR="/app/services"

# ── 校验 SERVICE_NAME ──
if [ -z "$SERVICE_NAME" ]; then
    echo "============================================"
    echo " ERROR: SERVICE_NAME 环境变量未设置"
    echo " 用法: docker run -e SERVICE_NAME=xxx ..."
    echo "============================================"
    echo ""
    echo "可用服务:"
    ls "${JAR_DIR}"/*.jar 2>/dev/null | xargs -n1 basename | sed 's/\.jar$//' || true
    exit 1
fi

JAR_FILE="${JAR_DIR}/${SERVICE_NAME}.jar"

# ── 校验 JAR 文件 ──
if [ ! -f "$JAR_FILE" ]; then
    echo "============================================"
    echo " ERROR: 找不到服务 '${SERVICE_NAME}' 的 JAR"
    echo " 路径: ${JAR_FILE}"
    echo "============================================"
    echo ""
    echo "可用服务:"
    ls "${JAR_DIR}"/*.jar 2>/dev/null | xargs -n1 basename | sed 's/\.jar$//' || true
    exit 1
fi

# ── 启动服务 ──
echo "============================================"
echo " AI 智慧云脑诊疗平台"
echo " 启动服务: ${SERVICE_NAME}"
echo " JVM 参数: ${JAVA_OPTS}"
echo "============================================"

exec java ${JAVA_OPTS} \
    -jar "${JAR_FILE}"
