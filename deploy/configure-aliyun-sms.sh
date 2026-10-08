#!/usr/bin/env bash
set -euo pipefail

ENV_FILE="${1:-$(cd "$(dirname "$0")" && pwd)/.env}"
COMPOSE_FILE="$(cd "$(dirname "$ENV_FILE")" && pwd)/docker-compose.yml"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "环境文件不存在：$ENV_FILE" >&2
  exit 1
fi

read_config() {
  if ! read "$@"; then
    echo >&2
    echo '未收到终端输入，未修改配置。请在普通命令提示符或 Windows Terminal 中重试。' >&2
    exit 1
  fi
}

echo '方案名称可留空；签名和模板请从阿里云号码认证的赠送配置中复制。'
echo '签名：https://dypns.console.aliyun.com/smsCertParamsConfig/sign'
echo '模板：https://dypns.console.aliyun.com/smsCertParamsConfig/template'
read_config -r -p '阿里云 RAM AccessKey ID: ' CLOUDBRAIN_ALIYUN_ACCESS_KEY_ID
read_config -r -s -p '阿里云 AccessKey Secret（输入时不会显示）: ' CLOUDBRAIN_ALIYUN_ACCESS_KEY_SECRET
echo
read_config -r -p 'Dypns 方案名称 SchemeName（直接回车使用默认方案）: ' CLOUDBRAIN_ALIYUN_SCHEME_NAME
read_config -r -p 'Dypns 短信签名 SignName（必填，复制赠送签名名称）: ' CLOUDBRAIN_ALIYUN_SIGN_NAME
read_config -r -p 'Dypns 模板编码 TemplateCode（必填，复制赠送模板编码）: ' CLOUDBRAIN_ALIYUN_TEMPLATE_CODE

if [[ -z "$CLOUDBRAIN_ALIYUN_ACCESS_KEY_ID" || -z "$CLOUDBRAIN_ALIYUN_ACCESS_KEY_SECRET" || -z "$CLOUDBRAIN_ALIYUN_SIGN_NAME" || -z "$CLOUDBRAIN_ALIYUN_TEMPLATE_CODE" ]]; then
  echo 'AccessKey ID、Secret、SignName 和 TemplateCode 不能为空，未修改配置。' >&2
  exit 1
fi

export CLOUDBRAIN_ALIYUN_ACCESS_KEY_ID CLOUDBRAIN_ALIYUN_ACCESS_KEY_SECRET
export CLOUDBRAIN_ALIYUN_SCHEME_NAME CLOUDBRAIN_ALIYUN_TEMPLATE_CODE
export CLOUDBRAIN_ALIYUN_SIGN_NAME
python3 - "$ENV_FILE" <<'PY'
import os
import pathlib
import sys
import tempfile

env_path = pathlib.Path(sys.argv[1])
updates = {
    'CAPTCHA_PROVIDER': 'aliyun',
    'ALIYUN_SMS_ENABLED': 'true',
    'ALIYUN_SMS_ACCESS_KEY_ID': os.environ['CLOUDBRAIN_ALIYUN_ACCESS_KEY_ID'].strip(),
    'ALIYUN_SMS_ACCESS_KEY_SECRET': os.environ['CLOUDBRAIN_ALIYUN_ACCESS_KEY_SECRET'].strip(),
    'ALIYUN_DYPNS_SCHEME_NAME': os.environ['CLOUDBRAIN_ALIYUN_SCHEME_NAME'].strip(),
    'ALIYUN_DYPNS_SIGN_NAME': os.environ['CLOUDBRAIN_ALIYUN_SIGN_NAME'].strip(),
    'ALIYUN_DYPNS_TEMPLATE_CODE': os.environ['CLOUDBRAIN_ALIYUN_TEMPLATE_CODE'].strip(),
    'ALIYUN_DYPNS_TEMPLATE_PARAM': '{"code":"##code##","min":"5"}',
}
required = ('ALIYUN_SMS_ACCESS_KEY_ID', 'ALIYUN_SMS_ACCESS_KEY_SECRET',
            'ALIYUN_DYPNS_SIGN_NAME', 'ALIYUN_DYPNS_TEMPLATE_CODE')
if any(not updates[name] for name in required):
    raise SystemExit('必填配置不能为空，未修改配置。')
if len(updates['ALIYUN_DYPNS_SCHEME_NAME']) > 20:
    raise SystemExit('SchemeName 最多 20 个字符，未修改配置。')
if any('\n' in value or '\r' in value for value in updates.values()):
    raise SystemExit('配置不能包含换行，未修改配置。')

def dotenv_value(value):
    return "'" + value.replace("'", "\\'") + "'"

lines = env_path.read_text(encoding='utf-8').splitlines()
seen = set()
out = []
for line in lines:
    if '=' in line and not line.lstrip().startswith('#'):
        name = line.split('=', 1)[0].strip()
        if name in updates:
            if name not in seen:
                out.append(f'{name}={dotenv_value(updates[name])}')
            seen.add(name)
            continue
    out.append(line)
for name, value in updates.items():
    if name not in seen:
        out.append(f'{name}={dotenv_value(value)}')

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
unset CLOUDBRAIN_ALIYUN_ACCESS_KEY_ID CLOUDBRAIN_ALIYUN_ACCESS_KEY_SECRET
unset CLOUDBRAIN_ALIYUN_SCHEME_NAME CLOUDBRAIN_ALIYUN_TEMPLATE_CODE
unset CLOUDBRAIN_ALIYUN_SIGN_NAME

echo '阿里云短信配置已写入 deploy/.env。正在重启认证服务…'
CLOUDBRAIN_ENV_FILE="$ENV_FILE" docker compose --env-file "$ENV_FILE" -f "$COMPOSE_FILE" up -d --no-deps --force-recreate auth-service
echo '认证服务已重启。请用真实手机号发送一次验证码验证。'
