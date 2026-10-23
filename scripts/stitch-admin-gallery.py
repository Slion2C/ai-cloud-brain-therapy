"""Build a local review index from verified Stitch MCP screen records."""
import html
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / 'docs/design/admin-stitch'

def read(path):
    return json.loads(path.read_text(encoding='utf-8'))

def main():
    catalog = read(BASE / 'prompts.json')['pages']
    project = read(BASE / 'project.json')
    url = 'https://stitch.withgoogle.com/' + project['name']
    known = {}
    for path in sorted(BASE.glob('screen-*.json'), key=lambda p: p.stat().st_mtime):
        screen = read(path)
        match = re.match(r'\s*(\d{2})', screen.get('title', ''))
        if match:
            known[match[1]] = screen
    submitted = set()
    for path in BASE.glob('request-*.json'):
        submitted.update(read(path).get('pageIds', []))
    rows, cards = [], []
    for page in catalog:
        number, title = page['id'], page['title']
        screen = known.get(number)
        state = '尚未提交'
        sid, links, preview = '', '', '<div class="placeholder">等待生成</div>'
        if screen:
            sid = screen['name'].split('/')[-1]
            assets = [(f'{sid}-full.png', '高清图'), (f'{sid}.html', 'HTML')]
            links = ' · '.join(f'[{label}]({name})' for name, label in assets if (BASE / name).exists())
            state = '已查回并下载' if len([1 for name, _ in assets if (BASE / name).exists()]) == 2 else '已查回，附件待下载'
            if (BASE / f'{sid}-full.png').exists():
                preview = f'<a href="{sid}-full.png"><img loading="lazy" src="{sid}-full.png" alt="{html.escape(title)}原型"></a>'
        elif number in submitted:
            state = '已提交，结果待查回'
        rows.append(f'| {number} | {title} | {state} | {sid or "—"} | {links or "—"} |')
        file_links = ''
        if sid:
            file_links = f'<a href="{sid}-full.png">高清预览</a> <a href="{sid}.html" target="_blank" rel="noopener">原始 HTML</a>'
        cards.append(f'<article><div class="caption"><b>{number} {html.escape(title)}</b><span>{state}</span></div>{preview}<div class="links">{file_links}</div></article>')
    verified, pending = len(known), len(submitted - set(known))
    summary = f'34 个页面：{verified} 页已查回，{pending} 页已提交待查回，{34-verified-pending} 页尚未提交。'
    doc = ['# 管理后台 Stitch 原型生成结果', '', f'[打开 Stitch 项目]({url}) · [本地预览目录](index.html)', '',
           summary, '', '“已查回”表示 get_screen 已返回页面和附件信息；不等于真实业务接入或全部交互已实现。', '',
           '| 编号 | 页面 | 生成状态 | Screen ID | 附件 |', '|---|---|---|---|---|', *rows, '',
           '## 核验说明', '',
           '- 全部使用虚构示例数据，保留云端生成的原始 HTML 和预览图。',
           '- 原始 HTML 引用外部字体和样式资源，离线时优先查看本地 PNG。',
           '- 视觉及业务文案修订记录见 [review-notes.md](review-notes.md)。',
           '- 云端生成连接中断不代表生成失败；已有请求不得直接重试。',
           '- 页面编号唯一，生成新版本时该目录选择最近下载的对应编号记录。', '']
    (BASE / 'results.md').write_text('\n'.join(doc), encoding='utf-8')
    document = '''<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>云脑管理 · Stitch 原型目录</title><style>
    *{box-sizing:border-box}body{margin:0;background:#f3f7f5;color:#182b24;font:14px/1.6 system-ui,'Microsoft YaHei',sans-serif}header{padding:32px 36px;background:white;border-bottom:1px solid #dfe8e2}h1{font-size:26px;margin:0 0 8px}p{color:#64756c;margin:8px 0}a{color:#078760;text-decoration:none}main{padding:24px 36px;display:grid;grid-template-columns:repeat(auto-fit,minmax(330px,1fr));gap:24px}article{background:white;border:1px solid #dfe8e2;border-radius:12px;overflow:hidden}.caption{padding:16px;display:flex;justify-content:space-between;gap:8px}.caption span{font-size:12px;color:#64756c}article img{width:100%;height:280px;object-fit:contain;object-position:top;background:#edf3ef}.placeholder{height:280px;display:grid;place-items:center;background:#edf3ef;color:#64756c}.links{padding:12px 16px;display:flex;gap:18px}footer{padding:24px 36px;color:#64756c}</style>'''
    document += f'<header><h1>云脑管理 · 页面原型目录</h1><p>{summary}</p><a href="{url}" target="_blank" rel="noopener">打开 Stitch 项目 ↗</a><p>这是已生成屏幕的预览目录。页面内操作是否可交互，以 Stitch 实际产物为准；尚未接入真实业务。</p></header><main>{"".join(cards)}</main><footer>设计原型 · 数据均为虚构示例</footer></html>'
    (BASE / 'index.html').write_text(document, encoding='utf-8')
    (BASE / 'manifest.json').write_text(json.dumps({'projectUrl': url, 'verified': verified, 'pending': pending,
        'pages': [{'pageId': k, 'screenId': v['name'].split('/')[-1], 'title': v.get('title')} for k, v in sorted(known.items())]}, ensure_ascii=False, indent=2), encoding='utf-8')
    print(summary)

if __name__ == '__main__':
    import sys
    sys.stdout.reconfigure(encoding='utf-8')
    main()
