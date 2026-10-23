"""Synthetic two-image capability probe. Never reads or sends patient attachments.
Usage: python scripts/verify-exam-model.py --env-file deploy/.env
Only whitelisted configuration is read; credentials are never printed.
Error bodies are sanitized and shown only with --diagnostics.
"""
import argparse
import base64
import json
import os
import re
import subprocess
import struct
import urllib.error
import urllib.request
import zlib


def png(red, green, blue):
    def chunk(kind, data):
        return struct.pack('!I', len(data)) + kind + data + struct.pack('!I', zlib.crc32(kind + data) & 0xffffffff)
    raw = b''.join(b'\x00' + bytes((red, green, blue)) * 64 for _ in range(64))
    data = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('!2I5B', 64, 64, 8, 2, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b'')
    return 'data:image/png;base64,' + base64.b64encode(data).decode()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--env-file')
    parser.add_argument('--docker-llm-config', action='store_true', help='Use the local deployment persisted LLM credential, without printing it')
    parser.add_argument('--diagnostics', action='store_true', help='Show sanitized provider error and routing headers')
    parser.add_argument('--user-agent', help='Override the HTTP client User-Agent for transport diagnosis')
    parser.add_argument('--direct', action='store_true', help='Connect directly without system/environment HTTP proxies')
    parser.add_argument('--list-models', action='store_true', help='List available vision model IDs for this account')
    parser.add_argument('--model', help='Probe an explicitly selected model without changing project configuration')
    parser.add_argument('--images', type=int, choices=range(1, 7), default=2, help='Number of synthetic images, up to the application batch limit')
    args = parser.parse_args()
    allowed = {'VISION_BASE_URL', 'VISION_API_KEY', 'VISION_MODEL', 'LLM_API_KEY'}
    config = {}
    if args.env_file:
        with open(args.env_file, encoding='utf-8-sig') as file:
            for line in file:
                name, sep, value = line.strip().partition('=')
                if sep and name in allowed:
                    config[name] = value.strip('"\'')
    config.update({k: v for k, v in os.environ.items() if k in allowed})
    if args.docker_llm_config and not config.get('VISION_API_KEY'):
        # Credentials stay in process memory and are used only for the configured provider request.
        query = 'SELECT api_key FROM ai_provider_config WHERE config_type=CHAR(76,76,77) LIMIT 1'
        result = subprocess.run(['docker', 'exec', 'cloudbrain-mysql', 'sh', '-c',
                                 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -B "$MYSQL_DATABASE" -e "$1"', 'probe', query],
                                capture_output=True, text=True, timeout=15)
        if result.returncode:
            print(json.dumps({'status': 'CONFIGURATION_ERROR', 'reason': 'Cannot read local persisted provider configuration'}))
            return 2
        persisted_key = result.stdout.strip()
        if persisted_key and persisted_key != 'NULL':
            config['LLM_API_KEY'] = persisted_key
    key = config.get('VISION_API_KEY') or config.get('LLM_API_KEY')
    model = args.model or config.get('VISION_MODEL') or 'Qwen/Qwen3-VL-32B-Instruct'
    if not key:
        print(json.dumps({'status': 'CONFIGURATION_ERROR', 'model': model, 'reason': 'Missing API key'}))
        return 2
    palette = [('red', (255, 0, 0)), ('blue', (0, 0, 255)), ('green', (0, 255, 0)),
               ('yellow', (255, 255, 0)), ('magenta', (255, 0, 255)), ('cyan', (0, 255, 255))][:args.images]
    content = [{'type': 'text', 'text': 'Identify the solid color of each image in input order. Return only JSON {"colors":[...]}. Use these English color names: red, blue, green, yellow, magenta, cyan.'}]
    content.extend({'type': 'image_url', 'image_url': {'url': png(*rgb)}} for _, rgb in palette)
    payload = {'model': model, 'temperature': 0, 'max_tokens': 100, 'messages': [{'role': 'user', 'content': content}]}
    request = urllib.request.Request((config.get('VISION_BASE_URL') or 'https://api.siliconflow.cn/v1').rstrip('/') + '/chat/completions',
                                     data=json.dumps(payload).encode(), headers={'Authorization': 'Bearer ' + key, 'Content-Type': 'application/json'})
    if args.user_agent:
        request.add_header('User-Agent', args.user_agent)
    if args.list_models:
        request = urllib.request.Request((config.get('VISION_BASE_URL') or 'https://api.siliconflow.cn/v1').rstrip('/') + '/models',
                                         headers={'Authorization': 'Bearer ' + key})
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({})) if args.direct else urllib.request.build_opener()
    try:
        with opener.open(request, timeout=120) as response:
            result = json.load(response)
            if args.list_models:
                models = [item['id'] for item in result.get('data', []) if any(token in item.get('id', '').lower() for token in ('-vl-', 'vision', 'internvl', 'glm-4.1v', 'glm-4.5v'))]
                print(json.dumps({'status': 'PASS', 'visionModels': models}))
                return 0
            content = result['choices'][0]['message']['content'].strip()
        if content.startswith('```'):
            content = content.removeprefix('```json').removeprefix('```').removesuffix('```').strip()
        passed = json.loads(content).get('colors') == [color for color, _ in palette]
        print(json.dumps({'status': 'PASS' if passed else 'FAIL', 'model': model, 'images': args.images, 'expectedColorsMatched': passed}))
        return 0 if passed else 1
    except urllib.error.HTTPError as exc:
        error = {'status': 'HTTP_ERROR', 'model': model, 'httpStatus': exc.code}
        if args.diagnostics:
            body = exc.read(4096).decode('utf-8', errors='replace').replace(key, '[REDACTED]')
            body = re.sub(r'(?i)Bearer\s+\S+|sk-[A-Za-z0-9_-]+', '[REDACTED]', body)
            error.update({'bodyPreview': body[:1500], 'contentType': exc.headers.get('Content-Type'),
                          'server': exc.headers.get('Server'), 'via': exc.headers.get('Via')})
        print(json.dumps(error))
    except Exception as exc:
        print(json.dumps({'status': 'FAILED', 'model': model, 'errorType': type(exc).__name__}))
    return 1


if __name__ == '__main__':
    raise SystemExit(main())
