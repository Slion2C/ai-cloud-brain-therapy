#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
CONDA_BIN="${LESION_CONDA_BIN:-/root/miniconda3/bin/conda}"
if command -v conda >/dev/null 2>&1; then CONDA_BIN="$(command -v conda)"; fi
if [ -x "$CONDA_BIN" ]; then
  eval "$("$CONDA_BIN" shell.bash hook)"
  conda activate cloudbrain-lesion
  PYTHON=python
else
  PYTHON="${LESION_PYTHON:-/root/miniconda3/envs/cloudbrain-lesion/bin/python}"
  [ -x "$PYTHON" ] || { echo "cloudbrain-lesion Python 环境不存在" >&2; exit 1; }
fi
if [ -f .env ]; then set -a; source <(sed 's/\r$//' .env); set +a; fi
: "${LESION_SERVICE_TOKEN:?请在 .env 配置至少32字符的随机令牌}"
export LESION_ROLE=gpu
export OMP_NUM_THREADS="${OMP_NUM_THREADS:-8}"
export MKL_NUM_THREADS="${MKL_NUM_THREADS:-8}"
export HF_HUB_OFFLINE=1 TRANSFORMERS_OFFLINE=1
export LESION_DATA_DIR="${LESION_DATA_DIR:-/root/autodl-tmp/cloudbrain-lesion/data}"
export LESION_MODEL_MANIFEST="${LESION_MODEL_MANIFEST:-/root/autodl-tmp/cloudbrain-lesion/models/manifest.json}"
export LESION_GPU_PORT="${LESION_GPU_PORT:-8097}"
export LESION_LIBRARY_PORT="${LESION_LIBRARY_PORT:-8098}"
export LESION_ALLOW_REMOTE_RETRIEVAL="${LESION_ALLOW_REMOTE_RETRIEVAL:-false}"
# Bind to loopback; forward through SSH. Never expose the unaudited development service publicly.
if [ "${LESION_LIBRARY_ENABLED:-false}" = "true" ]; then
  : "${LESION_LIBRARY_TOKEN:?LESION_LIBRARY_TOKEN is required when LESION_LIBRARY_ENABLED=true}"
  (export LESION_ROLE=gpu; "$PYTHON" -m uvicorn lesion.app:app --host 127.0.0.1 --port "$LESION_GPU_PORT" --workers 1 --no-access-log) &
  GPU_PID=$!
  trap 'kill "$GPU_PID" 2>/dev/null || true' EXIT
  export LESION_ROLE=library LESION_SERVICE_TOKEN="$LESION_LIBRARY_TOKEN"
  exec "$PYTHON" -m uvicorn lesion.app:app --host 127.0.0.1 --port "$LESION_LIBRARY_PORT" --workers 1 --no-access-log
fi
export LESION_ROLE=gpu
exec "$PYTHON" -m uvicorn lesion.app:app --host 127.0.0.1 --port "$LESION_GPU_PORT" --workers 1 --no-access-log
