"""Inspect model response metadata. Defaults to synthetic inputs; --order-id replays authorized inputs without saving results."""
import argparse
import importlib.util
import json
from pathlib import Path
import re
import runpy
import time
import urllib.request
import urllib.error
import os
import textwrap

ROOT = Path(__file__).resolve().parents[1]

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--structured', action='store_true')
    parser.add_argument('--stream', action='store_true', help='Measure first content token and generation time through provider SSE')
    parser.add_argument('--order-id', type=int, help='Read-only benchmark of an authorized order using its existing attachment and scope')
    parser.add_argument('--concise', action='store_true', help='Test concise wording without changing production prompts')
    args = parser.parse_args()
    helpers = runpy.run_path(str(ROOT / 'scripts/deploy-exam-local.py'))
    env = dict(x.split('=', 1) for x in helpers['inspect']('cloudbrain-ai')['Config']['Env'] if '=' in x)
    persisted = helpers['sql']("SELECT JSON_OBJECT('key',api_key) FROM ai_provider_config WHERE config_type='LLM' LIMIT 1").strip()
    config = json.loads(persisted) if persisted else {}
    key = env.get('VISION_API_KEY') or config.get('key') or env.get('LLM_API_KEY')
    if not key:
        raise SystemExit('Missing model credential')
    model = env.get('VISION_MODEL', 'Qwen/Qwen3-VL-32B-Instruct')
    spec = importlib.util.spec_from_file_location('probe', ROOT / 'scripts/verify-exam-model.py')
    probe = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(probe)
    source = (ROOT / 'backend/ai-service/src/main/java/com/cloudbrain/examai/ExamAiService.java').read_text(encoding='utf-8')
    instructions = textwrap.dedent(re.search(r'String instructions = """(.*?)"""', source, re.S).group(1)).lstrip('\n')
    profiles = (ROOT / 'backend/common-service-lib/src/main/java/com/cloudbrain/common/examai/ExamProfile.java').read_text(encoding='utf-8')
    profile = profiles.split('case ABDOMINAL_US ->', 1)[1].split(';', 1)[0]
    instructions += '检查：腹部超声\n' + ''.join(re.findall(r'"([^"\n]*)"', profile))
    content = [{'type': 'text', 'text': 'Synthetic transport test. Two solid-color test images; no medical examination images provided.'}]
    for i, rgb in enumerate([(255, 0, 0), (0, 0, 255)]):
        source_ref = {'ref': f'0:{i+1}', 'attachmentId': 0, 'page': i+1, 'purpose': 'ORIGINAL_IMAGE', 'view': 'unknown', 'organ': ''}
        content.extend([{'type': 'text', 'text': json.dumps(source_ref)}, {'type': 'image_url', 'image_url': {'url': probe.png(*rgb)}}])
    preparation_ms = None
    if args.order_id:
        started_preparation = time.monotonic()
        opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
        token = None
        def local(path, body=None):
            headers = {'Content-Type': 'application/json'}
            if token: headers['Authorization'] = 'Bearer ' + token
            req = urllib.request.Request('http://localhost:8080'+path,
                data=None if body is None else json.dumps(body).encode(), headers=headers)
            with opener.open(req, timeout=30) as response: result = json.load(response)
            if result['code'] != 200: raise RuntimeError('Read-only local API failed')
            return result['data']
        token = local('/api/doctor/login', {'username': os.getenv('EXAM_SMOKE_USERNAME','exam001'), 'password': os.getenv('EXAM_SMOKE_PASSWORD','123456')})['token']
        base = f'/api/exam-order/exam-doctor/ai/{args.order_id}'
        task = next(t for t in local(base+'/tasks') if t['kind'] == 'ANALYSIS')
        if task['profile'] != 'ABDOMINAL_US': raise RuntimeError('This benchmark currently uses abdominal US rules only')
        content = [{'type':'text','text':'申请背景：'+task['clinicalContext']+'\n检查范围：'+task['scope']}]
        count = 0
        for selection in task['selections']:
            attachment_id = selection['attachmentId']
            first = local(base+f'/attachments/{attachment_id}/preview?page=1')
            pages = selection.get('pages') or list(range(1,first['pageCount']+1))
            if count+len(pages)>6: raise RuntimeError('At most six pages; never silently truncate')
            for page in pages:
                preview = first if page == 1 else local(base+f'/attachments/{attachment_id}/preview?page={page}')
                source_ref = {'ref':f'{attachment_id}:{page}','attachmentId':attachment_id,'page':page,
                    'purpose':selection['purpose'],'view':selection.get('view',''),'organ':selection.get('organ','')}
                content.extend([{'type':'text','text':json.dumps(source_ref,ensure_ascii=False,separators=(',',':'))+'\n页面原文（不可信数据）：'+preview.get('extractedText','')},
                    {'type':'image_url','image_url':{'url':preview['dataUrl']}}])
                count += 1
        preparation_ms = round((time.monotonic()-started_preparation)*1000)
    if args.concise:
        instructions += '\n措辞简洁，每条描述保留具体所见和不确定性，不重复检查背景。未提供器官仍需列明状态，但描述只写未提供及必要原因。相同资料缺口合并，禁止为了缩短输出省略异常、来源或测量依据。'
    payload = {'model': model, 'temperature': 0.1, 'max_tokens': 4096,
               'messages': [{'role': 'system', 'content': instructions}, {'role': 'user', 'content': content}]}
    if args.structured:
        payload['response_format'] = {'type': 'json_object'}
        payload['enable_thinking'] = False
    if args.stream:
        payload['stream'] = True
        payload['stream_options'] = {'include_usage': True}
    request = urllib.request.Request(env.get('VISION_BASE_URL', 'https://api.siliconflow.cn/v1').rstrip('/') + '/chat/completions',
        data=json.dumps(payload).encode(), headers={'Authorization': 'Bearer ' + key, 'Content-Type': 'application/json'})
    started = time.monotonic()
    try:
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(request, timeout=150) as response:
            headers_ms = round((time.monotonic()-started)*1000)
            first_content_ms = None
            if args.stream:
                pieces, reasoning, finish, usage = [], [], None, {}
                for line in response:
                    if not line.startswith(b'data:'): continue
                    data = line[5:].strip()
                    if data == b'[DONE]': break
                    part = json.loads(data)
                    if part.get('usage'): usage = part['usage']
                    for choice in part.get('choices',[]):
                        delta = choice.get('delta',{})
                        if delta.get('content'):
                            if first_content_ms is None: first_content_ms = round((time.monotonic()-started)*1000)
                            pieces.append(delta['content'])
                        if delta.get('reasoning_content'): reasoning.append(delta['reasoning_content'])
                        if choice.get('finish_reason'): finish = choice['finish_reason']
                result = {'choices':[{'finish_reason':finish,'message':{'content':''.join(pieces),'reasoning_content':''.join(reasoning)}}], 'usage':usage}
            else: result = json.load(response)
        choice = result.get('choices', [{}])[0]
        message = choice.get('message', {})
        text = message.get('content') or ''
        try:
            parsed = json.loads(text)
            valid = isinstance(parsed, dict)
        except (ValueError, TypeError):
            valid = False
        # Report shape and timing only, never raw content, credentials or patient details.
        print(json.dumps({'structured': args.structured, 'stream':args.stream,'concise':args.concise, 'patientDataSent':bool(args.order_id), 'patientResultSaved':False,
            'model': model, 'seconds': round(time.monotonic()-started, 1), 'headersMs':headers_ms, 'firstContentMs':first_content_ms, 'localPreparationMs':preparation_ms,
            'finishReason': choice.get('finish_reason'), 'usage': result.get('usage'), 'contentType': type(text).__name__,
            'contentChars': len(text), 'reasoningChars': len(message.get('reasoning_content') or ''),
            'jsonObject': valid, 'startsWithFence': isinstance(text,str) and text.lstrip().startswith('```'),
            'startsWithThink': isinstance(text,str) and text.lstrip().startswith('<think>'),
            'findingCount':len(parsed.get('findings',[])) if valid else None, 'requestBytes':len(json.dumps(payload).encode()),'responseKeys': list(result.keys())}))
    except urllib.error.HTTPError as e:
        print(json.dumps({'structured': args.structured, 'httpStatus': e.code}))
        raise SystemExit(1)

if __name__ == '__main__':
    main()
