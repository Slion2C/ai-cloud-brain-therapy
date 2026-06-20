#!/bin/bash
set -e

echo "=========================================="
echo "  AI 智慧云脑诊疗平台 — 环境验证"
echo "=========================================="
echo ""

# 检查 Node.js
echo "=== Node.js ==="
node_version=$(node -v 2>/dev/null) || { echo "[FAIL] Node.js 未安装"; exit 1; }
echo "  Version: $node_version"
echo ""

# 验证 doctor-workstation
check_app() {
  local app=$1
  local dir="frontend/$app"
  echo "=== $app ==="
  if [ -d "$dir" ]; then
    echo "  [OK] 目录存在"
    if [ -f "$dir/node_modules/.package-lock.json" ]; then
      echo "  [OK] 依赖已安装"
    else
      echo "  [WARN] 依赖未安装，运行: cd $dir && npm install"
    fi
  else
    echo "  [WARN] 目录不存在"
  fi
  echo ""
}

check_app "doctor-workstation"
check_app "admin-management"
check_app "landing-page"
check_app "ai-cloud-brain-therapy"

# 验证类型检查（如果已安装 TypeScript）
if command -v npx &>/dev/null; then
  if [ -f "frontend/doctor-workstation/tsconfig.json" ]; then
    echo "=== TypeScript 类型检查 (doctor-workstation) ==="
    (cd frontend/doctor-workstation && npx vue-tsc --noEmit 2>&1) && echo "  [OK] 通过" || echo "  [WARN] 有类型错误"
    echo ""
  fi

  if [ -f "frontend/admin-management/tsconfig.json" ]; then
    echo "=== TypeScript 类型检查 (admin-management) ==="
    (cd frontend/admin-management && npx vue-tsc --noEmit 2>&1) && echo "  [OK] 通过" || echo "  [WARN] 有类型错误"
    echo ""
  fi

  if [ -f "frontend/ai-cloud-brain-therapy/tsconfig.json" ]; then
    echo "=== TypeScript 类型检查 (ai-cloud-brain-therapy) ==="
    (cd frontend/ai-cloud-brain-therapy && npx vue-tsc --noEmit 2>&1) && echo "  [OK] 通过" || echo "  [WARN] 有类型错误"
    echo ""
  fi
fi

# 验证构建
echo "=== 构建验证 ==="
for app in doctor-workstation admin-management; do
  if [ -f "frontend/$app/package.json" ]; then
    echo "  Building $app..."
    cd "frontend/$app"
    if npm run build 2>/dev/null; then
      echo "  [OK] $app 构建成功"
    else
      echo "  [FAIL] $app 构建失败"
      cd - > /dev/null
      exit 1
    fi
    cd - > /dev/null
  fi
done

echo "=========================================="
echo "  环境验证完成"
echo "=========================================="
echo ""
echo "下一步 (Next steps):"
echo "1. 读取 feature_list.json 查看功能状态"
echo "2. 选择恰好一个未完成的功能开始工作"
echo "3. 运 npm test / npm run build / vue-tsc 验证后更新 progress.md"
echo "4. 始终保持仓库可恢复 (restartable state)"
