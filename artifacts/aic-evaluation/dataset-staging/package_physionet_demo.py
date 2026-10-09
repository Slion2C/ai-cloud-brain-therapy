from __future__ import annotations

import hashlib
import json
import pathlib
import tarfile
import time

ROOT = pathlib.Path(r"C:\Users\Administrator\AppData\Local\Temp\aic-physionet-demo")
SELECTED = [
    "mimic-iv-demo/2.2/LICENSE.txt", "mimic-iv-demo/2.2/README.txt", "mimic-iv-demo/2.2/SHA256SUMS.txt", "mimic-iv-demo/2.2/demo_subject_id.csv",
    "mimic-iv-demo/2.2/hosp/admissions.csv.gz", "mimic-iv-demo/2.2/hosp/d_labitems.csv.gz", "mimic-iv-demo/2.2/hosp/labevents.csv.gz", "mimic-iv-demo/2.2/hosp/patients.csv.gz", "mimic-iv-demo/2.2/hosp/pharmacy.csv.gz", "mimic-iv-demo/2.2/hosp/prescriptions.csv.gz", "mimic-iv-demo/2.2/hosp/diagnoses_icd.csv.gz", "mimic-iv-demo/2.2/hosp/d_icd_diagnoses.csv.gz",
    "mimic-iv-ed-demo/2.2/LICENSE.txt", "mimic-iv-ed-demo/2.2/SHA256SUMS.txt", "mimic-iv-ed-demo/2.2/ed/diagnosis.csv.gz", "mimic-iv-ed-demo/2.2/ed/edstays.csv.gz", "mimic-iv-ed-demo/2.2/ed/triage.csv.gz", "mimic-iv-ed-demo/2.2/ed/vitalsign.csv.gz",
]


def main() -> None:
    records = []
    for relative in SELECTED:
        path = ROOT / relative
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        records.append({"path": relative, "bytes": path.stat().st_size, "sha256": digest})
    provenance = {
        "schema": "aic-physionet-demo-download-v1",
        "downloadedAtEpoch": int(time.time()),
        "sources": [
            {"name": "MIMIC-IV Demo", "version": "2.2", "url": "https://physionet.org/content/mimic-iv-demo/2.2/", "license": "ODbL-1.0", "clinicalUse": False, "tables": ["hosp/labevents", "hosp/d_labitems", "hosp/prescriptions", "hosp/pharmacy"]},
            {"name": "MIMIC-IV-ED Demo", "version": "2.2", "url": "https://physionet.org/content/mimic-iv-ed-demo/2.2/", "license": "ODbL-1.0", "clinicalUse": False, "tables": ["ed/triage", "ed/diagnosis", "ed/edstays", "ed/vitalsign"]},
        ],
        "files": records,
        "limitations": ["Demo subset is deidentified and open access but small; it is a technical/evaluation source, not a clinical validation cohort.", "Do not merge with internal patient cases or use as a clinical ground truth without expert annotation."],
    }
    (ROOT / "selected-provenance.json").write_text(json.dumps(provenance, ensure_ascii=False, indent=2), encoding="utf-8")
    archive = ROOT / "mimic-demos-selected.tar.gz"
    with tarfile.open(archive, "w:gz") as tar:
        for relative in SELECTED + ["selected-provenance.json"]:
            tar.add(ROOT / relative, arcname=relative)
    print(json.dumps({"archive": str(archive), "bytes": archive.stat().st_size, "files": len(SELECTED)}))


if __name__ == "__main__":
    main()
