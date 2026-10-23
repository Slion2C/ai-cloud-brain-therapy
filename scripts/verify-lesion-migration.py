"""Validate V30 against an empty disposable schema, without changing patient data or Flyway history."""
import importlib.util
import json
from pathlib import Path
import subprocess
import uuid

root=Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('exam_migrations',root/'scripts/verify-exam-migrations.py')
module=importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)
schema='lesion_check_'+uuid.uuid4().hex[:12]
source=subprocess.check_output(['docker','exec','cloudbrain-mysql','printenv','MYSQL_DATABASE'],text=True).strip()
if not source or not source.replace('_','').isalnum():raise RuntimeError('Invalid database name')
module.mysql(f'CREATE DATABASE `{schema}` CHARACTER SET utf8mb4;')
try:
    migration=(root/'backend/admin-service/src/main/resources/db/migration/V30__exam_lesion_workflow.sql').read_text(encoding='utf-8')
    module.mysql(f'USE `{schema}`;CREATE TABLE exam_order LIKE `{source}`.exam_order;'+migration)
    rows=module.mysql(f"SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='{schema}' AND table_name='exam_lesion_session';").strip()
    assert int(rows)==16,rows
    print(json.dumps({'migration':'V30','status':'PASS','applicationDatabaseChanged':False}))
finally:
    module.mysql(f'DROP DATABASE `{schema}`;')
