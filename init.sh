#!/usr/bin/env bash
set -euo pipefail

echo "=========================================="
echo "  AI 智慧云脑诊疗平台 — 环境验证"
echo "=========================================="
echo ""

# 检查 Node.js / npm
node_version=$(node -v 2>/dev/null) || { echo "[FAIL] Node.js 未安装"; exit 1; }
npm_version=$(npm -v 2>/dev/null) || { echo "[FAIL] npm 未安装"; exit 1; }
echo "=== Node.js ==="
echo "  Node: $node_version"
echo "  npm:  $npm_version"
echo ""

APPS=(
  "doctor-workstation"
  "admin-management"
  "landing-page"
  "ai-cloud-brain-therapy"
)

for app in "${APPS[@]}"; do
  dir="frontend/$app"
  echo "=== $app ==="
  if [ ! -d "$dir" ] || [ ! -f "$dir/package.json" ]; then
    echo "  [FAIL] 应用目录或 package.json 不存在: $dir"
    exit 1
  fi

  if [ ! -d "$dir/node_modules" ]; then
    if [ "${SKIP_INSTALL:-0}" = "1" ]; then
      echo "  [FAIL] 依赖未安装且已设置 SKIP_INSTALL=1，运行: cd $dir && npm ci"
      exit 1
    fi
    echo "  [INFO] 依赖未安装，执行 npm ci..."
    (cd "$dir" && npm ci)
  fi

  echo "  [type-check]"
  (cd "$dir" && npm run type-check)
  echo "  [test]"
  (cd "$dir" && npm run test)
  echo "  [build]"
  (cd "$dir" && npm run build)
  echo "  [OK] $app 类型检查、单测与构建通过"
  echo ""
done

echo "=========================================="
echo "  环境验证完成（4/4 应用全部通过）"
echo "=========================================="
echo ""
echo "下一步 (Next steps):"
echo "1. 读取 feature_list.json 查看功能状态"
echo "2. 选择恰好一个未完成的功能开始工作"
echo "3. 运行 ./init.sh 验证后更新 progress.md"
echo "4. 始终保持仓库可恢复 (restartable state)"
