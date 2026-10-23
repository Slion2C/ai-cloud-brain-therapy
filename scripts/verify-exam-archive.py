"""Local archive smoke/E2E checks. Prints no credentials or existing patient content.

Default is read-only. --synthetic-workflow creates a dedicated temporary patient and
two pure-colour image fixtures, calls the configured model, and removes only those
fixtures afterward. It never sends existing patient images to a model.
"""
import argparse
import base64
import importlib.util
import json
import os
import re
import subprocess
import time
import urllib.error
import urllib.request
import uuid
from pathlib import Path

BASE = '/api/exam-order/exam-doctor/archive/'
opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))


def sql(query):
    return subprocess.check_output(['docker', 'exec', '-i', 'cloudbrain-mysql', 'sh', '-c',
        'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -B "$MYSQL_DATABASE"'], input=query.encode()).decode().strip()


def literal(value):
    return "(CONVERT(0x" + value.encode().hex() + " USING utf8mb4) COLLATE utf8mb4_unicode_ci)"


def call(path, token=None, body=None, method=None, expect_error=False):
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    request = urllib.request.Request('http://localhost:8080' + path,
        data=None if body is None else json.dumps(body).encode(), headers=headers, method=method)
    try:
        with opener.open(request, timeout=40) as response:
            data = json.load(response)
    except urllib.error.HTTPError as error:
        if expect_error and error.code in (400, 401, 403, 404):
            return None
        raise RuntimeError(f'Endpoint {path.split("?")[0]} returned HTTP {error.code}') from None
    if expect_error:
        assert data.get('code') != 200, 'An invalid action was accepted'
        return None
    if data.get('code') != 200:
        raise RuntimeError(data.get('message', 'API failure'))
    return data['data']


def synthetic(token):
    marker = 'archive-smoke-' + uuid.uuid4().hex[:12]
    patient_id = None
    order_ids = []
    uploads = []
    task_id = None
    spec = importlib.util.spec_from_file_location('synthetic_image', Path(__file__).with_name('verify-exam-model.py'))
    image = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(image)
    try:
        setup = f"""
        START TRANSACTION;
        INSERT INTO patient(username,password_hash,name,phone,enabled,created_at)
          VALUES ({literal(marker)},'not-a-login-hash',{literal('影像档案合成通路测试')},'00000000000',1,NOW());
        SET @p=LAST_INSERT_ID(); SET @d=(SELECT id FROM doctor WHERE department_id IS NOT NULL LIMIT 1);
        SET @dept=(SELECT department_id FROM doctor WHERE id=@d);
        INSERT INTO registration(registration_no,patient_id,department_id,doctor_id,visit_date,status,created_at)
          VALUES ({literal(marker)},@p,@dept,@d,CURDATE(),'COMPLETED',NOW());
        SET @r=LAST_INSERT_ID(); SET @item=(SELECT id FROM exam_item WHERE exam_profile_code='HEAD_CT' LIMIT 1);
        INSERT INTO exam_order(order_no,patient_id,doctor_id,department_id,registration_id,exam_item_id,status,created_at,purpose)
          VALUES ({literal(marker+'-before')},@p,@d,@dept,@r,@item,'PROCESSING',NOW(),'SYNTHETIC TRANSPORT TEST'),
                 ({literal(marker+'-current')},@p,@d,@dept,@r,@item,'PROCESSING',NOW(),'SYNTHETIC TRANSPORT TEST');
        COMMIT;
        SELECT @p; SELECT id FROM exam_order WHERE patient_id=@p ORDER BY id;
        """
        ids = [int(v) for v in sql(setup).splitlines()]
        assert len(ids) == 3
        patient_id, *order_ids = ids
        previous, current = order_ids
        for index, order_id in enumerate(order_ids):
            raw = base64.b64decode(image.png(*( (255,0,0) if index == 0 else (0,0,255) )).split(',')[1])
            signed = call('/api/exam-order/attachments/presign', token, {
                'orderId':order_id, 'originalName':marker+f'-{index}.png', 'mimeType':'image/png',
                'sizeBytes':len(raw), 'fileType':'IMAGE', 'description':'Synthetic solid-colour transport test, not medical imaging'})
            uploads.append((signed['attachmentId'], signed['objectKey']))
            with opener.open(urllib.request.Request(signed['uploadUrl'], data=raw, method='PUT', headers={'Content-Type':'image/png'}), timeout=30) as response:
                assert response.status == 200
            call('/api/exam-order/attachments/confirm', token, {'attachmentId':signed['attachmentId']})
            call(BASE+f'exams/{order_id}/metadata', token, {
                'acquiredAt':f'2026-09-{index+1:02}T10:00:00', 'dateSource':'Synthetic fixture timestamp', 'region':'synthetic test',
                'side':'NA','view':'synthetic test','contrast':'NO','plane':'','speed':'','gain':'','doppler':'NO',
                'coverage':'纯色合成图片，不是真实头颅CT，不具备医学判读条件',
                'confirmedFindings':'合成通路测试：没有真实解剖结构，不能判断病变或变化。', 'confirmed':True,'revision':0})
        sql(f"UPDATE exam_order SET status='COMPLETED',completed_at=NOW() WHERE id={previous} AND patient_id={patient_id};")
        # Missing identity, wrong role, and cross-exam attachment references must be rejected.
        call(BASE+'patients', expect_error=True)
        detail = call(BASE+f'exams/{previous}', token)
        assert detail['exam']['patientId'] == patient_id and len(detail['attachments']) == 1
        preview=call(f'/api/exam-order/exam-doctor/ai/{previous}/attachments/{uploads[0][0]}/preview?page=1',token)
        assert preview['page']==1 and preview['pageCount']==1 and preview['dataUrl'].startswith('data:image/')
        condition = call(BASE+f'compatibility?previous={previous}&current={current}', token)
        assert condition['status'] == 'PARTIAL'
        assert call(BASE+f'patients/{patient_id}/exams?days=0&relatedOnly=true',token)['total']==0
        selected = lambda aid: {'attachmentId':aid,'pages':[1],'purpose':'ORIGINAL_IMAGE','view':'synthetic test','organ':'synthetic test'}
        body = {'previousOrderId':previous,'currentOrderId':current,
                'pairs':[{'previous':selected(uploads[0][0]),'current':selected(uploads[1][0])}],
                'correspondenceConfirmed':True,'commonScope':'Pure-colour transport test; no anatomical structures; all medical comparison indeterminate.',
                'previousRevision':1,'currentRevision':1}
        invalid = {**body, 'pairs':[{'previous':selected(uploads[1][0]),'current':selected(uploads[0][0])}]}
        call(BASE+'comparisons', token, invalid, expect_error=True)
        task = call(BASE+'comparisons', token, body)
        task_id = task['id']
        print(json.dumps({'stage':'synthetic-comparison-started','patientDataSent':False}), flush=True)
        deadline = time.monotonic()+240
        while task['status'] in ('PENDING','RUNNING') and time.monotonic()<deadline:
            time.sleep(2)
            task = call(BASE+f'comparisons/{task_id}',token)
        assert task['status']=='SUCCEEDED', task.get('error') or task['status']
        assert task['changes'] and all(c['previousRefs'] and c['currentRefs'] for c in task['changes'])
        call(BASE+f'comparisons/{task_id}/apply',token,{'version':task['version']},expect_error=True)
        confirmed = call(BASE+f'comparisons/{task_id}/confirm',token,{'version':task['version'],'changes':task['changes']})
        applied = call(BASE+f'comparisons/{task_id}/apply',token,{'version':confirmed['version']})
        assert call(BASE+f'comparisons/{task_id}/apply',token,{'version':confirmed['version']}) == applied
        call('/api/exam-order/exam-doctor/complete',token,{'orderId':current,'summary':'Synthetic test only; no clinical examination.',
            'doctorInterpretation':applied['text'],'aiInterpretation':'','acceptedComparisonId':task_id,'comparisonVersion':applied['version']})
        archived = call(BASE+f'exams/{current}',token)
        assert archived['exam']['acceptedComparisonId']==task_id and archived['exam']['adoptedAiText']
        assert call(BASE+f'comparisons/{task_id}',token)['status']=='FINALIZED'
        related_page=call(BASE+f'patients/{patient_id}/exams?days=0&relatedOnly=true&size=1',token)
        assert related_page['total']==2 and len(related_page['items'])==1
        call(BASE+f'comparisons/{task_id}/apply',token,{'version':confirmed['version']},expect_error=True)
        print(json.dumps({'status':'PASS','flow':'upload-preview-model-confirm-apply-complete-archive','patientDataSent':False,
                          'imageCount':2,'changes':len(task['changes']),'taskPersisted':True,'duplicateApplyIdempotent':True}),flush=True)
    finally:
        if patient_id is not None:
            # Only the exact newly-created fixture patient can be touched by cleanup.
            assert sql(f'SELECT username FROM patient WHERE id={patient_id};') == marker
            if task_id is not None:
                try:
                    pending=call(BASE+f'comparisons/{task_id}',token)
                    if pending['status'] in ('PENDING','RUNNING'):
                        call(BASE+f'comparisons/{task_id}/cancel',token,{'version':pending['version']})
                except Exception:
                    pass
            sql(f"UPDATE exam_order SET status='PROCESSING' WHERE patient_id={patient_id};")
            for attachment_id, raw_key in uploads:
                call(f'/api/exam-order/attachments/{attachment_id}',token,method='DELETE')
                # Upload staging copy and confirmed copy are distinct objects, both belong to this fixture.
                sql(f"UPDATE exam_attachment SET status='READY',object_key={literal(raw_key)} WHERE id={attachment_id} AND patient_id={patient_id};")
                call(f'/api/exam-order/attachments/{attachment_id}',token,method='DELETE')
            sql(f"""START TRANSACTION;
                DELETE FROM exam_comparison_task WHERE current_order_id IN (SELECT id FROM exam_order WHERE patient_id={patient_id});
                DELETE FROM exam_archive_metadata WHERE order_id IN (SELECT id FROM exam_order WHERE patient_id={patient_id});
                DELETE FROM exam_attachment WHERE patient_id={patient_id};
                DELETE FROM exam_result WHERE patient_id={patient_id};
                DELETE FROM exam_order WHERE patient_id={patient_id};
                DELETE FROM notification_message WHERE receiver_type='PATIENT' AND receiver_id={patient_id};
                DELETE FROM registration WHERE patient_id={patient_id};
                DELETE FROM patient WHERE id={patient_id} AND username={literal(marker)};
                COMMIT;""")
            print(json.dumps({'syntheticFixtureCleanup':'complete'}),flush=True)


def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--synthetic-workflow',action='store_true')
    args=parser.parse_args()
    session=call('/api/doctor/login',body={'username':os.getenv('EXAM_SMOKE_USERNAME','exam001'),'password':os.getenv('EXAM_SMOKE_PASSWORD','123456')})
    token=session['token']
    result=call(BASE+'patients?size=20',token)
    assert isinstance(result['items'],list)
    if result['items']:
        timeline=call(BASE+f'patients/{result["items"][0]["id"]}/exams?days=0',token)
        if timeline['items']:
            order_id=timeline['items'][0]['id']
            detail=call(BASE+f'exams/{order_id}',token)
            assert detail['exam']['status']=='COMPLETED'
            call(BASE+f'exams/{order_id}/related',token)
    print(json.dumps({'status':'PASS','archiveReadEndpoints':'OK','existingPatientDataPrinted':False}),flush=True)
    if args.synthetic_workflow:
        synthetic(token)


if __name__=='__main__':
    main()
