from __future__ import annotations

import concurrent.futures
import hashlib
import json
import pathlib
import urllib.request

ROOT = pathlib.Path(r"C:\Users\Administrator\AppData\Local\Temp\aic-physionet-demo")
BASE = "https://physionet.org/files"
SETS = {
    "mimic-iv-demo/2.2": [
        "LICENSE.txt", "README.txt", "SHA256SUMS.txt", "demo_subject_id.csv",
        "hosp/admissions.csv.gz", "hosp/d_hcpcs.csv.gz", "hosp/d_icd_diagnoses.csv.gz",
        "hosp/d_icd_procedures.csv.gz", "hosp/d_labitems.csv.gz", "hosp/diagnoses_icd.csv.gz",
        "hosp/drgcodes.csv.gz", "hosp/emar.csv.gz", "hosp/emar_detail.csv.gz",
        "hosp/hcpcsevents.csv.gz", "hosp/labevents.csv.gz", "hosp/microbiologyevents.csv.gz",
        "hosp/omr.csv.gz", "hosp/patients.csv.gz", "hosp/pharmacy.csv.gz", "hosp/poe.csv.gz",
        "hosp/poe_detail.csv.gz", "hosp/prescriptions.csv.gz", "hosp/procedures_icd.csv.gz",
        "hosp/provider.csv.gz", "hosp/services.csv.gz", "hosp/transfers.csv.gz",
        "icu/caregiver.csv.gz", "icu/chartevents.csv.gz", "icu/d_items.csv.gz",
        "icu/datetimeevents.csv.gz", "icu/icustays.csv.gz", "icu/ingredientevents.csv.gz",
        "icu/inputevents.csv.gz", "icu/outputevents.csv.gz", "icu/procedureevents.csv.gz",
    ],
    "mimic-iv-ed-demo/2.2": [
        "LICENSE.txt", "SHA256SUMS.txt", "ed/diagnosis.csv.gz", "ed/edstays.csv.gz",
        "ed/medrecon.csv.gz", "ed/pyxis.csv.gz", "ed/triage.csv.gz", "ed/vitalsign.csv.gz",
    ],
}


def fetch(job: tuple[str, str]) -> dict[str, int | str]:
    dataset, relative = job
    target = ROOT / dataset / relative
    target.parent.mkdir(parents=True, exist_ok=True)
    request = urllib.request.Request(
        f"{BASE}/{dataset}/{relative}",
        headers={"User-Agent": "Cloudbrain-dataset-stager/1.0", "Accept": "*/*"},
    )
    for attempt in range(4):
        try:
            with urllib.request.urlopen(request, timeout=120) as response, target.open("wb") as stream:
                while chunk := response.read(1024 * 1024):
                    stream.write(chunk)
            return {"path": str(target.relative_to(ROOT)), "bytes": target.stat().st_size}
        except Exception:
            target.unlink(missing_ok=True)
            if attempt == 3:
                raise
    raise RuntimeError("unreachable")


def main() -> None:
    ROOT.mkdir(parents=True, exist_ok=True)
    jobs = [(dataset, relative) for dataset, files in SETS.items() for relative in files]
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        for index, _ in enumerate(pool.map(fetch, jobs), 1):
            if index % 8 == 0:
                print(f"{index}/{len(jobs)}", flush=True)
    for dataset in SETS:
        expected = {
            line.split()[1]: line.split()[0]
            for line in (ROOT / dataset / "SHA256SUMS.txt").read_text().splitlines()
            if line.strip()
        }
        for relative, digest in expected.items():
            actual = hashlib.sha256((ROOT / dataset / relative).read_bytes()).hexdigest()
            if actual != digest:
                raise ValueError(f"SHA-256 mismatch for {dataset}/{relative}")
    files = []
    for path in ROOT.rglob("*"):
        if path.is_file():
            files.append({
                "path": str(path.relative_to(ROOT)).replace("\\", "/"),
                "bytes": path.stat().st_size,
                "sha256": hashlib.sha256(path.read_bytes()).hexdigest(),
            })
    (ROOT / "provenance.json").write_text(json.dumps({
        "schema": "aic-physionet-demo-download-v1",
        "sources": [
            {"name": "MIMIC-IV Demo", "version": "2.2", "url": "https://physionet.org/content/mimic-iv-demo/2.2/", "license": "ODbL-1.0", "clinicalUse": False},
            {"name": "MIMIC-IV-ED Demo", "version": "2.2", "url": "https://physionet.org/content/mimic-iv-ed-demo/2.2/", "license": "ODbL-1.0", "clinicalUse": False},
        ],
        "files": files,
    }, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"files": len(files), "bytes": sum(int(item["bytes"]) for item in files)}))


if __name__ == "__main__":
    main()
