"""Real API and optional browser verification using isolated synthetic records, cleaned in finally.
No existing clinical order is changed and no patient data or credentials are printed.
"""
import argparse
import importlib.util
import json
import os
import subprocess
import urllib.request
import urllib.error
import uuid
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('deploy', ROOT/'scripts/deploy-admin-local.py')
deploy = importlib.util.module_from_spec(spec); spec.loader.exec_module(deploy)
sql = deploy.sql
BASE = 'http://127.0.0.1:4000'
EXAM = '/api/exam-order/exam-doctor/'

def call(path, token=None, body=None, expect_error=False):
    headers = {'Content-Type': 'application/json'}
    if token: headers['Authorization'] = 'Bearer '+token
    request = urllib.request.Request(BASE+path, headers=headers,
        data=json.dumps(body).encode() if body is not None else None)
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    try:
        with opener.open(request, timeout=45) as response: data=json.load(response)
    except urllib.error.HTTPError as error:
        if expect_error and error.code in (400,401,403,404,409): return
        raise RuntimeError(f'{path}: HTTP {error.code}') from None
    if expect_error:
        assert data.get('code') in (400,401,403,404,409), 'Expected rejected operation'
        return
    if data.get('code') != 200: raise RuntimeError(f'{path}: {data.get("message")}')
    return data.get('data')

def main():
    parser=argparse.ArgumentParser(); parser.add_argument('--browser',action='store_true'); args=parser.parse_args()
    admin=call('/api/admin/login',body={'username':os.getenv('ADMIN_SMOKE_USERNAME','admin'),'password':os.getenv('ADMIN_SMOKE_PASSWORD','admin123')})
    doctor=call('/api/doctor/login',body={'username':os.getenv('EXAM_SMOKE_USERNAME','exam001'),'password':os.getenv('EXAM_SMOKE_PASSWORD','123456')})
    at=admin['token']; dt=doctor['token']; marker='devcheck-'+uuid.uuid4().hex[:12]
    checks={}; patient=None; device=None
    try:
        sql(f"""START TRANSACTION;
        INSERT INTO patient(username,password_hash,name,phone,enabled,created_at)
          VALUES ('{marker}','no-login','SYNTHETIC DEVICE TEST','00000000000',1,NOW());
        SET @p=(SELECT id FROM patient WHERE username='{marker}');
        SET @d=(SELECT id FROM doctor WHERE department_id IS NOT NULL LIMIT 1);
        SET @dept=(SELECT department_id FROM doctor WHERE id=@d);
        INSERT INTO registration(registration_no,patient_id,department_id,doctor_id,visit_date,status,created_at)
          VALUES ('{marker}',@p,@dept,@d,CURDATE(),'COMPLETED',NOW());
        SET @r=(SELECT id FROM registration WHERE registration_no='{marker}');
        INSERT INTO exam_order(order_no,patient_id,doctor_id,department_id,registration_id,exam_item_id,status,created_at,clinical_diagnosis,purpose)
          SELECT CONCAT('{marker}','-',n.n),@p,@d,@dept,@r,i.id,'PENDING',NOW(),'SYNTHETIC TEST ONLY','DEVICE TRANSPORT VERIFICATION'
          FROM (SELECT id FROM exam_item WHERE enabled=1 LIMIT 1) i CROSS JOIN (SELECT 1 n UNION ALL SELECT 2) n;
        INSERT INTO medical_device(device_code,device_name,category_id,department_id,status,remark)
          SELECT '{marker}','SYNTHETIC DEVICE TEST',id,@dept,'ENABLED','Temporary verification fixture'
          FROM medical_device_category WHERE enabled=1 LIMIT 1;
        COMMIT;""")
        patient=int(sql(f"SELECT id FROM patient WHERE username='{marker}'").strip())
        device=int(sql(f"SELECT id FROM medical_device WHERE device_code='{marker}'").strip())
        ids=[int(value) for value in sql(f"SELECT id FROM exam_order WHERE patient_id={patient} ORDER BY id").split()]
        assert len(ids)==2
        first,second=ids
        call(EXAM+'devices',expect_error=True)
        call(EXAM+'devices',at,expect_error=True)
        call(EXAM+'start',dt,{'orderId':first},expect_error=True)
        call(EXAM+'complete',dt,{'orderId':first,'summary':'SYNTHETIC TEST','doctorInterpretation':'NOT A CLINICAL REPORT'},expect_error=True)
        checks['authAndExplicitDeviceRequired']=True
        sql(f"UPDATE medical_device SET status='MAINTENANCE' WHERE id={device}")
        call(EXAM+'start',dt,{'orderId':first,'deviceId':device},expect_error=True)
        assert sql(f'SELECT COUNT(*) FROM medical_device_usage_record WHERE device_id={device}').strip()=='0'
        sql(f"UPDATE medical_device SET status='ENABLED' WHERE id={device}")
        checks['maintenanceRejectedWithoutUsage']=True
        with ThreadPoolExecutor(max_workers=2) as pool:
            replies=list(pool.map(lambda _: call(EXAM+'start',dt,{'orderId':first,'deviceId':device}),range(2)))
        assert all(reply['status']=='PROCESSING' for reply in replies)
        assert sql(f'SELECT COUNT(*) FROM medical_device_usage_record WHERE device_id={device}').strip()=='1'
        call(EXAM+'start',dt,{'orderId':second,'deviceId':device},expect_error=True)
        assert all(row['deviceId']!=device for row in call(EXAM+'devices',dt))
        checks['concurrentStartExactlyOnceAndBusyRejected']=True
        rows=call(f'/api/admin/devices/usage-records?deviceId={device}',at)['items']
        assert len(rows)==1 and rows[0]['source']=='DOCTOR_WORKFLOW' and rows[0]['operatorAccountId']
        assert rows[0]['doctorId'] and rows[0]['doctorName'] and rows[0]['operatorName']
        call(EXAM+'complete',dt,{'orderId':first,'summary':'SYNTHETIC TEST','doctorInterpretation':'NOT A CLINICAL REPORT'})
        row=call(f'/api/admin/devices/usage-records?deviceId={device}',at)['items'][0]
        assert row['resultStatus']=='COMPLETED' and row['completedAt'] and row['duration'] is not None and row['completedByAccountId']
        assert any(row['deviceId']==device for row in call(EXAM+'devices',dt))
        call(EXAM+'complete',dt,{'orderId':first,'summary':'SYNTHETIC TEST','doctorInterpretation':'NOT A CLINICAL REPORT'},expect_error=True)
        checks['doctorToAdminCompletionAudit']=True
        if args.browser:
            env={**os.environ,'DEVICE_TEST_DOCTOR_SESSION':json.dumps(doctor),'DEVICE_TEST_ADMIN_SESSION':json.dumps(admin),
                'DEVICE_TEST_ORDER_ID':str(second),'DEVICE_TEST_CODE':marker}
            subprocess.run(['node',str(ROOT/'scripts/verify-device-browser.mjs')],env=env,check=True)
            checks['browserDoctorSelectionToAdminCompleted']=True
        else:
            call(EXAM+'start',dt,{'orderId':second,'deviceId':device})
            call(EXAM+'complete',dt,{'orderId':second,'summary':'SYNTHETIC TEST','doctorInterpretation':'NOT A CLINICAL REPORT'})
        stats=call('/api/admin/devices/statistics',at)
        assert 0 <= stats['usageRate'] <= 1
        assert stats['usageCount']==int(sql("SELECT COUNT(*) FROM medical_device_usage_record WHERE source='DOCTOR_WORKFLOW' AND used_at>=DATE_SUB(CURDATE(),INTERVAL 30 DAY)").strip())
        checks['statisticsExcludeLegacyAndDemo']=True
    finally:
        # Resolve by our unique marker even if setup or verification failed halfway through.
        patient_value=sql(f"SELECT id FROM patient WHERE username='{marker}'").strip()
        if patient_value:
            patient=int(patient_value)
            sql(f"""START TRANSACTION;
            DELETE FROM medical_device_usage_record WHERE exam_order_id IN (SELECT id FROM exam_order WHERE patient_id={patient}) AND source='DOCTOR_WORKFLOW';
            DELETE FROM exam_result WHERE patient_id={patient};
            DELETE FROM exam_order WHERE patient_id={patient};
            DELETE FROM notification_message WHERE receiver_type='PATIENT' AND receiver_id={patient};
            DELETE FROM registration WHERE patient_id={patient};
            DELETE FROM patient WHERE id={patient};
            DELETE FROM medical_device WHERE device_code='{marker}'; COMMIT;""")
        checks['syntheticFixturesCleaned']=True
    result={'passed':True,'checkedAt':datetime.now().isoformat(),'checks':checks}
    output=ROOT/'artifacts/admin-deploy/device-verification.json';output.parent.mkdir(parents=True,exist_ok=True)
    output.write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps(result,ensure_ascii=False))

if __name__=='__main__': main()
