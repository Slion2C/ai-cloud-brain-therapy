#!/usr/bin/env bash
set -euo pipefail

ENV_FILE="${1:-$(cd "$(dirname "$0")" && pwd)/.env}"
COMPOSE_FILE="$(cd "$(dirname "$ENV_FILE")" && pwd)/docker-compose.yml"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "环境文件不存在：$ENV_FILE" >&2
  exit 1
fi

read -r -s -p 'SiliconFlow API Key（输入时不会显示）: ' CLOUDBRAIN_SILICONFLOW_KEY
echo
if [[ -z "$CLOUDBRAIN_SILICONFLOW_KEY" || "$CLOUDBRAIN_SILICONFLOW_KEY" == *'your-'* || "$CLOUDBRAIN_SILICONFLOW_KEY" == *'xxx'* ]]; then
  echo 'API Key 为空或仍是占位值，未修改配置。' >&2
  exit 1
fi

export CLOUDBRAIN_SILICONFLOW_KEY
python3 - "$ENV_FILE" <<'PY'
import os
import pathlib
import sys
import tempfile

env_path = pathlib.Path(sys.argv[1])
key = os.environ['CLOUDBRAIN_SILICONFLOW_KEY'].strip()
lines = env_path.read_text(encoding='utf-8').splitlines()
updates = {
    'LLM_ENABLED': 'true',
    'LLM_API_KEY': key,
    'SILICONFLOW_API_KEY': key,
}
seen = set()
out = []
for line in lines:
    if '=' in line and not line.lstrip().startswith('#'):
        name = line.split('=', 1)[0].strip()
        if name in updates:
            out.append(f'{name}={updates[name]}')
            seen.add(name)
            continue
    out.append(line)
for name, value in updates.items():
    if name not in seen:
        out.append(f'{name}={value}')

env_path.chmod(0o600)
fd, temp_name = tempfile.mkstemp(prefix='.env.', dir=str(env_path.parent), text=True)
try:
    with os.fdopen(fd, 'w', encoding='utf-8') as handle:
        handle.write('\n'.join(out) + '\n')
    os.chmod(temp_name, 0o600)
    os.replace(temp_name, env_path)
finally:
    if os.path.exists(temp_name):
        os.unlink(temp_name)
PY
unset CLOUDBRAIN_SILICONFLOW_KEY

echo '密钥已写入 deploy/.env。正在重建使用 AI 配置的服务…'
docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" up -d --force-recreate ai-service outpatient-service inspection-service
echo 'AI 服务已重启。可用 docker compose logs --tail=100 ai-service 检查启动状态。'
