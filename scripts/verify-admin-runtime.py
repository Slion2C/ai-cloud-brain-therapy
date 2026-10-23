"""Authenticated deployment verification. No patient records or credentials are printed.

--configure enables the five management explanation scenes.
--seed-guide imports a nonclinical operator guide and enables its daily internal update source.
Task workflow uses a uniquely labelled deployment-only fixture and removes its own rows afterwards.
"""
import argparse
import json
import os
import subprocess
import time
import urllib.request
import urllib.error
import uuid
from datetime import date,timedelta,datetime
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]


def sql(query):
    return subprocess.check_output(['docker','exec','-i','cloudbrain-mysql','sh','-c',
        'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -B "$MYSQL_DATABASE"'],input=query.encode()).decode()


def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--base-url',default='http://127.0.0.1:4000')
    parser.add_argument('--configure',action='store_true')
    parser.add_argument('--seed-guide',action='store_true')
    args=parser.parse_args()
    opener=urllib.request.build_opener(urllib.request.ProxyHandler({}))
    token=None
    result={'checkedAt':datetime.now().isoformat(),'baseUrl':args.base_url,'checks':{}}

    def call(path,body=None,raw=None,content_type='application/json'):
        headers={'Content-Type':content_type}
        if token:headers['Authorization']='Bearer '+token
        payload=raw if raw is not None else (json.dumps(body,ensure_ascii=False).encode() if body is not None else None)
        request=urllib.request.Request(args.base_url+path,data=payload,headers=headers)
        try:
            with opener.open(request,timeout=125) as response:data=json.load(response)
        except urllib.error.HTTPError as e:
            raise RuntimeError(f'{path}: HTTP {e.code}') from None
        if data.get('code')!=200:
            raise RuntimeError(f'{path}: {data.get("message","request failed")}')
        return data['data']

    try:
        call('/api/admin/intelligence/scenes')
        raise AssertionError('Unauthenticated access should be denied')
    except RuntimeError as e:
        if 'HTTP 401' not in str(e) and 'HTTP 403' not in str(e):raise
    result['checks']['unauthenticatedDenied']=True
    session=call('/api/admin/login',{'username':os.getenv('ADMIN_SMOKE_USERNAME','admin'),'password':os.getenv('ADMIN_SMOKE_PASSWORD','admin123')})
    token=session['token']
    result['checks']['login']=True
    scenes=call('/api/admin/intelligence/scenes')
    if args.configure:
        for scene in scenes:
            if not scene['enabled']:
                scene['enabled']=True
                call('/api/admin/intelligence/scenes',scene)
    result['checks']['enabledScenes']=[s['scene'] for s in call('/api/admin/intelligence/scenes') if s['enabled']]
    start=(date.today()-timedelta(days=180)).isoformat();end=date.today().isoformat()
    scopes={s:{'scene':s,'startDate':start,'endDate':end} for s in ['OVERVIEW','SCHEDULES','DRUGS','PRESCRIPTIONS','VISITS']}
    for name,scope in scopes.items():
        report=call('/api/admin/intelligence/report',scope)
        assert report['startDate']==start and report['endDate']==end and report['scene']==name
        result['checks'][name]={'factsAvailable':bool(report['facts']),'suggestions':len(report['insights'])}
    explanation=call('/api/admin/intelligence/explain',{'scope':scopes['OVERVIEW'],'question':'部署验证：请用两句话说明当前聚合统计中的一个事实和一个数据局限，不给出患者诊疗建议。'})
    result['checks']['realModel']={'status':explanation['status'],'modelUsed':explanation['modelUsed'],'model':explanation.get('model'),'responseCharacters':len(explanation.get('text') or '')}
    if not explanation['modelUsed']:raise RuntimeError('Real model explanation is unavailable')
    print('Verified reports and real model',flush=True)

    fixture='deploy-'+str(uuid.uuid4());task_id=None
    try:
        sql(f"INSERT INTO admin_insight(id,scene,title,evidence,action_path,decision,created_at,updated_at) VALUES('{fixture}','OVERVIEW','部署验收任务（非业务任务）','仅验证任务接口与持久化，不代表真实业务已处理','/','PENDING',NOW(),NOW());")
        admins=call('/api/admin/users/admins');owner=next(a for a in admins if a['enabled'])
        payload={'insightId':fixture,'ownerId':owner['adminAccountId'],'dueDate':end}
        task=call('/api/admin/intelligence/tasks',payload);task_id=task['id']
        assert call('/api/admin/intelligence/tasks',payload)['id']==task_id
        for version,state in enumerate(['IN_PROGRESS','REVIEW','COMPLETED']):
            call(f'/api/admin/intelligence/tasks/{task_id}/transition',{'version':version,'status':state,'note':'部署验收：验证状态流转，无真实业务操作'})
        events=call(f'/api/admin/intelligence/tasks/{task_id}/events')
        assert len(events)==4
        result['checks']['taskWorkflow']={'idempotent':True,'auditEvents':len(events),'completed':True}
    finally:
        sql(f"START TRANSACTION; DELETE FROM admin_task_event WHERE task_id IN (SELECT id FROM admin_management_task WHERE insight_id='{fixture}'); DELETE FROM admin_management_task WHERE insight_id='{fixture}'; DELETE FROM admin_insight WHERE id='{fixture}'; COMMIT;")

    if args.seed_guide:
        title='AI 管理后台操作规范'
        docs=call('/api/admin/rag-documents')
        document=next((d for d in docs if d['title']==title),None)
        if document is None:
            boundary='----admin-guide-'+uuid.uuid4().hex
            fields={'title':title,'scene':'MANAGEMENT','docType':'WORKFLOW_POLICY','source':'项目内管理操作规范，2026-09-22','version':'v1','keywords':'管理后台;运营;任务;知识更新;非临床'}
            chunks=[]
            for key,value in fields.items():
                chunks.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"\r\n\r\n{value}\r\n'.encode())
            chunks.append(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="admin-operator-guide.md"\r\nContent-Type: text/markdown\r\n\r\n'.encode())
            chunks.append((ROOT/'docs/admin-management-operator-guide.md').read_bytes())
            chunks.append(f'\r\n--{boundary}--\r\n'.encode())
            document=call('/api/admin/rag-documents/upload',raw=b''.join(chunks),content_type='multipart/form-data; boundary='+boundary)
        updates=call('/api/admin/intelligence/knowledge-updates')
        source=next((s for s in updates['sources'] if s['kind']=='INTERNAL' and s['sourceKey']==str(document['documentId'])),None)
        if source is None:
            call('/api/admin/intelligence/knowledge-updates/sources',{'title':title,'kind':'INTERNAL','sourceKey':str(document['documentId']),'category':'OPERATIONS','enabled':True,'autoPublish':True,'intervalHours':24})
            updates=call('/api/admin/intelligence/knowledge-updates')
            source=next(s for s in updates['sources'] if s['kind']=='INTERNAL' and s['sourceKey']==str(document['documentId']))
        call(f'/api/admin/intelligence/knowledge-updates/sources/{source["id"]}/check',{})
        updates=call('/api/admin/intelligence/knowledge-updates')
        candidate=next(c for c in updates['candidates'] if c['sourceId']==source['id'])
        result['checks']['knowledgeUpdate']={'documentId':document['documentId'],'enabled':source['enabled'],'intervalHours':source['intervalHours'],'status':candidate['status'],'modelUsed':bool(candidate['modelUsed'])}
        assert candidate['modelUsed'] and candidate['status']=='PUBLISHED','Knowledge model/index unavailable'
        before=len([c for c in updates['candidates'] if c['sourceId']==source['id']])
        call(f'/api/admin/intelligence/knowledge-updates/sources/{source["id"]}/check',{})
        after=call('/api/admin/intelligence/knowledge-updates')
        assert len([c for c in after['candidates'] if c['sourceId']==source['id']])==before
        result['checks']['knowledgeUpdate']['deduplicated']=True

    monitoring=call(f'/api/admin/intelligence/monitoring?startDate={end}&endDate={end}&scene=ADMIN_OVERVIEW')
    assert monitoring['realCount']>=1
    result['checks']['monitoring']={'realCount':monitoring['realCount'],'mockCount':monitoring['mockCount']}
    outcome=call('/api/admin/intelligence/outcomes')
    result['checks']['outcomes']={'available':True,'taskCount':outcome['tasks']}
    result['passed']=True
    output=ROOT/'artifacts/admin-deploy/runtime-verification.json';output.parent.mkdir(parents=True,exist_ok=True)
    output.write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps(result,ensure_ascii=False,indent=2),flush=True)


if __name__=='__main__':main()
