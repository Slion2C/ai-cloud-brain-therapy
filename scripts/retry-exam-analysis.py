"""Retry a failed analysis via the normal doctor task API; never confirms findings or submits a report."""
import argparse
import json
import os
import time
import urllib.request


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--order-id', type=int, required=True)
    args = parser.parse_args()
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    token = None

    def call(path, body=None):
        headers = {'Content-Type': 'application/json'}
        if token:
            headers['Authorization'] = 'Bearer ' + token
        req = urllib.request.Request('http://localhost:8080' + path,
            data=None if body is None else json.dumps(body).encode(), headers=headers)
        with opener.open(req, timeout=30) as response:
            result = json.load(response)
        if result['code'] != 200:
            raise RuntimeError('Task API rejected operation; code=' + str(result['code']))
        return result['data']

    session = call('/api/doctor/login', {'username': os.getenv('EXAM_SMOKE_USERNAME', 'exam001'),
        'password': os.getenv('EXAM_SMOKE_PASSWORD', '123456')})
    token = session['token']
    base = f'/api/exam-order/exam-doctor/ai/{args.order_id}'
    tasks = call(base + '/tasks')
    latest = next(t for t in tasks if t['kind'] == 'ANALYSIS')
    if latest['status'] != 'FAILED' or any(t['status'] in ['PENDING', 'RUNNING', 'SUCCEEDED', 'ADOPTED'] for t in tasks):
        raise RuntimeError('Retry requires a failed latest analysis and no active or successful task; nothing changed')
    task = call(base + '/analysis', {k: latest[k] for k in ['selections', 'scope', 'clinicalContext']})
    print(json.dumps({'taskId': task['id'], 'status': task['status'], 'orderId': args.order_id}), flush=True)
    started = time.monotonic()
    while task['status'] in ['PENDING', 'RUNNING'] and time.monotonic() - started < 360:
        time.sleep(2)
        task = call(base + '/tasks/' + str(task['id']))
    result = {'taskId': task['id'], 'status': task['status'], 'elapsedSeconds': round(time.monotonic()-started, 1),
        'confirmedByScript': False, 'reportSubmitted': False}
    if task['status'] == 'SUCCEEDED':
        result['findingCount'] = len(task['result']['analysis']['findings'])
    print(json.dumps(result), flush=True)
    if task['status'] != 'SUCCEEDED':
        raise SystemExit(1)


if __name__ == '__main__':
    main()
