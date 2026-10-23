"""Authenticated local read-only smoke checks; never prints tokens, patient data or image contents."""
import argparse
import json
import hmac
import hashlib
import os
import subprocess
import time
import urllib.request
import urllib.error
from pathlib import Path
from importlib.util import spec_from_file_location, module_from_spec


def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--order-id',type=int,default=5)
    parser.add_argument('--ai-synthetic',action='store_true',help='Test deployed AI service with synthetic images, never patient images')
    parser.add_argument('--analysis-profile',choices=['HEAD_CT','CHEST_CT','ECG_12LEAD','ABDOMINAL_US'],default='ECG_12LEAD',help='Exam profile for synthetic image analysis')
    parser.add_argument('--report-synthetic',action='store_true',help='Test HEAD_CT report generation and citations using synthetic confirmed findings; does not save or adopt a patient report')
    parser.add_argument('--replay-analysis',action='store_true',help='Replay the selected order latest analysis inputs to its configured model without saving results; use only for an authorized diagnosis of that order')
    parser.add_argument('--builtin-scope',action='store_true',help='Use automatic selected-attachment scope during read-only replay instead of historical doctor-written scope')
    args=parser.parse_args()
    opener=urllib.request.build_opener(urllib.request.ProxyHandler({}))
    def call(path,body=None,token=None):
        headers={'Content-Type':'application/json'}
        if token:headers['Authorization']='Bearer '+token
        request=urllib.request.Request('http://localhost:8080'+path,data=None if body is None else json.dumps(body).encode(),headers=headers)
        with opener.open(request,timeout=30) as response: data=json.load(response)
        if data.get('code')!=200:raise RuntimeError(data.get('message','API failed'))
        return data['data']
    # Repository's documented local demo account; override for other local deployments.
    session=call('/api/doctor/login',{'username':os.getenv('EXAM_SMOKE_USERNAME','exam001'),'password':os.getenv('EXAM_SMOKE_PASSWORD','123456')})
    token=session['token']
    detail=call(f'/api/exam-order/exam-doctor/detail/{args.order_id}',token=token)
    profile=detail.get('examProfileCode')
    assert profile in ['HEAD_CT','CHEST_CT','ECG_12LEAD','ABDOMINAL_US'], 'Missing exam profile'
    tasks=call(f'/api/exam-order/exam-doctor/ai/{args.order_id}/tasks',token=token)
    attachments=call(f'/api/exam-order/attachments/list?orderId={args.order_id}',token=token)
    preview_ok=None
    if attachments:
        preview=call(f'/api/exam-order/exam-doctor/ai/{args.order_id}/attachments/{attachments[0]["id"]}/preview?page=1',token=token)
        preview_ok=preview['dataUrl'].startswith('data:image/') and preview['pageCount']>0
        assert preview_ok
    print(json.dumps({'status':'PASS','orderId':args.order_id,'profile':profile,'tasksEndpoint':'OK','taskCount':len(tasks),'previewOK':preview_ok}),flush=True)
    if args.ai_synthetic or args.report_synthetic or args.replay_analysis:
        info=json.loads(subprocess.check_output(['docker','inspect','cloudbrain-ai']))[0]
        env=dict(line.split('=',1) for line in info['Config']['Env'] if '=' in line)
        secret=env.get('INTERNAL_SIGNATURE_SECRET_CURRENT') or env.get('INTERNAL_SIGNATURE_SECRET') or 'cloudbrain-internal-demo-secret-please-change'
        def internal(path, payload):
            timestamp=str(int(time.time()))
            signature=hmac.new(secret.encode(),f'POST\n{path}\n{timestamp}'.encode(),hashlib.sha256).hexdigest()
            headers={'Content-Type':'application/json','X-Internal-Service':'inspection-service','X-Internal-Key-Id':env.get('INTERNAL_SIGNATURE_KEY_ID_CURRENT') or 'current','X-Internal-Timestamp':timestamp,'X-Internal-Signature':signature}
            req=urllib.request.Request('http://localhost:8083'+path,data=json.dumps(payload).encode(),headers=headers)
            try:
                with opener.open(req,timeout=180) as response:result=json.load(response)
            except urllib.error.HTTPError as exc:
                # Do not dump response bodies: runtime logs carry sanitized error categories.
                raise RuntimeError(f'Internal exam endpoint returned HTTP {exc.code}; check sanitized AI logs') from None
            assert result['code']==200,result.get('message')
            return result['data']
    if args.ai_synthetic:
        spec=spec_from_file_location('probe',Path(__file__).with_name('verify-exam-model.py'));probe=module_from_spec(spec);spec.loader.exec_module(probe)
        payload={'profile':args.analysis_profile,'clinicalContext':'Synthetic transport test; not a patient examination','scope':'Two solid-color test images; no medical examination images provided',
                 'images':[{'source':{'ref':f'0:{i+1}','attachmentId':0,'page':i+1,'purpose':'ORIGINAL_IMAGE','view':'unknown','organ':''},'dataUrl':probe.png(*rgb),'extractedText':''} for i,rgb in enumerate([(255,0,0),(0,0,255)])]}
        result=internal('/internal/ai/exam/analyze',payload)
        print(json.dumps({'status':'PASS','deployedAi':'actual-two-image-analysis','profile':args.analysis_profile,'findingsCount':len(result['findings']),'patientDataSent':False}))
    if args.replay_analysis:
        analysis=next(t for t in tasks if t['kind']=='ANALYSIS')
        images=[]
        for selection in analysis['selections']:
            attachment_id=selection['attachmentId']
            first=call(f'/api/exam-order/exam-doctor/ai/{args.order_id}/attachments/{attachment_id}/preview?page=1',token=token)
            pages=selection.get('pages') or list(range(1,first['pageCount']+1))
            if len(images)+len(pages)>6:
                raise RuntimeError('Read-only replay supports at most 6 selected pages; no silent truncation')
            for page in pages:
                preview=first if page==1 else call(f'/api/exam-order/exam-doctor/ai/{args.order_id}/attachments/{attachment_id}/preview?page={page}',token=token)
                images.append({'source':{'ref':f'{attachment_id}:{page}','attachmentId':attachment_id,'page':page,
                    'purpose':selection['purpose'],'view':selection.get('view',''),'organ':selection.get('organ','')},
                    'dataUrl':preview['dataUrl'],'extractedText':preview.get('extractedText','')})
        scope=analysis['scope']
        if args.builtin_scope:
            labels={'HEAD_CT':'头颅 CT','CHEST_CT':'胸部 CT','ECG_12LEAD':'十二导联心电图','ABDOMINAL_US':'腹部超声'}
            scope=f"{labels[profile]}；仅分析本次选中的{len(analysis['selections'])}个附件及所选页面，以实际显示范围为限，不代表检查完整。"
        result=internal('/internal/ai/exam/analyze',{'profile':profile,'clinicalContext':analysis['clinicalContext'],
            'scope':scope,'images':images})
        assert result['findings'], 'No candidate findings returned'
        refs={image['source']['ref'] for image in images}
        assert all(f['sourceRefs'] and set(f['sourceRefs']).issubset(refs) for f in result['findings']), 'Invalid attachment reference'
        print(json.dumps({'status':'PASS','deployedAi':'authorized-analysis-replay','profile':profile,'imageCount':len(images),
            'findingsCount':len(result['findings']),'descriptionCharacters':sum(len(f['description']) for f in result['findings']),
            'missingInformationCount':len(result['missingInformation']),'sourceReferencesValid':True,'patientDataSent':True,'patientResultSaved':False}),flush=True)
    if args.report_synthetic:
        result=internal('/internal/ai/exam/report',{
            'profile':'HEAD_CT','clinicalContext':'合成通路测试，无真实患者资料',
            'scope':'头颅CT合成所见测试，未提供完整序列、脑窗或骨窗，不用于诊断',
            'findings':[{'structure':'脑实质及中线','status':'NOT_EVALUABLE',
                         'description':'合成测试：仅选定切片，无法评价脑实质密度与中线位置；左右标记不清。',
                         'measurement':'','origin':'DOCTOR','sourceRefs':[],
                         'limitation':'无完整序列及可靠标尺，无法排除病变。'}],
            'limitations':['仅用于合成测试，无实际影像，不作诊断。']})
        assert result['ragStatus'] in ['HYBRID','KEYWORD_ONLY'], 'No knowledge retrieved; report model path was not exercised'
        assert result['impression'], 'Missing report impression'
        assert result['citations'], 'No citations returned; citation round-trip was not exercised'
        assert all(type(c['chunkId']) is int and c['source'] and c['version'] and c['excerpt'] for c in result['citations']), 'Incomplete citation metadata'
        assert not result['recommendations'], 'Synthetic case must not receive clinical recommendations'
        print(json.dumps({'status':'PASS','deployedAi':'synthetic-head-ct-report','ragStatus':result['ragStatus'],
                          'citationCount':len(result['citations']),'patientDataSent':False,'patientReportSaved':False}),flush=True)


if __name__=='__main__':main()
