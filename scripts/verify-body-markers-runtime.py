"""Live body-marker API/browser verification with isolated synthetic encounters; cleanup in finally."""
import argparse,importlib.util,json,os,subprocess,uuid,urllib.request,urllib.error
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
ROOT=Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('deployment',ROOT/'scripts/deploy-admin-local.py')
deploy=importlib.util.module_from_spec(spec);spec.loader.exec_module(deploy)
sql=deploy.sql
BASE='http://127.0.0.1:8080'
opener=urllib.request.build_opener(urllib.request.ProxyHandler({}))
def call(path,token=None,body=None,method=None,expected=200):
    headers={'Content-Type':'application/json'}
    if token:headers['Authorization']='Bearer '+token
    request=urllib.request.Request(BASE+path,headers=headers,data=json.dumps(body).encode() if body is not None else None,method=method)
    try:
        with opener.open(request,timeout=30) as response: status=response.status;data=json.load(response)
    except urllib.error.HTTPError as e:
        status=e.code
        try:data=json.load(e)
        except ValueError:data={'message':'non-JSON error'}
    if expected!=200:
        assert status==expected,(path,status,data.get('message'));return status
    assert status==200 and data.get('code')==200,(path,status,data.get('message'))
    return data.get('data')
def main():
    parser=argparse.ArgumentParser();parser.add_argument('--browser',action='store_true');args=parser.parse_args()
    suffix='bmcheck-'+uuid.uuid4().hex[:12];password=uuid.uuid4().hex
    patients=[];regs=[];checks={}
    try:
        doctor=call('/api/doctor/login',body={'username':os.getenv('BODY_DOCTOR_USERNAME','doctor001'),'password':os.getenv('BODY_DOCTOR_PASSWORD','123456')})
        otherDoctor=call('/api/doctor/login',body={'username':os.getenv('BODY_OTHER_DOCTOR_USERNAME','doctor002'),'password':os.getenv('BODY_OTHER_DOCTOR_PASSWORD','123456')})
        dt=doctor['token'];odt=otherDoctor['token']
        did=int(sql("SELECT linked_doctor_id FROM doctor_account WHERE username='"+os.getenv('BODY_DOCTOR_USERNAME','doctor001')+"'").strip())
        sessions=[]
        for n in range(2):
            name=suffix+str(n)
            p=call('/api/patient/register',body={'username':name,'password':password,'name':'人体标记测试患者'+str(n),'phone':'19900000000','age':30,'gender':'男'})
            pid=int(sql(f"SELECT id FROM patient WHERE username='{name}'").strip());patients.append(pid)
            captcha=call('/api/auth/captcha/send',body={'phone':'19900000000'})
            session=call('/api/patient/login',body={'username':name,'password':password,'captchaCode':os.getenv('BODY_CAPTCHA_CODE','123456'),'captchaToken':captcha['captchaToken']})
            sessions.append(session)
            sql(f"""INSERT INTO registration(registration_no,patient_id,doctor_id,department_id,visit_date,time_slot,status,queue_no,created_at)
                SELECT '{name}',{pid},id,department_id,CURDATE(),'AM','IN_PROGRESS','BM-TEST',NOW() FROM doctor WHERE id={did};""")
            regs.append(int(sql(f"SELECT id FROM registration WHERE registration_no='{name}'").strip()))
        reg=regs[0];pt=sessions[0]['token'];other=sessions[1]['token']
        catalog=call('/api/body-anatomy/catalog',pt);assert len(catalog)>=19
        root=f'/api/body-markers/registration/{reg}'
        call(root,other,expected=403);call(root,odt,expected=403)
        checks['encounterOwnershipAndResponsibleDoctor']=True
        data={'markerType':'LESION','anatomyId':'chest','anatomyLabel':'spoofed','side':'LEFT','surface':'FRONT','layer':'SUPERFICIAL','description':'接口验证病灶','severity':'MILD','onset':'2天','doctorNote':'仅医生内部关联说明','modelVersion':'standard-anatomy-v1'}
        draft=call(root+'/doctor-drafts',dt,data);mid=draft['id'];assert draft['anatomyLabel']=='胸部'
        assert call(root,pt)==[]
        call(f'/api/body-markers/{mid}',other,data,method='PUT',expected=403)
        call(f'/api/body-markers/{mid}',odt,data,method='PUT',expected=403)
        call(f'/api/body-markers/{mid}',dt,{**data,'description':'接口验证更正'},method='PUT')
        call(f'/api/body-markers/{mid}/review',dt,{'action':'CONFIRM'})
        visible=call(root,pt);assert len(visible)==1 and visible[0]['status']=='CONFIRMED'
        assert 'doctorNote' not in visible[0] and 'reviewedBy' not in visible[0]
        audit=call(f'/api/body-markers/{mid}/history',dt);assert [a['action'] for a in audit]==['CREATE','EDIT','CONFIRM']
        assert json.loads(audit[0]['snapshotJson'])['description']=='接口验证病灶'
        call(f'/api/body-markers/{mid}/history',pt,expected=403)
        call(f'/api/body-markers/{mid}/review',dt,{'action':'CONFIRM'},expected=409)
        call(f'/api/body-markers/{mid}',dt,method='DELETE',expected=409)
        checks['draftPrivacyPublicationAndImmutableAudit']=True
        symptom={**data,'markerType':'SYMPTOM','description':'接口验证症状'}
        pending=call(root+'/patient-submissions',pt,symptom);assert pending['status']=='PATIENT_PENDING'
        call(f"/api/body-markers/{pending['id']}/review",dt,{'action':'RETURN','reason':'请补充持续时间'})
        returned=next(m for m in call(root,pt) if m['id']==pending['id']);assert returned['returnReason']=='请补充持续时间'
        call(f"/api/body-markers/{pending['id']}/review",dt,{'action':'CONFIRM'},expected=409)
        new=call(root+'/patient-submissions',pt,symptom)
        call(f"/api/body-markers/{new['id']}/review",dt,{'action':'CONFIRM'})
        assert next(m for m in call(root,pt) if m['id']==new['id'])['markerType']=='SYMPTOM'
        call(root+'/patient-submissions',pt,{**symptom,'anatomyId':'unknown'},expected=400)
        call(root+'/patient-submissions',pt,{**symptom,'anatomyId':'lung-left','side':'RIGHT','surface':'INTERNAL','layer':'DEEP'},expected=400)
        call(root+'/patient-submissions',pt,{**symptom,'description':'x'*2001},expected=400)
        checks['symptomReviewReturnResubmitAndValidation']=True
        delete=call(root+'/doctor-drafts',dt,data);call(f"/api/body-markers/{delete['id']}",dt,method='DELETE')
        assert all(m['id']!=delete['id'] for m in call(root,dt))
        assert call(f"/api/body-markers/{delete['id']}/history",dt)[-1]['action']=='DELETE'
        checks['deleteDraftRetainsAudit']=True
        sql(f"""INSERT INTO medical_record(patient_id,doctor_id,department_id,registration_id,chief_complaint,diagnosis,treatment_advice,doctor_confirmed,ai_generated,visit_time,created_at)
            SELECT {patients[0]},id,department_id,{reg},'人体标记测试病历','测试数据非诊断','测试数据',1,0,NOW(),NOW() FROM doctor WHERE id={did};""")
        records=call('/api/medical-record/list',pt)
        assert any(r.get('registrationId')==reg for r in records)
        checks['medicalRecordCarriesEncounter']=True
        if args.browser:
            env={**os.environ,'BODY_PATIENT_SESSION':json.dumps(sessions[0]),'BODY_DOCTOR_SESSION':json.dumps(doctor),'BODY_REGISTRATION_ID':str(reg),'BODY_OTHER_REGISTRATION_ID':str(regs[1])}
            subprocess.run(['node',str(ROOT/'scripts/verify-body-markers-browser.mjs')],env=env,check=True)
            checks['browserFlowsAndMobile']=True
        print(json.dumps(checks,ensure_ascii=False,indent=2))
        (ROOT/'artifacts/body-marker-runtime-results.json').write_text(json.dumps(checks,indent=2),encoding='utf-8')
    finally:
        if regs:
            ids=','.join(map(str,regs))
            sql(f"DELETE a FROM body_marker_audit a JOIN body_marker m ON m.id=a.marker_id WHERE m.registration_id IN ({ids}); DELETE FROM body_marker WHERE registration_id IN ({ids}); DELETE FROM medical_record WHERE registration_id IN ({ids}); DELETE FROM registration WHERE id IN ({ids});")
        if patients:sql('DELETE FROM patient WHERE id IN ('+','.join(map(str,patients))+')')
if __name__=='__main__':main()
