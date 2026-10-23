"""Resume staged ROI encoding and launch the held-out ranking experiment."""
from __future__ import annotations
import argparse
import json
import os
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from lesion.models import manifest
from scripts.evaluate_staged_lidc import encode_rows, main as evaluate_main
from scripts.stage_lidc_rois import write_json

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--stage-root",type=Path,required=True)
    p.add_argument("--output",type=Path,required=True)
    p.add_argument("--expected-patients",type=int,default=1000)
    p.add_argument("--staging-pid",type=int)
    p.add_argument("--queries-per-split",type=int,default=50)
    a=p.parse_args()
    a.output.mkdir(parents=True,exist_ok=True)
    def state(phase,**extra):
        write_json(a.output/"pipeline-state.json",{"phase":phase,"updatedAt":datetime.now(timezone.utc).isoformat(),
                   "expectedPatients":a.expected_patients,"activeIndexModified":False,**extra})
    seen=set()
    cfg=manifest()
    started=time.monotonic()
    try:
        state("ENCODING_AVAILABLE_ROIS")
        while True:
            pending=[]
            for path in sorted(a.stage_root.glob("*/patient-result.json")):
                if path.parent.name in seen:
                    continue
                receipt=json.loads(path.read_text(encoding="utf-8"))
                if receipt.get("complete"):
                    pending.extend(receipt["records"])
                    seen.add(path.parent.name)
            if pending:
                encode_rows(pending,a.output,cfg)
            state("ENCODING_AVAILABLE_ROIS",processedPatientReceipts=len(seen),
                  cachedEmbeddings=len(list((a.output/"embedding-cache").glob("*.npy"))))
            report_path=a.stage_root/"staging-report.json"
            if report_path.exists():
                report=json.loads(report_path.read_text())
                if report["processedPatients"]==a.expected_patients:
                    rows=json.loads((a.stage_root/"candidate-manifest.json").read_text())
                    if len(rows)!=report["uniqueLesions"]:
                        raise ValueError("Staging aggregate count mismatch")
                    break
            if a.staging_pid:
                try:
                    os.kill(a.staging_pid,0)
                except ProcessLookupError:
                    raise RuntimeError("Staging exited without the complete expected-patient report")
            if time.monotonic()-started>12*3600:
                raise TimeoutError("Staging deadline exceeded; cached embeddings remain resumable")
            time.sleep(20)
        state("RANKING",stagedLesions=len(rows),processedPatientReceipts=len(seen))
        sys.argv=["evaluate_staged_lidc","--manifest",str(a.stage_root/"candidate-manifest.json"),
                  "--output",str(a.output),"--queries-per-split",str(a.queries_per_split)]
        evaluate_main()
        state("COMPLETE",elapsedSeconds=time.monotonic()-started)
    except Exception as exc:
        state("FAILED",error=f"{type(exc).__name__}: {exc}")
        raise

if __name__=="__main__":
    main()
