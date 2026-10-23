"""Apply only body-marker artifacts to existing local containers, with rollback images and DB backup."""
import io,zipfile
import argparse
import importlib.util
import json
import subprocess
import time
from datetime import datetime
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('deployment',ROOT/'scripts/deploy-admin-local.py')
base=importlib.util.module_from_spec(spec);spec.loader.exec_module(base)
PREFIXES=['com/cloudbrain/bodymarker/','com/cloudbrain/outpatient/OutpatientServiceApplication',
          'com/cloudbrain/outpatient/auth/OutpatientCurrentUserService',
          'com/cloudbrain/registration/repository/RegistrationRepository',
          'com/cloudbrain/medicalrecord/dto/MedicalRecordResponse']
def rewrite(blob,replacements):
    # Spring's package scanning also needs ZIP directory entries for newly added packages.
    patched=base.rewrite(blob,dict(replacements))
    out=io.BytesIO(patched)
    with zipfile.ZipFile(out,'a') as archive:
        existing=set(archive.namelist())
        for name in replacements:
            bits=name.split('/')
            for i in range(1,len(bits)):
                directory='/'.join(bits[:i])+'/'
                if directory not in existing:archive.writestr(directory,b'');existing.add(directory)
    return out.getvalue()

def prepare(services=None):
    release=ROOT/'artifacts/body-marker-deploy'/datetime.now().strftime('%Y%m%d-%H%M%S')
    release.mkdir(parents=True)
    manifest={'services':{}}
    for service in (services or ['admin','outpatient','config','gateway']):
        current=base.inspect('cloudbrain-'+service)
        folder=release/service;folder.mkdir()
        previous=folder/'previous.jar'
        base.run(['docker','cp',f'cloudbrain-{service}:/app/services/{service}-service.jar',str(previous)])
        replacements={}
        if service=='admin':
            migration=ROOT/'backend/admin-service/src/main/resources/db/migration/V33__body_markers.sql'
            replacements['BOOT-INF/classes/db/migration/'+migration.name]=migration.read_bytes()
        elif service=='outpatient':
            classes=ROOT/'backend/outpatient-service/target/classes'
            replacements={'BOOT-INF/classes/'+p.relative_to(classes).as_posix():p.read_bytes()
                for p in classes.rglob('*.class') if any(p.relative_to(classes).as_posix().startswith(prefix) for prefix in PREFIXES)}
            if not any('/bodymarker/' in p for p in replacements):raise RuntimeError('Compile outpatient-service first')
        elif service=='gateway':
            # Patch the current artifact's route list only, retaining deployed configuration.
            import zipfile
            with zipfile.ZipFile(previous) as archive: route=archive.read('BOOT-INF/classes/application.yml').decode()
            if '/api/body-markers/**' not in route:
                if '/api/medical-record/**' not in route:raise RuntimeError('Outpatient gateway route not found')
                route=route.replace('/api/medical-record/**','/api/medical-record/**,/api/body-markers/**,/api/body-anatomy/**')
            replacements['BOOT-INF/classes/application.yml']=route.encode()
            classes=ROOT/'backend/gateway-service/target/classes'
            replacements.update({'BOOT-INF/classes/'+p.relative_to(classes).as_posix():p.read_bytes()
                for p in classes.rglob('GatewayJwtAuthenticationFilter*.class')})
        artifact=folder/'service.jar';artifact.write_bytes(rewrite(previous.read_bytes(),dict(replacements)))
        backup=f'cloudbrain-{service}:before-body-{release.name}'
        base.run(['docker','tag',current['Image'],backup])
        dockerfile=f'FROM {backup}\nCOPY service.jar /app/services/{service}-service.jar\n'
        if service=='config':
            config=folder/'gateway-service.yml'
            base.run(['docker','cp','cloudbrain-config:/app/config-repo/gateway-service.yml',str(config)])
            (folder/'previous-gateway-service.yml').write_bytes(config.read_bytes())
            route=config.read_text(encoding='utf-8')
            if '/api/body-markers/**' not in route:route=route.replace('/api/medical-record/**','/api/medical-record/**,/api/body-markers/**,/api/body-anatomy/**')
            config.write_text(route,encoding='utf-8')
            dockerfile+='COPY gateway-service.yml /app/config-repo/gateway-service.yml\n'
        (folder/'Dockerfile').write_text(dockerfile,encoding='utf-8')
        (folder/'.dockerignore').write_text('*\n!Dockerfile\n!service.jar\n!gateway-service.yml\n',encoding='utf-8')
        manifest['services'][service]={'previousImage':current['Image'],'backupTag':backup,'changedEntries':sorted(replacements)}
    with (release/'database-before.sql').open('wb') as output:
        base.run(['docker','exec','cloudbrain-mysql','sh','-c',
            'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -uroot --single-transaction --skip-lock-tables --no-tablespaces --set-gtid-purged=OFF "$MYSQL_DATABASE"'],stdout=output)
    (release/'manifest.json').write_text(json.dumps(manifest,indent=2),encoding='utf-8')
    print('Prepared:',release,flush=True)
    return release

def deploy(release):
    manifest=json.loads((release/'manifest.json').read_text())
    project=base.inspect('cloudbrain-outpatient')['Config']['Labels']['com.docker.compose.project']
    compose=['docker','compose','-p',project,'--env-file',str(ROOT/'deploy/.env'),'-f',str(ROOT/'deploy/docker-compose.yml')]
    for service,item in manifest['services'].items():
        if base.inspect('cloudbrain-'+service)['Image']!=item['previousImage']:raise RuntimeError('Runtime changed: '+service)
        base.run(['docker','build','--pull=false','-t','cloudbrain-'+service+':latest',str(release/service)])
    for service in manifest['services']:
        base.run(compose+['up','-d','--no-deps','--no-build','--force-recreate',service+'-service'])
        for _ in range(90):
            logs=subprocess.run(['docker','logs','cloudbrain-'+service],capture_output=True)
            text=logs.stdout+logs.stderr
            if b'APPLICATION FAILED TO START' in text:raise RuntimeError('Startup failed for '+service+'; rollback: '+manifest['services'][service]['backupTag'])
            if b'Started ' in text and b'Application in ' in text:break
            time.sleep(2)
        else:raise RuntimeError('Startup timed out: '+service)
        if service=='admin':assert base.sql("SELECT COUNT(*) FROM flyway_schema_history WHERE version='33' AND success=1").strip()=='1'
        print('Ready:',service,flush=True)
    manifest['deployedAt']=datetime.now().isoformat()
    (release/'manifest.json').write_text(json.dumps(manifest,indent=2),encoding='utf-8')

if __name__=='__main__':
    parser=argparse.ArgumentParser();parser.add_argument('--prepare',action='store_true');parser.add_argument('--services',nargs='+',choices=['admin','outpatient','config','gateway']);parser.add_argument('--release',type=Path);args=parser.parse_args()
    if args.prepare:prepare(args.services)
    elif args.release:deploy(args.release.resolve())
    else:parser.error('Specify --prepare or --release')
