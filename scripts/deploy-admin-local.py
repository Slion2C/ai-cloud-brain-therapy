"""Deploy the admin change set on top of the running local service artifacts.

Unrelated source edits are not included: preserve the running executable jars and
replace only this feature's compiled classes, shared client and new migrations.
Keep database backup, prior images and an artifact manifest in the ignored release directory.
"""
import argparse
import hashlib
import io
import json
import subprocess
import time
import zipfile
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
PREFIXES = {
    'admin': ['com/cloudbrain/admin/intelligence/'],
    'ai': ['com/cloudbrain/ai/management/', 'com/cloudbrain/ai/internal/controller/AdminIntelligenceController',
           'com/cloudbrain/ai/rag/service/ChromaClient', 'com/cloudbrain/ai/rag/service/RagDocumentVectorSyncService'],
    'registration': ['com/cloudbrain/statistics/service/RegistrationStatisticsService'],
    'prescription': ['com/cloudbrain/statistics/service/PrescriptionStatisticsService'],
    'inspection': ['com/cloudbrain/statistics/service/InspectionStatisticsService'],
}


def run(args, **kw):
    return subprocess.run(args, check=True, **kw)


def inspect(name):
    return json.loads(subprocess.check_output(['docker', 'inspect', name]))[0]


def sql(query):
    return subprocess.check_output(['docker', 'exec', '-i', 'cloudbrain-mysql', 'sh', '-c',
        'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -B "$MYSQL_DATABASE"'], input=query.encode()).decode()


def rewrite(blob, replacements):
    output = io.BytesIO()
    with zipfile.ZipFile(io.BytesIO(blob)) as source, zipfile.ZipFile(output, 'w') as dest:
        for item in source.infolist():
            dest.writestr(item, replacements.pop(item.filename, source.read(item.filename)))
        for name, value in replacements.items():
            dest.writestr(name, value)
    return output.getvalue()


def prepare(services, migration_versions=None, shared_clients=None):
    release = ROOT / 'artifacts/admin-deploy' / datetime.now().strftime('%Y%m%d-%H%M%S')
    release.mkdir(parents=True)
    manifest = {'release': release.name, 'services': {}, 'migrationVersions': migration_versions if migration_versions is not None else ['29','30','31']}
    common = ROOT / 'backend/common-service-lib/target/classes'
    shared = {p.relative_to(common).as_posix(): p.read_bytes()
              for client in (shared_clients or ['AdminIntelligenceClient'])
              for p in (common/'com/cloudbrain/common/internal/client').glob(client+'*.class')}
    if not shared:
        raise RuntimeError('Compile the management services and common library first')
    for service in services:
        prefixes=PREFIXES[service]
        current = inspect('cloudbrain-'+service)
        folder = release / service
        folder.mkdir()
        original = folder/'previous.jar'
        run(['docker', 'cp', f'cloudbrain-{service}:/app/services/{service}-service.jar', str(original)])
        classes = ROOT / f'backend/{service}-service/target/classes'
        replacements = {'BOOT-INF/classes/'+p.relative_to(classes).as_posix(): p.read_bytes()
            for p in classes.rglob('*.class') if any(p.relative_to(classes).as_posix().startswith(prefix) for prefix in prefixes)}
        if not replacements:
            raise RuntimeError('Missing compiled feature classes: '+service)
        if service == 'admin':
            for version in manifest['migrationVersions']:
                migrations=list((ROOT/'backend/admin-service/src/main/resources/db/migration').glob(f'V{version}__*.sql'))
                if len(migrations)!=1:
                    raise RuntimeError('Ambiguous migration '+version)
                replacements['BOOT-INF/classes/db/migration/'+migrations[0].name]=migrations[0].read_bytes()
        if service in ['admin','ai','inspection']:
            with zipfile.ZipFile(original) as archive:
                lib=next(n for n in archive.namelist() if n.startswith('BOOT-INF/lib/common-service-lib-') and n.endswith('.jar'))
                replacements[lib]=rewrite(archive.read(lib),dict(shared))
        changed = sorted(replacements)
        artifact = folder/'service.jar'
        artifact.write_bytes(rewrite(original.read_bytes(), replacements))
        backup=f'cloudbrain-{service}:before-admin-{release.name}'
        run(['docker','tag',current['Image'],backup])
        (folder/'Dockerfile').write_text(f'FROM {backup}\nCOPY service.jar /app/services/{service}-service.jar\n',encoding='utf-8')
        (folder/'.dockerignore').write_text('*\n!Dockerfile\n!service.jar\n',encoding='utf-8')
        manifest['services'][service]={'previousImage':current['Image'],'backupTag':backup,
            'sha256':hashlib.sha256(artifact.read_bytes()).hexdigest(),'changedEntries':changed}
    with (release/'database-before.sql').open('wb') as output:
        run(['docker','exec','cloudbrain-mysql','sh','-c',
             'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqldump -uroot --single-transaction --skip-lock-tables --no-tablespaces --set-gtid-purged=OFF "$MYSQL_DATABASE"'], stdout=output)
    (release/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2),encoding='utf-8')
    print('Release prepared:',release,flush=True)
    return release


def deploy(release):
    manifest=json.loads((release/'manifest.json').read_text(encoding='utf-8'))
    project=inspect('cloudbrain-admin')['Config']['Labels']['com.docker.compose.project']
    compose=['docker','compose','-p',project,'--env-file',str(ROOT/'deploy/.env'),'-f',str(ROOT/'deploy/docker-compose.yml')]
    for service in manifest['services']:
        if inspect('cloudbrain-'+service)['Image']!=manifest['services'][service]['previousImage']:
            raise RuntimeError(service+' runtime changed since preparation; prepare a new release')
        run(['docker','build','--pull=false','-t','cloudbrain-'+service+':latest',str(release/service)])
    for service in manifest['services']:
        run(compose+['up','-d','--no-deps','--no-build','--force-recreate',service+'-service'])
        for _ in range(60):
            result=subprocess.run(['docker','logs','cloudbrain-'+service],capture_output=True)
            logs=result.stdout+result.stderr
            if f'Started {service.title()}ServiceApplication'.encode() in logs:
                break
            if b'APPLICATION FAILED TO START' in logs:
                raise RuntimeError(service+' failed to start; retained rollback image: '+manifest['services'][service]['backupTag'])
            time.sleep(2)
        else:
            raise RuntimeError(service+' did not become ready')
        if service=='admin':
            versions = manifest['migrationVersions']
            version_sql = ','.join("'"+str(int(version))+"'" for version in versions)
            if versions and sql(f"SELECT COUNT(*) FROM flyway_schema_history WHERE version IN ({version_sql}) AND success=1;").strip()!=str(len(versions)):
                raise RuntimeError('Database migrations did not finish')
        print('Ready:',service,flush=True)
    run(compose+['up','-d','--no-deps','--build','admin-web'])
    manifest['deployedAt']=datetime.now().isoformat()
    (release/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2),encoding='utf-8')
    print('Deployed admin web: http://localhost:4000',flush=True)


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--prepare',action='store_true')
    parser.add_argument('--release',type=Path)
    parser.add_argument('--services',nargs='+',choices=list(PREFIXES),default=['admin','ai','registration','prescription'])
    args=parser.parse_args()
    if args.prepare:
        prepare(args.services)
    elif args.release:
        deploy(args.release.resolve())
    else:
        parser.error('Use --prepare, then --release <directory>')
