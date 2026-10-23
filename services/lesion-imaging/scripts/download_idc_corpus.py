"""Download an auditable subset of public IDC CT/SEG data.

The downloader keeps source metadata beside the original DICOM objects.  It
does not infer diagnoses and never writes a reviewed lesion manifest or an
active FAISS snapshot.  A HTTP(S) proxy can be supplied with ``--proxy`` (or
the usual ``HTTPS_PROXY`` environment variable).
"""

from __future__ import annotations

import argparse
import concurrent.futures
import hashlib
import json
import os
import sys
import time
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Any


API_ROOT = "https://api.imaging.datacommons.cancer.gov/v3"
S3_ROOT = "https://idc-open-data.s3.amazonaws.com"
COLLECTION = "lung_fused_ct_pathology"
SEG_DESCRIPTION = "Nodule Segmentation from majority voting based on 3 rater manual"


def _opener(proxy: str | None) -> urllib.request.OpenerDirector:
    handlers: list[Any] = []
    if proxy:
        handlers.append(urllib.request.ProxyHandler({"http": proxy, "https": proxy}))
    else:
        handlers.append(urllib.request.ProxyHandler())
    return urllib.request.build_opener(*handlers)


def _request(opener: urllib.request.OpenerDirector, url: str, *, method: str = "GET", body: bytes | None = None) -> bytes:
    request = urllib.request.Request(url, data=body, method=method, headers={"Accept": "application/json"})
    with opener.open(request, timeout=120) as response:
        return response.read()


def _json(opener: urllib.request.OpenerDirector, url: str, payload: dict[str, Any] | None = None) -> dict[str, Any]:
    body = json.dumps(payload).encode("utf-8") if payload is not None else None
    if body is not None:
        request = urllib.request.Request(url, data=body, method="POST", headers={"Accept": "application/json", "Content-Type": "application/json"})
        with opener.open(request, timeout=120) as response:
            return json.load(response)
    return json.loads(_request(opener, url).decode("utf-8"))


def _manifest(opener: urllib.request.OpenerDirector, modality: str) -> dict[str, Any]:
    return _json(opener, f"{API_ROOT}/cohort/manifest", {
        "filters": {"terms": {"collection_id": [COLLECTION], "Modality": [modality]}},
        "page": 0,
        "page_size": 100,
        "include_rows": True,
    })


def _clinical(opener: urllib.request.OpenerDirector) -> dict[str, Any]:
    return _json(opener, f"{API_ROOT}/sql", {"sql": "SELECT * FROM clinical.lung_fused_ct_pathology_clinical"})


def _choose_ct(rows: list[dict[str, Any]], seg_by_patient: dict[str, dict[str, Any]]) -> dict[str, dict[str, Any]]:
    """Choose one thin, diagnostic CT series per patient.

    The choice is deterministic and only uses IDC manifest metadata.  A later
    DICOM/SEG geometry check remains mandatory before clinical review.
    """
    selected: dict[str, dict[str, Any]] = {}
    for row in rows:
        description = str(row.get("SeriesDescription") or "").lower()
        if int(row.get("instanceCount") or 0) < 20:
            continue
        if "topogram" in description or "scout" in description:
            continue
        score = 0
        seg = seg_by_patient.get(str(row["PatientID"]))
        if seg and int(row.get("instanceCount") or 0) == int(seg.get("instanceCount") or -1):
            score += 100
        if seg and row.get("StudyInstanceUID") == seg.get("StudyInstanceUID"):
            score += 20
        if "lung" in description:
            score += 4
        if "thorax" in description or "chest" in description:
            score += 2
        if "2.0" in description:
            score += 2
        score += min(int(row.get("instanceCount") or 0), 500) / 1000
        patient = str(row["PatientID"])
        previous = selected.get(patient)
        if previous is None or score > previous["_selectionScore"]:
            selected[patient] = {**row, "_selectionScore": score}
    if len(selected) != 6:
        raise RuntimeError(f"expected six patients with a diagnostic CT, got {len(selected)}")
    return selected


def _choose_seg(rows: list[dict[str, Any]]) -> dict[str, dict[str, Any]]:
    selected = {}
    for row in rows:
        if str(row.get("SeriesDescription") or "") != SEG_DESCRIPTION:
            continue
        selected[str(row["PatientID"])] = row
    if len(selected) != 6:
        raise RuntimeError(f"expected six majority-vote SEG series, got {len(selected)}")
    return selected


def _list_objects(opener: urllib.request.OpenerDirector, uuid: str) -> list[dict[str, Any]]:
    query = urllib.parse.urlencode({"list-type": "2", "prefix": f"{uuid}/"})
    root = ET.fromstring(_request(opener, f"{S3_ROOT}/?{query}"))
    namespace = "{http://s3.amazonaws.com/doc/2006-03-01/}"
    objects = []
    for item in root.findall(f"{namespace}Contents"):
        key = item.findtext(f"{namespace}Key")
        size = item.findtext(f"{namespace}Size")
        etag = item.findtext(f"{namespace}ETag", "").strip('"')
        if key and size:
            objects.append({"key": key, "size": int(size), "etag": etag})
    return objects


def _download(opener: urllib.request.OpenerDirector, obj: dict[str, Any], target: Path) -> dict[str, Any]:
    target.parent.mkdir(parents=True, exist_ok=True)
    if target.exists() and target.stat().st_size == obj["size"]:
        digest = hashlib.sha256(target.read_bytes()).hexdigest()
        return {**obj, "path": str(target), "sha256": digest, "reused": True}
    url = f"{S3_ROOT}/{urllib.parse.quote(obj['key'], safe='/')}"
    temporary = target.with_suffix(target.suffix + ".part")
    last_error: Exception | None = None
    for attempt in range(1, 6):
        try:
            digest = hashlib.sha256()
            temporary.unlink(missing_ok=True)
            with opener.open(urllib.request.Request(url), timeout=120) as response, temporary.open("wb") as stream:
                while chunk := response.read(1024 * 1024):
                    stream.write(chunk)
                    digest.update(chunk)
            if temporary.stat().st_size != obj["size"]:
                raise RuntimeError(f"size mismatch for {obj['key']}")
            temporary.replace(target)
            return {**obj, "path": str(target), "sha256": digest.hexdigest(), "reused": False}
        except Exception as exc:
            last_error = exc
            temporary.unlink(missing_ok=True)
            if attempt < 5:
                time.sleep(attempt)
    raise RuntimeError(f"download failed after retries for {obj['key']}: {last_error}")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--proxy", default=os.environ.get("HTTPS_PROXY") or os.environ.get("HTTP_PROXY"))
    parser.add_argument("--max-patients", type=int, default=6)
    parser.add_argument("--workers", type=int, default=8)
    args = parser.parse_args()
    if args.max_patients != 6:
        raise ValueError("this first auditable batch is fixed at six Lung-FCP patients")
    if not 1 <= args.workers <= 16:
        raise ValueError("workers must be between 1 and 16")
    args.output.mkdir(parents=True, exist_ok=True)
    opener = _opener(args.proxy)
    ct_manifest = _manifest(opener, "CT")
    seg_manifest = _manifest(opener, "SEG")
    clinical = _clinical(opener)
    seg = _choose_seg(seg_manifest["series"])
    ct = _choose_ct(ct_manifest["series"], seg)
    clinical_by_patient = {str(row["dicom_patient_id"]): row for row in clinical["rows"]}
    records = []
    for index, patient in enumerate(sorted(ct)):
        if patient not in seg or patient not in clinical_by_patient:
            raise RuntimeError(f"incomplete source linkage for {patient}")
        destination = args.output / patient
        destination.mkdir(parents=True, exist_ok=True)
        files = []
        for kind, series in (("ct", ct[patient]), ("seg", seg[patient])):
            objects = _list_objects(opener, series["crdc_series_uuid"])
            if not objects:
                raise RuntimeError(f"no objects for {patient} {kind}")
            jobs = []
            for object_index, obj in enumerate(objects, 1):
                filename = Path(obj["key"]).name or f"{object_index}.dcm"
                jobs.append((obj, destination / kind / filename))
            # Each task uses a private opener because urllib connection state is
            # not shared safely across threads.  File targets are unique by key.
            def download_job(job: tuple[dict[str, Any], Path]) -> dict[str, Any]:
                return _download(_opener(args.proxy), job[0], job[1])

            with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
                object_records = list(pool.map(download_job, jobs))
            for item in object_records:
                item["path"] = str(Path(item["path"]).relative_to(args.output))
            files.append({"kind": kind, "series": series, "objects": object_records})
        record = {"patientId": patient, "ct": files[0], "seg": files[1], "clinical": clinical_by_patient[patient]}
        (destination / "source-record.json").write_text(json.dumps(record, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        records.append(record)
        print(f"[{index + 1}/6] {patient}: {len(files[0]['objects'])} CT + {len(files[1]['objects'])} SEG", flush=True)
    provenance = {
        "schema": "idc-lung-fused-ct-pathology-download-v1",
        "collection": COLLECTION,
        "source": "https://datacommons.cancer.gov/",
        "apiRoot": API_ROOT,
        "segSelection": SEG_DESCRIPTION,
        "proxyUsed": bool(args.proxy),
        "downloadedAtEpoch": int(time.time()),
        "ctManifest": ct_manifest,
        "segManifest": seg_manifest,
        "clinical": clinical,
        "records": records,
    }
    (args.output / "provenance.json").write_text(json.dumps(provenance, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"patients": len(records), "ctObjects": sum(len(r["ct"]["objects"]) for r in records), "segObjects": sum(len(r["seg"]["objects"]) for r in records)}, ensure_ascii=False))


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"download failed: {exc}", file=sys.stderr)
        raise
