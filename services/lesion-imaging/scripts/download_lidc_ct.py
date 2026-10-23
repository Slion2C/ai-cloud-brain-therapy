"""Download selected LIDC CT series with a bulk anonymous S3 transfer.

The script downloads one deterministic diagnostic series per catalog patient.
It preserves the IDC series metadata and validates instance counts, but does
not build volumes or an active FAISS snapshot.
"""

from __future__ import annotations

import argparse
import json
import shutil
import subprocess
import urllib.request
from pathlib import Path
from typing import Any


API_ROOT = "https://api.imaging.datacommons.cancer.gov/v3"
SOURCE = "https://www.cancerimagingarchive.net/collection/lidc-idri/"


def _post(path: str, payload: dict[str, Any]) -> dict[str, Any]:
    request = urllib.request.Request(
        f"{API_ROOT}/{path.lstrip('/')}",
        data=json.dumps(payload).encode("utf-8"),
        headers={"Accept": "application/json", "Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(request, timeout=120) as response:
        return json.load(response)


def _manifest() -> dict[str, dict[str, Any]]:
    rows: list[dict[str, Any]] = []
    page = 0
    while True:
        result = _post(
            "cohort/manifest",
            {
                "filters": {"terms": {"collection_id": ["lidc_idri"], "Modality": ["CT"]}},
                "page": page,
                "page_size": 100,
                "include_rows": True,
            },
        )
        batch = result.get("series", [])
        rows.extend(batch)
        if not batch or len(rows) >= int(result.get("total_series") or len(rows)):
            break
        page += 1
    return {str(row["crdc_series_uuid"]): row for row in rows if row.get("crdc_series_uuid")}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--catalog", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()
    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    records = catalog.get("records", [])
    if not 1 <= len(records) <= 1010:
        raise ValueError("catalog must contain between 1 and 1010 patients")
    manifest = _manifest()
    selected = []
    for record in records:
        patient = str(record["subjectId"])
        series_uuid = str(record["ctSeries"]["crdcSeriesUuid"])
        if series_uuid not in manifest:
            raise ValueError(f"missing IDC CT series for {patient}: {series_uuid}")
        row = manifest[series_uuid]
        selected.append({"patientId": patient, "series": row})
    expected_bytes = sum(round(float(item["series"].get("series_size_MB") or 0) * 1_000_000) for item in selected)
    expected_instances = sum(int(item["series"].get("instanceCount") or 0) for item in selected)
    summary = {
        "patients": len(selected),
        "series": len(selected),
        "expectedInstances": expected_instances,
        "expectedBytes": expected_bytes,
        "expectedGiB": expected_bytes / 1024**3,
    }
    if args.dry_run:
        print(json.dumps(summary, ensure_ascii=False))
        return
    args.output.mkdir(parents=True, exist_ok=True)
    commands_path = args.output.with_suffix(".s5cmd.txt")
    commands = []
    for item in selected:
        patient = item["patientId"]
        row = item["series"]
        series_uuid = str(row["crdc_series_uuid"])
        target = args.output / patient / "CT" / series_uuid
        target.mkdir(parents=True, exist_ok=True)
        source = str(row.get("series_aws_url") or f"s3://idc-open-data/{series_uuid}/*")
        commands.append(f"cp --if-size-differ {source} {target}/")
    commands_path.write_text("\n".join(commands) + "\n", encoding="utf-8")
    s5cmd = shutil.which("s5cmd") or "/root/miniconda3/envs/cloudbrain-lesion/bin/s5cmd"
    subprocess.run([s5cmd, "--no-sign-request", "run", str(commands_path)], check=True)
    validation = []
    for item in selected:
        patient = item["patientId"]
        row = item["series"]
        target = args.output / patient / "CT" / str(row["crdc_series_uuid"])
        files = list(target.glob("*.dcm"))
        actual_bytes = sum(path.stat().st_size for path in files)
        expected_count = int(row.get("instanceCount") or 0)
        validation.append({
            "patientId": patient,
            "seriesInstanceUID": row.get("SeriesInstanceUID"),
            "crdcSeriesUuid": row.get("crdc_series_uuid"),
            "expectedInstances": expected_count,
            "actualInstances": len(files),
            "expectedBytes": round(float(row.get("series_size_MB") or 0) * 1_000_000),
            "actualBytes": actual_bytes,
            "complete": len(files) == expected_count and actual_bytes > 0,
        })
    result = {
        "schema": "lidc-ct-download-v1",
        "source": SOURCE,
        "catalog": str(args.catalog),
        "summary": summary,
        "actualBytes": sum(item["actualBytes"] for item in validation),
        "actualGiB": sum(item["actualBytes"] for item in validation) / 1024**3,
        "completePatients": sum(item["complete"] for item in validation),
        "validation": validation,
        "technicalOnly": True,
        "limitation": "CT 尚未与 SEG/SR 逐层匹配，不能直接进入 FAISS。",
    }
    (args.output / "provenance.json").write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({k: result[k] for k in ("actualBytes", "actualGiB", "completePatients")}, ensure_ascii=False))


if __name__ == "__main__":
    main()
