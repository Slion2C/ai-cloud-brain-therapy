"""Generate/retrieve the admin design through the official Stitch MCP endpoint.

Credentials stay in memory. Mutating generation calls are never retried.
"""
import argparse
import json
import os
from pathlib import Path
import sys
import urllib.request
import urllib.error
import time

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'docs/design/admin-stitch'
ENDPOINT = 'https://stitch.googleapis.com/mcp'
sys.stdout.reconfigure(encoding='utf-8')

def key():
    value = os.environ.get('STITCH_API_KEY')
    if not value and os.name == 'nt':
        import winreg
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, 'Environment') as registry:
            value = winreg.QueryValueEx(registry, 'STITCH_API_KEY')[0]
    if not value:
        raise RuntimeError('STITCH_API_KEY is not configured')
    return value

def call(name, arguments, timeout=900):
    request = urllib.request.Request(ENDPOINT, data=json.dumps({
        'jsonrpc': '2.0', 'id': 1, 'method': 'tools/call',
        'params': {'name': name, 'arguments': arguments}
    }, ensure_ascii=False).encode('utf-8'), headers={
        'X-Goog-Api-Key': key(), 'Content-Type': 'application/json',
        'Accept': 'application/json, text/event-stream'
    })
    attempts = 3 if name in ('list_screens', 'get_screen', 'get_project', 'list_design_systems') else 1
    for attempt in range(attempts):
        try:
            with urllib.request.urlopen(request, timeout=timeout) as response:
                raw = response.read().decode('utf-8')
            break
        except (OSError, TimeoutError):
            if attempt + 1 == attempts:
                raise
            time.sleep(2)
    if raw.lstrip().startswith('data:'):
        packets = [json.loads(line[5:]) for line in raw.splitlines() if line.startswith('data:')]
        envelope = next(p for p in reversed(packets) if 'result' in p or 'error' in p)
    else:
        envelope = json.loads(raw)
    if 'error' in envelope:
        raise RuntimeError(json.dumps(envelope['error'], ensure_ascii=False))
    result = envelope['result']
    if result.get('isError'):
        raise RuntimeError(json.dumps(result, ensure_ascii=False))
    if 'structuredContent' in result:
        return result['structuredContent']
    texts = [c['text'] for c in result.get('content', []) if 'text' in c]
    if len(texts) == 1:
        try:
            return json.loads(texts[0])
        except ValueError:
            return {'text': texts[0]}
    return result

def save(name, value):
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / name).write_text(json.dumps(value, ensure_ascii=False, indent=2), encoding='utf-8')

def read(name):
    return json.loads((OUT / name).read_text(encoding='utf-8'))

def download_file(url, destination):
    for attempt in range(3):
        try:
            with urllib.request.urlopen(url, timeout=45) as response:
                content = response.read()
            destination.write_bytes(content)
            return
        except (OSError, TimeoutError):
            if attempt == 2:
                raise
            time.sleep(2)

def screens(value):
    found = {}
    def walk(v):
        if isinstance(v, dict):
            if '/screens/' in str(v.get('name', '')) and ('title' in v or 'htmlCode' in v or 'screenshot' in v):
                found[v['name']] = v
            for item in v.values(): walk(item)
        elif isinstance(v, list):
            for item in v: walk(item)
    walk(value)
    return list(found.values())

def brief(value):
    result = [{'name': s.get('name'), 'title': s.get('title'), 'status': s.get('screenMetadata', {}).get('status'),
               'html': bool(s.get('htmlCode')), 'image': bool(s.get('screenshot'))} for s in screens(value)]
    if result:
        print(json.dumps(result, ensure_ascii=False))
    else:
        print(json.dumps(value, ensure_ascii=False)[:6000])

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('action', choices=['create', 'theme', 'generate', 'edit', 'list', 'project', 'get', 'download', 'export-doc'])
    parser.add_argument('ids', nargs='*')
    args = parser.parse_args()
    if args.action == 'create':
        if (OUT / 'project.json').exists():
            raise RuntimeError('Project already saved; reuse it instead of creating a duplicate')
        project = call('create_project', {'title': '云脑诊疗 · 管理后台 AI 重构原型'})
        save('project.json', project)
        brief(project)
        return
    project = read('project.json')
    pid = project['name'].split('/')[-1]
    if args.action == 'theme':
        design = {'displayName': '云脑管理 · 浅色医疗管理设计系统', 'theme': {
            'colorMode': 'LIGHT', 'headlineFont': 'NOTO_SANS', 'bodyFont': 'NOTO_SANS',
            'labelFont': 'NOTO_SANS', 'roundness': 'ROUND_TWELVE', 'customColor': '#078760',
            'designMd': (OUT / 'design-system.md').read_text(encoding='utf-8')}}
        asset = call('create_design_system', {'projectId': pid, 'designSystem': design})
        save('theme-created.json', asset)
        name = asset.get('name') or asset.get('asset', {}).get('name')
        if not name:
            brief(asset)
            raise RuntimeError('Inspect design system response for asset resource name')
        applied = call('update_design_system', {'name': name, 'projectId': pid, 'designSystem': design})
        save('theme.json', {'name': name, 'result': applied})
        print('Applied', name)
    elif args.action == 'generate':
        catalog = read('prompts.json')
        selected = [p for p in catalog['pages'] if p['id'] in args.ids]
        if len(selected) != len(args.ids):
            raise RuntimeError('Unknown or duplicate page ID')
        batch = '-'.join(args.ids)
        marker = OUT / f'request-{batch}.json'
        if marker.exists():
            raise RuntimeError('Request already submitted; inspect list/get before any retry')
        for previous in OUT.glob('request-*.json'):
            record = json.loads(previous.read_text(encoding='utf-8'))
            overlap = set(record.get('pageIds', [])).intersection(args.ids)
            if overlap:
                raise RuntimeError(f'Pages {sorted(overlap)} were already submitted in {previous.name}; reconcile the server result before resubmission')
        prompt = catalog['common'] + '\n\n' + (OUT / 'design-system.md').read_text(encoding='utf-8') + '\n\n' + '\n\n'.join(
            f"页面编号 {p['id']}，标题【{p['title']}】\n{p['prompt']}" for p in selected)
        if len(selected) > 1:
            prompt += f'\n请实际生成以上 {len(selected)} 个独立桌面屏幕，每个页面单独一个screen，保持标题编号；不要合并为拼图，不要只生成第一个，不要仅返回建议或询问。'
        else:
            prompt += '\n实际生成该独立桌面屏幕，标题保留页面编号。不要仅返回文字或建议。'
        arguments = {'projectId': pid, 'prompt': prompt, 'deviceType': 'DESKTOP', 'designSystem': read('theme.json')['name']}
        save(marker.name, {'pageIds': args.ids, 'arguments': arguments, 'state': 'submitted'})
        print('Submitted:', batch, flush=True)
        try:
            result = call('generate_screen_from_text', arguments)
        except Exception as error:
            save(marker.name, {'pageIds': args.ids, 'arguments': arguments,
                              'state': 'outcome_unknown', 'errorType': type(error).__name__,
                              'nextAction': 'Query project/screens before resubmission; generation may still have completed.'})
            raise
        save(f'result-{batch}.json', result)
        brief(result)
    elif args.action == 'edit':
        if len(args.ids) != 1:
            raise RuntimeError('Pass one JSON edit specification filename relative to admin-stitch')
        spec = read(args.ids[0])
        marker = 'edit-request-' + args.ids[0]
        if (OUT / marker).exists():
            raise RuntimeError('Edit was already submitted; inspect the server result before resubmission')
        arguments = {'projectId': pid, 'selectedScreenIds': spec['screenIds'],
                     'deviceType': 'DESKTOP', 'prompt': spec['prompt']}
        save(marker, arguments)
        print('Editing:', args.ids[0], flush=True)
        result = call('edit_screens', arguments)
        save('edit-result-' + args.ids[0], result)
        brief(result)
    elif args.action == 'list':
        result = call('list_screens', {'projectId': pid}, timeout=60)
        save('screens.json', result)
        brief(result)
    elif args.action == 'project':
        result = call('get_project', {'name': project['name']}, timeout=60)
        save('project-latest.json', result)
        brief(result)
    elif args.action == 'get':
        for sid in args.ids:
            result = call('get_screen', {'name': f'projects/{pid}/screens/{sid}'}, timeout=60)
            save(f'screen-{sid}.json', result)
            brief(result)
    elif args.action == 'download':
        known = {}
        for path in OUT.glob('*.json'):
            if path.name.startswith(('result-', 'screen-', 'edit-result-')) or path.name == 'screens.json':
                for screen in screens(json.loads(path.read_text(encoding='utf-8'))):
                    known[screen['name']] = screen
        inventory = list(known.values())
        if args.ids:
            inventory = [s for s in inventory if s['name'].split('/')[-1] in args.ids]
        for s in inventory:
            sid = s['name'].split('/')[-1]
            if (OUT / f'screen-{sid}.json').exists() and all((OUT / f'{sid}{ext}').exists() for ext in ('.html', '.png', '-full.png')):
                continue
            try:
                full = call('get_screen', {'name': s['name']}, timeout=45)
                save(f'screen-{sid}.json', full)
                for field, ext in [('htmlCode', 'html'), ('screenshot', 'png')]:
                    url = full.get(field, {}).get('downloadUrl')
                    dest = OUT / f'{sid}.{ext}'
                    if url and not dest.exists():
                        download_file(url, dest)
                image_url = full.get('screenshot', {}).get('downloadUrl')
                original = OUT / f'{sid}-full.png'
                if image_url and not original.exists():
                    download_file(image_url + '=s0', original)
                print(sid, full.get('title'), flush=True)
            except (OSError, TimeoutError) as error:
                print('Download pending:', sid, type(error).__name__, flush=True)
    elif args.action == 'export-doc':
        catalog = read('prompts.json')
        parts = ['# 管理后台 AI 重构 · Stitch 原型生成稿', '',
                 '状态：已创建独立 Stitch 项目，生成结果以 results.md 清单为准。', '',
                 f'项目名称：{project["title"]}', f'项目链接：https://stitch.withgoogle.com/projects/{pid}', '',
                 '## 使用方式', '',
                 '每次生成附带完整通用设计约束及页面提示词。核心页面精做，其余页面统一组件与信息架构。',
                 '生成请求只提交一次；超时后先查询页面，避免重复生成。所有人物和业务数据均为虚构示例。', '',
                 '## 通用设计约束', '', '```text', catalog['common'],
                 (OUT / 'design-system.md').read_text(encoding='utf-8'), '```', '',
                 '## 页面清单', '', '| 编号 | 页面 |', '|---|---|']
        parts += [f'| {p["id"]} | {p["title"]} |' for p in catalog['pages']]
        for p in catalog['pages']:
            parts += ['', f'## {p["id"]} · {p["title"]}', '', '```text', p['prompt'], '```']
        parts += ['', '## 生成后验收', '',
                  '- 配色、导航、字号及虚构示例数据一致。',
                  '- AI结论包含来源、统计时间和后续操作；预测与事实区分。',
                  '- 医学知识审核前不生效；同步失败保留旧版。',
                  '- 草案与已发布、已创建状态区分；图表、抽屉无遮挡。',
                  '- 查回页面后才标记生成完成，下载和视觉核验分别记录。',
                  '- 原型为设计产物，不代表真实业务接口已经实现。', '']
        (OUT.parent / 'admin-management-stitch-prompts.md').write_text('\n'.join(parts), encoding='utf-8')
        print('Exported', len(catalog['pages']), 'page prompts')

if __name__ == '__main__':
    main()
