"""Update local exam services from packaged jars, preserving infrastructure and data.
Builds on the existing runtime images; admin Flyway migrations run before inspection/AI restart.
"""
import argparse
import json
import shutil
import subprocess
import tempfile
import time
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def run(args, **kwargs):
    return subprocess.run(args, check=True, **kwargs)


def inspect(name):
    return json.loads(subprocess.check_output(['docker', 'inspect', name]))[0]


def sql(query):
    return subprocess.check_output(['docker', 'exec', '-i', 'cloudbrain-mysql', 'sh', '-c',
        'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot -N -B "$MYSQL_DATABASE"'], input=query.encode()).decode()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--inspect', action='store_true')
    parser.add_argument('--services', nargs='+', choices=['admin', 'inspection', 'ai'], default=['admin', 'inspection', 'ai'])
    args = parser.parse_args()
    project = inspect('cloudbrain-admin')['Config']['Labels']['com.docker.compose.project']
    if args.inspect:
        print('Compose project:', project)
        print(sql('SELECT version,success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 4;'))
        print(sql("SELECT COLUMN_NAME FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='exam_item' AND column_name='exam_profile_code';"))
        if '24' in sql('SELECT version FROM flyway_schema_history WHERE success=1;').split():
            print(sql("SELECT scene,vector_status,COUNT(*) FROM rag_document WHERE scene LIKE 'EXAM_%' GROUP BY scene,vector_status;"))
        return
    compose = ['docker', 'compose', '-p', project, '--env-file', str(ROOT/'deploy/.env'), '-f', str(ROOT/'deploy/docker-compose.yml')]
    # Validate every artifact before restarting any service. Plain Maven jars are not executable.
    for service in args.services:
        jar = ROOT / f'backend/{service}-service/target/{service}-service-0.0.1-SNAPSHOT.jar'
        with zipfile.ZipFile(jar) as archive:
            if not any(name.startswith('BOOT-INF/classes/') for name in archive.namelist()):
                raise RuntimeError('Executable jar required. Run Maven package spring-boot:repackage first: '+service)
    for service in args.services:
        jar = ROOT / f'backend/{service}-service/target/{service}-service-0.0.1-SNAPSHOT.jar'
        if not jar.is_file():
            raise RuntimeError('Package services before deployment: '+service)
        previous = inspect('cloudbrain-'+service)['Image']
        run(['docker','tag',previous,'cloudbrain-'+service+':before-exam-workflow'])
        with tempfile.TemporaryDirectory(prefix='exam-local-') as tmp:
            directory=Path(tmp)
            shutil.copy2(jar,directory/'service.jar')
            (directory/'Dockerfile').write_text(f'FROM cloudbrain-{service}:before-exam-workflow\nCOPY service.jar /app/services/{service}-service.jar\n',encoding='utf-8')
            run(['docker','build','--pull=false','-t','cloudbrain-'+service+':latest',tmp])
        run(compose+['up','-d','--no-deps','--no-build','--force-recreate',service+'-service'])
        # A recreated container is not yet a ready Spring application.
        started = f'Started {service.title()}ServiceApplication'.encode()
        for _ in range(60):
            logs = subprocess.run(['docker','logs','cloudbrain-'+service],capture_output=True)
            if started in logs.stdout + logs.stderr:
                break
            time.sleep(2)
        else:
            raise RuntimeError(service+' application did not become ready; check container logs')
        if service=='admin':
            for _ in range(24):
                if sql("SELECT COUNT(*) FROM flyway_schema_history WHERE version IN ('23','24','25','26','27','28') AND success=1;").strip()=='6':
                    print('V23–V28 applied successfully',flush=True)
                    break
                time.sleep(2)
            else:
                raise RuntimeError('Admin migration not ready; dependent services were not restarted')
        print('Updated '+service,flush=True)


if __name__=='__main__':
    main()
