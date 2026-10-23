"""Lab API checks; synthetic fixtures are removed in finally. No existing patient data sent to AI.
Default: read-only routes. --synthetic: five-profile manual workflows and isolation.
--with-model: additionally real image recognition, report and comparison of synthetic data.
"""
import argparse
import concurrent.futures
import importlib.util
import io
import json
import os
import time
import urllib.parse
import urllib.request
import uuid
from pathlib import Path

spec = importlib.util.spec_from_file_location('archive_check', Path(__file__).with_name('verify-exam-archive.py'))
helper = importlib.util.module_from_spec(spec)
spec.loader.exec_module(helper)
sql, literal, call, opener = helper.sql, helper.literal, helper.call, helper.opener
BASE = '/api/lab-order/lab-doctor/'


def wait_task(token, task):
    started = time.monotonic()
    deadline = time.monotonic() + 240
    while task['status'] in ('PENDING', 'RUNNING') and time.monotonic() < deadline:
        time.sleep(2)
        task = call(BASE + f'tasks/{task["id"]}', token)
    assert task['status'] == 'SUCCEEDED', (task['status'], task.get('error'))
    print(json.dumps({'task':task['kind'],'status':'SUCCEEDED','observedSeconds':round(time.monotonic()-started,1),'syntheticOnly':True}),flush=True)
    return task


def synthetic(token, with_model):
    marker = 'lab-smoke-' + uuid.uuid4().hex[:12]
    patient_ids, order_ids, uploads = [], [], []
    try:
        setup = f"""START TRANSACTION;
        INSERT INTO patient(username,password_hash,name,phone,enabled,created_at)
          VALUES ({literal(marker)},'not-a-login-hash','SYNTHETIC LAB TEST','00000000000',1,NOW()),
                 ({literal(marker+'-foreign')},'not-a-login-hash','SYNTHETIC LAB TEST','00000000000',1,NOW());
        SET @p=(SELECT id FROM patient WHERE username={literal(marker)});
        SET @other=(SELECT id FROM patient WHERE username={literal(marker+'-foreign')});
        SET @d=(SELECT id FROM doctor WHERE department_id IS NOT NULL LIMIT 1);
        SET @dept=(SELECT department_id FROM doctor WHERE id=@d);
        INSERT INTO registration(registration_no,patient_id,department_id,doctor_id,visit_date,status,created_at)
          VALUES ({literal(marker)},@p,@dept,@d,CURDATE(),'COMPLETED',NOW()),
                 ({literal(marker+'-foreign')},@other,@dept,@d,CURDATE(),'COMPLETED',NOW());
        SET @r=(SELECT id FROM registration WHERE registration_no={literal(marker)});
        INSERT INTO lab_order(order_no,patient_id,doctor_id,department_id,registration_id,lab_item_id,status,created_at,purpose)
          SELECT CONCAT({literal(marker)},'-',lab_profile_code,'-',n.n),@p,@d,@dept,@r,id,'PROCESSING',NOW(),'SYNTHETIC TRANSPORT TEST'
          FROM lab_item CROSS JOIN (SELECT 1 n UNION ALL SELECT 2) n WHERE lab_profile_code IS NOT NULL;
        INSERT INTO lab_order(order_no,patient_id,doctor_id,department_id,registration_id,lab_item_id,status,created_at,purpose)
          SELECT {literal(marker+'-foreign')},@other,@d,@dept,(SELECT id FROM registration WHERE registration_no={literal(marker+'-foreign')}),id,'PROCESSING',NOW(),'SYNTHETIC TEST' FROM lab_item WHERE lab_profile_code='CBC' LIMIT 1;
        SET @manual_item=(SELECT id FROM lab_item WHERE lab_profile_code IS NULL LIMIT 1);
        INSERT INTO lab_order(order_no,patient_id,doctor_id,department_id,registration_id,lab_item_id,status,created_at,purpose)
          SELECT CONCAT({literal(marker+'-manual')},'-',n.n),@p,@d,@dept,@r,@manual_item,'PROCESSING',NOW(),'SYNTHETIC MANUAL COMPARISON TEST'
          FROM (SELECT 1 n UNION ALL SELECT 2) n;
        COMMIT; SELECT @p; SELECT @other;"""
        patient_ids = [int(x) for x in sql(setup).splitlines()]
        assert len(patient_ids) == 2
        patient, other = patient_ids
        rows = sql(f'SELECT o.id,i.lab_profile_code,o.order_no FROM lab_order o JOIN lab_item i ON i.id=o.lab_item_id WHERE o.patient_id={patient} AND i.lab_profile_code IS NOT NULL ORDER BY o.id;')
        grouped = {}
        for row in rows.splitlines():
            oid, profile, no = row.split('\t');oid=int(oid);order_ids.append(oid)
            grouped.setdefault(profile, []).append(oid)
        assert len(grouped) == 5 and all(len(x) == 2 for x in grouped.values())
        foreign = int(sql(f'SELECT id FROM lab_order WHERE patient_id={other};'))
        order_ids.append(foreign)
        manual_ids = [int(row.split('\t')[0]) for row in sql(f"SELECT id,order_no FROM lab_order WHERE patient_id={patient} AND order_no LIKE '{marker}-manual-%' ORDER BY id;").splitlines()]
        assert len(manual_ids) == 2
        order_ids.extend(manual_ids)
        call(BASE+'workbench', expect_error=True)
        summaries = {}
        for profile, ids in grouped.items():
            catalog = call(BASE+'catalog/'+profile, token)
            for index, oid in enumerate(ids):
                detail = call(BASE+f'orders/{oid}', token)
                assert detail['order']['patientId'] == patient and detail['profile'] == profile
                data = detail['workspace']['data']
                i=catalog[0]
                data['sampling']={'collectedAt':f'2026-09-{index+1:02}T09:00:00','dateSource':'synthetic fixture','sampleType':'urine' if profile=='URINALYSIS' else 'blood','timing':'FASTING' if profile=='GLUCOSE' else 'UNKNOWN','method':'synthetic same method','patientVerified':True}
                data['metrics']=[{'id':'metric-1','code':i['code'],'name':i['name'],'valueType':i['valueType'],'rawValue':('negative' if index==0 else '+') if i['valueType']=='QUALITATIVE' else ('5.10' if index==0 else '5.13'),'unit':'' if i['valueType']=='QUALITATIVE' else 'test-unit','referenceText':'','lower':'','upper':'','reportedFlag':'','origin':'DOCTOR','refs':[],'reviewed':True,'unreadableReason':''}]
                data.update(verificationNote='Synthetic test only',summary='Synthetic measured result',interpretation='Synthetic workflow test, not a medical interpretation')
                draft=call(BASE+f'orders/{oid}/draft',token,{'version':0,'data':data})
                call(BASE+f'orders/{oid}/tasks',token,{'kind':'REPORT','version':draft['version']},expect_error=True)
                call(BASE+f'orders/{oid}/draft',token,{'version':0,'data':data},expect_error=True)
                confirmed=call(BASE+f'orders/{oid}/confirm',token,{'version':draft['version']})
                summaries[oid]=confirmed
                if index==0 or profile!='CBC':
                    result=call(BASE+f'orders/{oid}/complete',token,{'version':confirmed['version']})
                    assert not result['aiInterpretation']
                    call(BASE+f'orders/{oid}/complete',token,{'version':confirmed['version']},expect_error=True)
                    call(BASE+f'orders/{oid}/draft',token,{'version':confirmed['version'],'data':data},expect_error=True)
            pair=call(BASE+f'compare?previous={ids[0]}&current={ids[1]}',token)
            assert pair['differences'][0]['delta'] == (None if profile=='URINALYSIS' else '0.03')
            points=call(BASE+f'patients/{patient}/trend?profile={profile}&code={catalog[0]["code"]}',token)
            assert points and (profile!='URINALYSIS' or not any(p['plottable'] for p in points))
        assert sql(f'SELECT COUNT(*) FROM lab_ai_task WHERE order_id IN ({",".join(map(str,order_ids))});')=='0'
        before,current=grouped['CBC']
        call(BASE+f'compare?previous={before}&current={foreign}',token,expect_error=True)
        manual_versions={}
        for index, oid in enumerate(manual_ids):
            detail=call(BASE+f'orders/{oid}',token)
            data=detail['workspace']['data']
            data['sampling']={'collectedAt':f'2026-09-{index+1:02}T09:00:00','dateSource':'synthetic fixture','sampleType':'blood','timing':'UNKNOWN','method':'synthetic same method','patientVerified':True}
            data['metrics']=[{'id':'manual-metric','code':'','name':'C 反应蛋白（手工测试）','valueType':'NUMERIC','rawValue':('5.10' if index==0 else '5.13'),'unit':'mg/L','referenceText':'synthetic fixture','lower':'','upper':'','reportedFlag':'','origin':'DOCTOR','refs':[],'reviewed':True,'unreadableReason':''}]
            data.update(verificationNote='Synthetic manual comparison only',summary='Synthetic manual measured result',interpretation='Synthetic manual comparison, not a medical interpretation')
            draft=call(BASE+f'orders/{oid}/draft',token,{'version':0,'data':data})
            confirmed=call(BASE+f'orders/{oid}/confirm',token,{'version':draft['version']})
            manual_versions[oid]=confirmed['version']
            call(BASE+f'orders/{oid}/complete',token,{'version':confirmed['version']})
        manual_pair=call(BASE+f'compare?previous={manual_ids[0]}&current={manual_ids[1]}',token)
        assert manual_pair['previous']['profile'] is None and manual_pair['differences'][0]['delta']=='0.03'
        manual_item=manual_pair['current']['order']['itemName']
        manual_points=call(BASE+f'patients/{patient}/trend?itemName={urllib.parse.quote(manual_item)}&metricName='+urllib.parse.quote('C 反应蛋白（手工测试）'),token)
        assert len(manual_points)==2 and all(p['plottable'] for p in manual_points)
        call(BASE+f'orders/{manual_ids[1]}/tasks',token,{'kind':'COMPARISON','version':manual_versions[manual_ids[1]],'previousOrderId':manual_ids[0],'codes':[''],'correspondenceConfirmed':True},expect_error=True)
        if with_model:
            from PIL import Image, ImageDraw, ImageFont
            Image.init()
            image=Image.new('RGB',(1200,700),'white');draw=ImageDraw.Draw(image)
            font=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',30)
            draw.multiline_text((40,40),'SYNTHETIC LAB TEST - CBC\nSYNTHETIC TRANSPORT TEST ONLY\nPatient: SYNTHETIC LAB TEST\nCollected: 2026-09-02 09:00\nSpecimen: blood\nWBC     5.13     10^9/L\nReference range: NOT PROVIDED\nMethod: synthetic same method',(0,0,0),font=font,spacing=24)
            output=io.BytesIO();image.save(output,format='PNG');raw=output.getvalue()
            signed=call(BASE+f'orders/{current}/attachments',token,{'originalName':marker+'.png','mimeType':'image/png','sizeBytes':len(raw)})
            aid=signed['attachmentId'];uploads.append((current,aid))
            with opener.open(urllib.request.Request(signed['uploadUrl'],data=raw,method='PUT',headers={'Content-Type':'image/png'}),timeout=30) as response:assert response.status==200
            call(BASE+f'orders/{current}/attachments/{aid}/confirm',token,{})
            call(BASE+f'orders/{foreign}/attachments/{aid}/preview',token,expect_error=True)
            preview=call(BASE+f'orders/{current}/attachments/{aid}/preview',token)
            assert preview['page']==1 and preview['dataUrl'].startswith('data:image/')
            pdf=io.BytesIO();image.save(pdf,format='PDF',save_all=True,append_images=[image]*24)
            pdf_raw=pdf.getvalue();pdf_signed=call(BASE+f'orders/{current}/attachments',token,{'originalName':marker+'.pdf','mimeType':'application/pdf','sizeBytes':len(pdf_raw)})
            pdf_id=pdf_signed['attachmentId'];uploads.append((current,pdf_id))
            with opener.open(urllib.request.Request(pdf_signed['uploadUrl'],data=pdf_raw,method='PUT',headers={'Content-Type':'application/pdf'}),timeout=30) as response:assert response.status==200
            call(BASE+f'orders/{current}/attachments/{pdf_id}/confirm',token,{})
            pdf_preview=call(BASE+f'orders/{current}/attachments/{pdf_id}/preview?page=2',token)
            assert pdf_preview['page']==2 and pdf_preview['pageCount']==25
            w=call(BASE+f'orders/{current}',token)['workspace']
            call(BASE+f'orders/{current}/tasks',token,{'kind':'ANALYSIS','version':w['version'],'selections':[{'attachmentId':pdf_id,'pages':list(range(1,26)),'purpose':'EXISTING_REPORT','view':'','organ':''}]},expect_error=True)
            selection={'attachmentId':aid,'pages':[1],'purpose':'EXISTING_REPORT','view':'','organ':''}
            a=wait_task(token,call(BASE+f'orders/{current}/tasks',token,{'kind':'ANALYSIS','version':w['version'],'selections':[selection]}))
            assert any(x['rawValue']=='5.13' and x['refs']==[f'{aid}:1'] for x in a['result']['metrics']),a['result']
            w=call(BASE+f'orders/{current}',token)['workspace']
            # Explicit simulated physician verification, independent of candidate wording.
            w['data']['metrics'][0].update(unit='10^9/L',origin='REPORT',refs=[f'{aid}:1'])
            w=call(BASE+f'orders/{current}/draft',token,{'version':w['version'],'data':w['data']})
            w=call(BASE+f'orders/{current}/confirm',token,{'version':w['version']})
            report=wait_task(token,call(BASE+f'orders/{current}/tasks',token,{'kind':'REPORT','version':w['version']}))
            assert set(report['result']['citationIds'])=={x['chunkId'] for x in report['result']['citations']}
            call(BASE+f'tasks/{report["id"]}/apply',token,{'version':report['version']},expect_error=True)
            report=call(BASE+f'tasks/{report["id"]}/confirm',token,{'version':report['version']})
            adopted=call(BASE+f'tasks/{report["id"]}/apply',token,{'version':report['version']})
            assert adopted==call(BASE+f'tasks/{report["id"]}/apply',token,{'version':report['version']})
            # Difference units must match; use original test unit for a final comparison.
            w['data']['metrics'][0]['unit']='test-unit'
            w=call(BASE+f'orders/{current}/draft',token,{'version':w['version'],'data':w['data']})
            call(BASE+f'tasks/{report["id"]}/apply',token,{'version':report['version']},expect_error=True)
            w=call(BASE+f'orders/{current}/confirm',token,{'version':w['version']})
            request={'kind':'COMPARISON','version':w['version'],'previousOrderId':before,'codes':['WBC'],'correspondenceConfirmed':True}
            call(BASE+f'orders/{current}/tasks',token,{**request,'correspondenceConfirmed':False},expect_error=True)
            comparison=wait_task(token,call(BASE+f'orders/{current}/tasks',token,request))
            comparison=call(BASE+f'tasks/{comparison["id"]}/confirm',token,{'version':comparison['version'],'changes':comparison['result']['changes']})
            applied=call(BASE+f'tasks/{comparison["id"]}/apply',token,{'version':comparison['version']})
            w['data']['interpretation']+='\n'+applied['text']
            w=call(BASE+f'orders/{current}/draft',token,{'version':w['version'],'data':w['data']})
            body={'version':w['version'],'acceptedComparisonId':applied['taskId'],'comparisonVersion':applied['version']}
            summaries[current]=w
        else:
            body={'version':summaries[current]['version']}
        def submit():
            try: return call(BASE+f'orders/{current}/complete',token,body)
            except RuntimeError: return None
        with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool: outcomes=list(pool.map(lambda _:submit(),range(2)))
        assert sum(x is not None for x in outcomes)==1, 'Concurrent completion must succeed exactly once'
        archived=call(BASE+f'patients/{patient}/results?days=0',token)
        assert archived['total']==12 and all(x['structured'] for x in archived['items'])
        assert any(x['comparisonMode']=='MANUAL' for x in archived['items'])
        print(json.dumps({'status':'PASS','profiles':5,'archivedReports':12,'manualComparison':'PASS','manualNoAi':True,'staleVersionsRejected':True,'concurrentCompletion':'exactly once','realModels':with_model,'existingPatientDataSent':False}),flush=True)
    finally:
        if patient_ids:
            patient,other=patient_ids
            assert sql(f'SELECT username FROM patient WHERE id={patient};')==marker
            oid_list=','.join(map(str,order_ids))
            if oid_list:
                sql(f"UPDATE lab_ai_task SET status='CANCELLED' WHERE order_id IN ({oid_list}) AND status IN ('PENDING','RUNNING');")
                sql(f"UPDATE lab_order SET status='PROCESSING' WHERE id IN ({oid_list});")
                for oid,aid in uploads:
                    call(BASE+f'orders/{oid}/attachments/{aid}',token,method='DELETE')
                sql(f'DELETE FROM lab_ai_task WHERE order_id IN ({oid_list}); DELETE FROM lab_workspace WHERE order_id IN ({oid_list});')
            sql(f"""START TRANSACTION;
            DELETE FROM lab_attachment WHERE patient_id IN ({patient},{other});
            DELETE FROM lab_result WHERE patient_id IN ({patient},{other});
            DELETE FROM lab_order WHERE patient_id IN ({patient},{other});
            DELETE FROM notification_message WHERE receiver_type='PATIENT' AND receiver_id IN ({patient},{other});
            DELETE FROM registration WHERE patient_id IN ({patient},{other});
            DELETE FROM patient WHERE id IN ({patient},{other}); COMMIT;""")
            print(json.dumps({'syntheticFixtureCleanup':'complete'}),flush=True)


def main():
    parser=argparse.ArgumentParser();parser.add_argument('--synthetic',action='store_true');parser.add_argument('--with-model',action='store_true');args=parser.parse_args()
    token=call('/api/doctor/login',body={'username':os.getenv('LAB_SMOKE_USERNAME','lab001'),'password':os.getenv('LAB_SMOKE_PASSWORD','123456')})['token']
    for status in ['ALL','PENDING','PROCESSING','COMPLETED']:
        page=call(BASE+'workbench?status='+status,token)
        assert page['orders']['total']==page['counts'][status], 'Count/list mismatch'
    patients=call(BASE+'patients',token)
    for p in patients['items'][:1]:call(BASE+f'patients/{p["id"]}/results?days=0',token)
    # Also exercise the exact frontend proxy, keeping credentials out of logs.
    frontend_base=os.getenv('LAB_FRONTEND_BASE','http://localhost:5174').rstrip('/')
    req=urllib.request.Request(frontend_base+BASE+'workbench?status=PENDING&keyword=&page=0&size=20',headers={'Authorization':'Bearer '+token})
    with opener.open(req,timeout=30) as response:assert response.status==200 and json.load(response)['code']==200
    print(json.dumps({'readEndpoints':'PASS','frontendProxy':'HTTP 200','existingPatientDataPrinted':False}),flush=True)
    if args.synthetic or args.with_model:synthetic(token,args.with_model)


if __name__=='__main__':main()
