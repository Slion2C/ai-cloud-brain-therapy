"""Download a small, explicitly selected IDC collection batch.

The script is intentionally source-oriented: it queries IDC manifests and the
collection clinical table, prefers radiologist-corrected segmentations when
available, and writes raw DICOM objects plus provenance.  It does not create
ROI arrays or publish an index.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import hashlib
import json
import os
import time
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Any


API_ROOT = "https://api.imaging.datacommons.cancer.gov/v3"
S3_ROOT = "https://idc-open-data.s3.amazonaws.com"


def opener(proxy: str | None) -> urllib.request.OpenerDirector:
    return urllib.request.build_opener(urllib.request.ProxyHandler({"http": proxy, "https": proxy}) if proxy else urllib.request.ProxyHandler())


def post_json(client: urllib.request.OpenerDirector, url: str, payload: dict[str, Any]) -> dict[str, Any]:
    request = urllib.request.Request(url, data=json.dumps(payload).encode(), method="POST", headers={"Accept": "application/json", "Content-Type": "application/json"})
    with client.open(request, timeout=120) as response:
        return json.load(response)


def manifest(client: urllib.request.OpenerDirector, collection: str, modality: str) -> list[dict[str, Any]]:
    return post_json(client, f"{API_ROOT}/cohort/manifest", {"filters": {"terms": {"collection_id": [collection], "Modality": [modality]}}, "page": 0, "page_size": 500, "include_rows": True})["series"]


def objects(client: urllib.request.OpenerDirector, uuid: str) -> list[dict[str, Any]]:
    query = urllib.parse.urlencode({"list-type": "2", "prefix": f"{uuid}/"})
    root = ET.fromstring(client.open(f"{S3_ROOT}/?{query}", timeout=120).read())
    ns = "{http://s3.amazonaws.com/doc/2006-03-01/}"
    return [{"key": item.findtext(f"{ns}Key"), "size": int(item.findtext(f"{ns}Size")), "etag": item.findtext(f"{ns}ETag", "").strip('"')} for item in root.findall(f"{ns}Contents")]


def download(client: urllib.request.OpenerDirector, item: dict[str, Any], target: Path) -> dict[str, Any]:
    target.parent.mkdir(parents=True, exist_ok=True)
    if target.exists() and target.stat().st_size == item["size"]:
        digest = hashlib.sha256(target.read_bytes()).hexdigest()
        return {**item, "path": str(target), "sha256": digest, "reused": True}
    temporary = target.with_suffix(target.suffix + ".part")
    url = f"{S3_ROOT}/{urllib.parse.quote(item['key'], safe='/')}"
    last: Exception | None = None
    for attempt in range(1, 6):
        try:
            temporary.unlink(missing_ok=True)
            digest = hashlib.sha256()
            with client.open(urllib.request.Request(url), timeout=120) as response, temporary.open("wb") as stream:
                while chunk := response.read(1024 * 1024):
                    stream.write(chunk)
                    digest.update(chunk)
            if temporary.stat().st_size != item["size"]:
                raise ValueError("size mismatch")
            temporary.replace(target)
            return {**item, "path": str(target), "sha256": digest.hexdigest(), "reused": False}
        except Exception as exc:
            last = exc
            temporary.unlink(missing_ok=True)
            time.sleep(attempt)
    raise RuntimeError(f"download failed for {item['key']}: {last}")


def choose(rows: list[dict[str, Any]], patients: set[str], kind: str) -> dict[str, dict[str, Any]]:
    selected: dict[str, dict[str, Any]] = {}
    for row in rows:
        patient = str(row.get("PatientID", ""))
        if patient not in patients:
            continue
        description = str(row.get("SeriesDescription") or "")
        if kind == "seg":
            score = 100 if "corrected" in description.lower() else (10 if "radiologist" in description.lower() else 0)
        else:
            score = int(row.get("instanceCount") or 0)
            if "topogram" in description.lower() or "scout" in description.lower():
                score -= 100000
        if patient not in selected or score > selected[patient]["_score"]:
            selected[patient] = {**row, "_score": score}
    missing = patients - set(selected)
    if missing:
        raise ValueError(f"missing {kind} series for {sorted(missing)}")
    return selected


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--collection", required=True)
    parser.add_argument("--clinical-table", required=True)
    parser.add_argument("--patients", required=True, help="comma-separated public PatientID values")
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--proxy", default=os.environ.get("HTTPS_PROXY") or os.environ.get("HTTP_PROXY"))
    parser.add_argument("--workers", type=int, default=8)
    args = parser.parse_args()
    patients = {value.strip() for value in args.patients.split(",") if value.strip()}
    if not patients or len(patients) > 20 or not 1 <= args.workers <= 16:
        raise ValueError("patients must contain 1-20 IDs and workers must be 1-16")
    args.output.mkdir(parents=True, exist_ok=True)
    client = opener(args.proxy)
    ct_series = choose(manifest(client, args.collection, "CT"), patients, "ct")
    seg_series = choose(manifest(client, args.collection, "SEG"), patients, "seg")
    clinical = post_json(client, f"{API_ROOT}/sql", {"sql": f"SELECT * FROM clinical.{args.clinical_table}"})
    clinical_by_patient: dict[str, list[dict[str, Any]]] = {}
    for row in clinical.get("rows", []):
        patient = str(row.get("dicom_patient_id"))
        if patient in patients:
            clinical_by_patient.setdefault(patient, []).append(row)
    records = []
    for patient in sorted(patients):
        if patient not in clinical_by_patient:
            raise ValueError(f"missing clinical row for {patient}")
        root = args.output / patient
        files = []
        for kind, series in (("ct", ct_series[patient]), ("seg", seg_series[patient])):
            jobs = [(item, root / kind / Path(item["key"]).name) for item in objects(client, series["crdc_series_uuid"])]
            with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
                downloaded = list(pool.map(lambda job: download(opener(args.proxy), job[0], job[1]), jobs))
            for item in downloaded:
                item["path"] = str(Path(item["path"]).relative_to(args.output))
            files.append({"kind": kind, "series": series, "objects": downloaded})
        record = {"patientId": patient, "ct": files[0], "seg": files[1], "clinicalRows": clinical_by_patient[patient], "clinical": clinical_by_patient[patient][0]}
        (root / "source-record.json").write_text(json.dumps(record, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        records.append(record)
        print(f"{patient}: {len(files[0]['objects'])} CT + {len(files[1]['objects'])} SEG", flush=True)
    provenance = {"schema": "idc-selected-download-v1", "collection": args.collection, "clinicalTable": args.clinical_table, "patients": sorted(patients), "ctSeries": ct_series, "segSeries": seg_series, "clinical": clinical, "records": records, "proxyUsed": bool(args.proxy), "downloadedAtEpoch": int(time.time())}
    (args.output / "provenance.json").write_text(json.dumps(provenance, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"patients": len(records), "ctObjects": sum(len(row["ct"]["objects"]) for row in records), "segObjects": sum(len(row["seg"]["objects"]) for row in records)}))


if __name__ == "__main__":
    main()
