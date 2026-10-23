"""Scoped device workflow deployment; preserve other running clinical features and back up before migration."""
import argparse
import importlib.util
from pathlib import Path

spec = importlib.util.spec_from_file_location('admin_deploy', Path(__file__).with_name('deploy-admin-local.py'))
deploy = importlib.util.module_from_spec(spec)
spec.loader.exec_module(deploy)

if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--prepare', action='store_true')
    parser.add_argument('--release', type=Path)
    args = parser.parse_args()
    if args.prepare:
        deploy.PREFIXES['admin'] = ['com/cloudbrain/admin/controller/AdminManagementController']
        deploy.PREFIXES['inspection'] = ['com/cloudbrain/device/',
            'com/cloudbrain/examorder/service/ExamOrderService', 'com/cloudbrain/examorder/controller/ExamOrderController']
        deploy.prepare(['admin', 'inspection'], ['32'], ['InspectionInternalClient'])
    elif args.release:
        deploy.deploy(args.release.resolve())
    else:
        parser.error('Use --prepare, then --release <directory>')
