"""Validate V23/V24 in a disposable schema using the local Docker MySQL.
Does not migrate the application database or copy patient records. Credentials are never printed.
"""
import json
from pathlib import Path
import subprocess
import uuid


def mysql(sql):
    result = subprocess.run(['docker', 'exec', '-i', 'cloudbrain-mysql', 'sh', '-c',
                             'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -uroot --default-character-set=utf8mb4 -N -B'],
                            input=sql, capture_output=True, text=True, encoding='utf-8', timeout=60)
    if result.returncode:
        raise RuntimeError(result.stderr[:1500])
    return result.stdout


def main():
    schema = 'exam_ai_check_' + uuid.uuid4().hex[:12]
    source = subprocess.run(['docker', 'exec', 'cloudbrain-mysql', 'printenv', 'MYSQL_DATABASE'],
                            capture_output=True, text=True, timeout=15).stdout.strip()
    if not source or not source.replace('_', '').isalnum():
        raise RuntimeError('Cannot determine local deployment schema')
    mysql(f'CREATE DATABASE `{schema}` CHARACTER SET utf8mb4;')
    try:
        tables = ['exam_item', 'exam_order', 'exam_result', 'rag_document', 'rag_chunk']
        sql = ''.join(f'CREATE TABLE `{schema}`.`{t}` LIKE `{source}`.`{t}`;' for t in tables)
        # Reference catalog only, never patient orders/results.
        sql += f'INSERT INTO `{schema}`.exam_item SELECT * FROM `{source}`.exam_item;USE `{schema}`;'
        base = Path(__file__).resolve().parents[1] / 'backend/admin-service/src/main/resources/db/migration'
        sql += (base / 'V23__exam_ai_review_workflow.sql').read_text(encoding='utf-8')
        sql += (base / 'V24__exam_workflow_knowledge.sql').read_text(encoding='utf-8')
        mysql(sql)
        counts = mysql(f'USE `{schema}`;SELECT COUNT(DISTINCT exam_profile_code) FROM exam_item;SELECT COUNT(*) FROM rag_document;SELECT COUNT(*) FROM rag_chunk;').split()
        assert counts == ['4', '8', '8'], counts
        print(json.dumps({'status': 'PASS', 'profiles': 4, 'seedDocuments': 8, 'seedChunks': 8, 'applicationDatabaseChanged': False}))
    finally:
        # schema is generated above, never sourced from external input.
        mysql(f'DROP DATABASE `{schema}`;')


if __name__ == '__main__':
    main()
