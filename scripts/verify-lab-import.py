"""Exercise real Lab CSV/XLSX APIs using isolated synthetic fixtures; always clean up.
No model is called and no existing patient content is printed or exported.
"""
import concurrent.futures
import csv
import importlib.util
import io
import json
import os
from pathlib import Path
import urllib.request
import urllib.error
import uuid
import zipfile
from xml.etree import ElementTree as ET

spec = importlib.util.spec_from_file_location('lab_check', Path(__file__).with_name('verify-lab-workflow.py'))
helper = importlib.util.module_from_spec(spec)
spec.loader.exec_module(helper)
sql, literal, call, opener = helper.sql, helper.literal, helper.call, helper.opener
BASE = '/api/lab-order/lab-doctor/'
HOST = 'http://127.0.0.1:8080'


def raw_request(path, token, body=None, content_type=None):
    headers = {'Authorization': 'Bearer ' + token}
    if content_type:
        headers['Content-Type'] = content_type
    request = urllib.request.Request(HOST + BASE + path, data=body, headers=headers)
    with opener.open(request, timeout=30) as response:
        return response.read()


def upload(oid, token, filename, data):
    boundary = 'lab-' + uuid.uuid4().hex
    body = (f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{filename}"\r\n'
            'Content-Type: application/octet-stream\r\n\r\n').encode() + data + f'\r\n--{boundary}--\r\n'.encode()
    result = json.loads(raw_request(f'orders/{oid}/imports/preview', token, body, 'multipart/form-data; boundary=' + boundary))
    assert result['code'] == 200, result.get('message')
    return result['data']


def as_csv(headers, rows):
    out = io.StringIO(newline='')
    writer = csv.DictWriter(out, headers)
    writer.writeheader()
    writer.writerows(rows)
    return out.getvalue().encode('utf-8-sig')


def as_xlsx(template, headers, values):
    namespace = 'http://schemas.openxmlformats.org/spreadsheetml/2006/main'
    def tag(s): return '{' + namespace + '}' + s
    output = io.BytesIO()
    with zipfile.ZipFile(io.BytesIO(template)) as source, zipfile.ZipFile(output, 'w', zipfile.ZIP_DEFLATED) as target:
        for info in source.infolist():
            data = source.read(info.filename)
            if info.filename == 'xl/worksheets/sheet1.xml':
                root = ET.fromstring(data)
                sheet = root.find(tag('sheetData'))
                for row in list(sheet):
                    if row.attrib.get('r') != '1':
                        sheet.remove(row)
                row = ET.SubElement(sheet, tag('row'), {'r': '2'})
                for index, key in enumerate(headers):
                    cell = ET.SubElement(row, tag('c'), {'r': chr(65 + index) + '2', 't': 'inlineStr'})
                    ET.SubElement(ET.SubElement(cell, tag('is')), tag('t')).text = values[key]
                data = ET.tostring(root, encoding='utf-8', xml_declaration=True)
            target.writestr(info, data)
    return output.getvalue()


def main():
    token = call('/api/doctor/login', body={'username': os.getenv('LAB_SMOKE_USERNAME', 'lab001'), 'password': os.getenv('LAB_SMOKE_PASSWORD', '123456')})['token']
    marker = 'lab-import-smoke-' + uuid.uuid4().hex[:10]
    patients, ids = [], []
    try:
        setup = f"""START TRANSACTION;
        INSERT INTO patient(username,password_hash,name,phone,enabled,created_at)
        VALUES ({literal(marker)},'no-login','SYNTHETIC IMPORT TEST','00000000000',1,NOW()),
        ({literal(marker+'-foreign')},'no-login','SYNTHETIC IMPORT TEST','00000000000',1,NOW());
        SET @p=(SELECT id FROM patient WHERE username={literal(marker)});
        SET @other=(SELECT id FROM patient WHERE username={literal(marker+'-foreign')});
        SET @d=(SELECT id FROM doctor WHERE department_id IS NOT NULL LIMIT 1);
        SET @dept=(SELECT department_id FROM doctor WHERE id=@d);
        INSERT INTO registration(registration_no,patient_id,department_id,doctor_id,visit_date,status,created_at)
        VALUES ({literal(marker)},@p,@dept,@d,CURDATE(),'COMPLETED',NOW()),
        ({literal(marker+'-foreign')},@other,@dept,@d,CURDATE(),'COMPLETED',NOW());
        SET @r=(SELECT id FROM registration WHERE registration_no={literal(marker)});
        INSERT INTO lab_order(order_no,patient_id,doctor_id,department_id,registration_id,lab_item_id,status,created_at,purpose)
        SELECT CONCAT({literal(marker)},'-',lab_profile_code),@p,@d,@dept,@r,id,'PROCESSING',NOW(),'SYNTHETIC IMPORT TEST' FROM lab_item WHERE lab_profile_code IS NOT NULL;
        INSERT INTO lab_order(order_no,patient_id,doctor_id,department_id,registration_id,lab_item_id,status,created_at,purpose)
        SELECT {literal(marker+'-foreign')},@other,@d,@dept,(SELECT id FROM registration WHERE registration_no={literal(marker+'-foreign')}),id,'PROCESSING',NOW(),'SYNTHETIC IMPORT TEST' FROM lab_item WHERE lab_profile_code='CBC' LIMIT 1;
        COMMIT; SELECT @p; SELECT @other;"""
        patients = [int(x) for x in sql(setup).splitlines()]
        patient, other = patients
        ids = [int(x) for x in sql(f'SELECT id FROM lab_order WHERE patient_id IN ({patient},{other});').splitlines()]
        own = [int(x) for x in sql(f'SELECT id FROM lab_order WHERE patient_id={patient};').splitlines()]
        foreign = int(sql(f'SELECT id FROM lab_order WHERE patient_id={other};'))
        assert len(own) == 5
        for oid in own:
            detail = call(BASE+f'orders/{oid}', token)
            profile = detail['profile']
            catalog = call(BASE+'catalog/'+profile, token)
            template = raw_request(f'import-template?profile={profile}&format=csv', token)
            headers = next(csv.reader(io.StringIO(template.decode('utf-8-sig'))))
            row = dict.fromkeys(headers, '')
            row.update(patientId=str(patient), orderNo=detail['order']['orderNo'], profile=profile, sourceSystem='SYNTHETIC', reportId=marker+profile, reportVersion='1', specimenId=marker+profile, sampleType='urine' if profile=='URINALYSIS' else 'blood', collectedAt='2026-01-02 09:00:00', timing='FASTING' if profile=='GLUCOSE' else 'UNKNOWN', method='test-method', reviewStatus='REVIEWED', reviewedAt='2026-01-02 10:00:00', sourceCode=catalog[0]['code'], name=catalog[0]['name'], valueType=catalog[0]['valueType'], rawValue='++' if profile=='URINALYSIS' else '<0.010', unit='' if profile=='URINALYSIS' else 'test-unit')
            invalid = upload(oid, token, 'invalid.csv', as_csv(headers, [{**row,'patientId':str(other),'reviewStatus':'DRAFT'}]))
            assert invalid['status'] == 'INVALID'
            body = {'version':0,'replaceConfirmed':False,'mappings':[{'row':2,'code':catalog[0]['code']}]}
            call(BASE+f'orders/{oid}/imports/{invalid["id"]}/confirm',token,body,expect_error=True)
            batch = upload(oid,token,'report.csv',as_csv(headers,[row]))
            call(BASE+f'orders/{foreign}/imports/{batch["id"]}',token,expect_error=True)
            imported = call(BASE+f'orders/{oid}/imports/{batch["id"]}/confirm',token,body)
            w = imported['workspace']
            assert not w['confirmed'] and not w['data']['metrics'][0]['reviewed'] and w['data']['metrics'][0]['rawValue']==row['rawValue']
            assert w['data']['metrics'][0]['origin']=='LIS_IMPORT'
            call(BASE+f'orders/{oid}/tasks',token,{'kind':'REPORT','version':w['version']},expect_error=True)
            duplicate = upload(oid,token,'same.csv',as_csv(headers,[row]))
            again = call(BASE+f'orders/{oid}/imports/{duplicate["id"]}/confirm',token,body)
            assert again['duplicate'] and again['workspace']['version']==w['version']
            conflict = upload(oid,token,'conflict.csv',as_csv(headers,[{**row,'rawValue':'99'}]))
            call(BASE+f'orders/{oid}/imports/{conflict["id"]}/confirm',token,{**body,'version':w['version'],'replaceConfirmed':True},expect_error=True)
            # Version 2 also proves each generated Excel template is actually accepted.
            row['reportVersion']='2'
            xlsx=as_xlsx(raw_request(f'import-template?profile={profile}&format=xlsx',token),headers,row)
            update=upload(oid,token,'report.xlsx',xlsx)
            call(BASE+f'orders/{oid}/imports/{update["id"]}/confirm',token,{**body,'version':w['version']},expect_error=True)
            w['data']['sampling']['patientVerified']=True
            w['data']['metrics'][0]['reviewed']=True
            w['data'].update(summary='Synthetic physician summary',interpretation='Synthetic interpretation')
            w=call(BASE+f'orders/{oid}/draft',token,{'version':w['version'],'data':w['data']})
            w=call(BASE+f'orders/{oid}/confirm',token,{'version':w['version']})
            call(BASE+f'orders/{oid}/imports/{update["id"]}/confirm',token,{**body,'version':w['version']-1,'replaceConfirmed':True},expect_error=True)
            # Persisted synthetic task establishes invalidation without fabricating a report or calling AI.
            sql(f"INSERT INTO lab_ai_task(order_id,doctor_id,kind,status,phase,revision,fingerprint,input_json,audit_json,created_at) VALUES ({oid},8,'REPORT','SUCCEEDED','synthetic',0,'synthetic','{{}}','[]',NOW());")
            def commit():
                return call(BASE+f'orders/{oid}/imports/{update["id"]}/confirm',token,{**body,'version':w['version'],'replaceConfirmed':True})
            with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
                results=list(pool.map(lambda _:commit(),range(2)))
            assert sorted(r['duplicate'] for r in results)==[False,True]
            w=next(r['workspace'] for r in results if not r['duplicate'])
            assert not w['confirmed'] and w['data']['summary']=='Synthetic physician summary'
            assert sql(f"SELECT COUNT(*) FROM lab_ai_task WHERE order_id={oid} AND status='STALE';")=='1'
            forged=json.loads(json.dumps(w['data']));forged['metrics'][0]['refs']=['lis:99999999:2']
            call(BASE+f'orders/{oid}/draft',token,{'version':w['version'],'data':forged},expect_error=True)
            w['data']['sampling']['patientVerified']=True;w['data']['metrics'][0]['reviewed']=True
            w=call(BASE+f'orders/{oid}/draft',token,{'version':w['version'],'data':w['data']})
            w=call(BASE+f'orders/{oid}/confirm',token,{'version':w['version']})
            result=call(BASE+f'orders/{oid}/complete',token,{'version':w['version']})
            assert not result['aiInterpretation']
            call(BASE+f'orders/{oid}/imports/{update["id"]}/confirm',token,{**body,'version':w['version'],'replaceConfirmed':True},expect_error=True)
            print(json.dumps({'profile':profile,'csv':'PASS','xlsx':'PASS','deduplication':'PASS','concurrentImport':'once','manualArchive':'PASS'}),flush=True)
        print(json.dumps({'status':'PASS','profiles':5,'existingPatientDataSent':False,'modelsCalled':False}),flush=True)
    finally:
        if patients:
            patient,other=patients
            assert sql(f'SELECT username FROM patient WHERE id={patient};')==marker
            sql(f'''START TRANSACTION;
            DELETE FROM lab_import_batch WHERE patient_id IN ({patient},{other});
            DELETE FROM lab_ai_task WHERE order_id IN (SELECT id FROM lab_order WHERE patient_id IN ({patient},{other}));
            DELETE FROM lab_workspace WHERE order_id IN (SELECT id FROM lab_order WHERE patient_id IN ({patient},{other}));
            DELETE FROM lab_result WHERE patient_id IN ({patient},{other});
            DELETE FROM lab_order WHERE patient_id IN ({patient},{other});
            DELETE FROM notification_message WHERE receiver_type='PATIENT' AND receiver_id IN ({patient},{other});
            DELETE FROM registration WHERE patient_id IN ({patient},{other});
            DELETE FROM patient WHERE id IN ({patient},{other}); COMMIT;''')
            print(json.dumps({'syntheticCleanup':'complete'}),flush=True)


if __name__ == '__main__':
    main()
