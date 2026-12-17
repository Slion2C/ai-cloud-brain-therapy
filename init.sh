#!/usr/bin/env bash
set -euo pipefail

echo "=========================================="
echo "  AI 智慧云脑诊疗平台 — 环境验证"
echo "=========================================="
echo ""

node_version=$(node -v 2>/dev/null) || { echo "[FAIL] Node.js 未安装"; exit 1; }
npm_version=$(npm -v 2>/dev/null) || { echo "[FAIL] npm 未安装"; exit 1; }
echo "=== Node.js ==="
echo "  Node: $node_version"
echo "  npm:  $npm_version"
echo ""

if [ ! -f "frontend/package.json" ]; then
  echo "[FAIL] frontend/package.json 不存在"
  exit 1
fi

if [ ! -d "frontend/node_modules" ]; then
  if [ "${SKIP_INSTALL:-0}" = "1" ]; then
    echo "[FAIL] 前端依赖未安装且已设置 SKIP_INSTALL=1，运行: cd frontend && npm ci"
    exit 1
  fi
  echo "=== 安装前端 Workspace 依赖 ==="
  (cd frontend && npm ci)
  echo ""
fi

echo "=== 前端类型检查（4 应用 + 共享包） ==="
(cd frontend && npm run type-check)
echo ""

echo "=== 前端测试（4 应用 + 共享包） ==="
(cd frontend && npm run test)
echo ""

echo "=== 前端构建（4 应用） ==="
(cd frontend && npm run build)
echo ""

echo "=========================================="
echo "  环境验证完成（Workspace 全部通过）"
echo "=========================================="
echo ""
echo "下一步 (Next steps):"
echo "1. 读取 feature_list.json 查看功能状态"
echo "2. 选择恰好一个未完成的功能开始工作"
echo "3. 运行 ./init.sh 验证后更新 progress.md"
echo "4. 始终保持仓库可恢复 (restartable state)"
