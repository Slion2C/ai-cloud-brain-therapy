"""Technical retrieval verification, including exclusion of the query subject."""
import argparse
import json
import os
import sys
import time
from pathlib import Path

import httpx
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from lesion.algorithms import crops

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--manifest', required=True)
    parser.add_argument('--output', required=True)
    parser.add_argument('--url', default='http://127.0.0.1:8097')
    args = parser.parse_args()
    rows = json.loads(Path(args.manifest).read_text(encoding='utf-8'))
    outcomes = []
    with httpx.Client(base_url=args.url, headers={'Authorization': 'Bearer '+os.environ['LESION_SERVICE_TOKEN']}, timeout=180, trust_env=False) as client:
        def post(path, body):
            response = client.post(path, json=body)
            response.raise_for_status()
            return response.json()
        for row in rows:
            start = time.monotonic()
            volume = np.load(row['volumePath'], allow_pickle=False)
            metadata = json.loads(Path(row['metadataPath']).read_text(encoding='utf-8'))
            images = crops(volume, row['box'], metadata['spacing'])
            encoded = post('/gpu/encode', {'queries': [{'lesionId': 'QUERY', 'images': images}]})
            encode_seconds = time.monotonic()-start
            # The generic query tests the route only; it is not a clinical relevance label.
            query = {'lesionId':'QUERY','anatomy':'肺','description':'肺结节，公开人工标注区域','measurement':'', 'origin':'DOCTOR','confidence':1}
            request = {'lesions':[query], 'vectors':encoded['vectors'], 'encoderVersion':encoded['encoderVersion'], 'excludedSubjects':[]}
            result = post('/gpu/retrieve', request)
            matches = result['matches'][0]['cases']
            assert any(r['evidenceId'] == row['evidenceId'] for r in matches), 'self retrieval failed'
            request['excludedSubjects'] = [row['subjectId']]
            excluded = post('/gpu/retrieve', request)
            assert all(r['subjectId'] != row['subjectId'] for m in excluded['matches'] for r in m['cases']), 'subject leakage'
            assert post('/evidence/validate', {'ids':[r['evidenceId'] for r in matches]})['valid']
            assert not post('/evidence/validate', {'ids':['NONEXISTENT-DEMO-EVIDENCE']})['valid']
            outcomes.append({'caseId':row['caseId'], 'dimensions':len(encoded['vectors'][0]), 'snapshot':result['snapshot'],
                             'selfRetrievalStatus':result['status'], 'selfMatches':[{'caseId':r['caseId'], 'similarity':r['similarity'], 'rerankScore':r['rerankScore']} for r in matches],
                             'subjectExcludedStatus':excluded['status'], 'subjectExcludedMatches':sum(len(m['cases']) for m in excluded['matches']),
                             'subjectExcludedCaseIds':[r['caseId'] for m in excluded['matches'] for r in m['cases']],
                             'encodingSeconds':encode_seconds, 'retrievalTimings':result['timings'], 'totalSeconds':time.monotonic()-start})
    summary = {'technicalVerificationOnly':True, 'clinicalEvaluation':False, 'caseCount':len(rows), 'results':outcomes,
               'limitation':'Technical lookup, reranking, evidence validation and subject exclusion only. Returned candidates are not clinically labeled relevant; no Recall@K or SOTA performance claim.'}
    Path(args.output).write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps(summary,ensure_ascii=False))

if __name__=='__main__': main()
