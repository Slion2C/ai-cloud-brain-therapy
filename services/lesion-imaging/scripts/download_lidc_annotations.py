"""Download LIDC SEG/SR annotation objects for a staged patient catalog.

This deliberately skips CT pixels.  It creates provenance and checksums only;
the resulting objects still require CT/ROI geometry matching before indexing.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import hashlib
import json
import shutil
import subprocess
import time
import urllib.parse
import urllib.request
import urllib.error
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Any


API_ROOT = "https://api.imaging.datacommons.cancer.gov/v3"
S3_ROOT = "https://idc-open-data.s3.amazonaws.com"


def _post(path: str, payload: dict[str, Any]) -> dict[str, Any]:
    request = urllib.request.Request(
        f"{API_ROOT}/{path.lstrip('/')}",
        data=json.dumps(payload).encode("utf-8"),
        headers={"Accept": "application/json", "Content-Type": "application/json"},
        method="POST",
    )
    last_error: Exception | None = None
    for attempt in range(1, 6):
        try:
            with urllib.request.urlopen(request, timeout=120) as response:
                return json.load(response)
        except (OSError, urllib.error.URLError, urllib.error.HTTPError) as exc:
            last_error = exc
            if attempt < 5:
                time.sleep(min(2 ** (attempt - 1), 16))
    raise RuntimeError(f"IDC manifest request failed after 5 attempts: {last_error}")


def _manifest(modality: str) -> list[dict[str, Any]]:
    rows: list[dict[str, Any]] = []
    page = 0
    while True:
        result = _post(
            "cohort/manifest",
            {
                "filters": {"terms": {"collection_id": ["lidc_idri"], "Modality": [modality]}},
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
    unique: dict[str, dict[str, Any]] = {}
    for row in rows:
        key = str(row.get("SeriesInstanceUID") or row.get("crdc_series_uuid") or "")
        if key:
            unique[key] = row
    return list(unique.values())


def _objects(series_uuid: str) -> list[dict[str, Any]]:
    query = urllib.parse.urlencode({"list-type": "2", "prefix": f"{series_uuid}/"})
    with urllib.request.urlopen(f"{S3_ROOT}/?{query}", timeout=120) as response:
        root = ET.fromstring(response.read())
    namespace = "{http://s3.amazonaws.com/doc/2006-03-01/}"
    result = []
    for item in root.findall(f"{namespace}Contents"):
        key = item.findtext(f"{namespace}Key")
        size = item.findtext(f"{namespace}Size")
        etag = item.findtext(f"{namespace}ETag", "").strip('"')
        if key and size:
            result.append({"key": key, "size": int(size), "etag": etag})
    return result


def _download(item: dict[str, Any], target: Path) -> dict[str, Any]:
    target.parent.mkdir(parents=True, exist_ok=True)
    if target.is_file() and target.stat().st_size == item["size"]:
        digest = hashlib.sha256(target.read_bytes()).hexdigest()
        return {**item, "path": str(target), "sha256": digest, "reused": True}
    url = f"{S3_ROOT}/{urllib.parse.quote(item['key'], safe='/')}"
    temporary = target.with_suffix(target.suffix + ".part")
    last_error: Exception | None = None
    for attempt in range(1, 6):
        try:
            digest = hashlib.sha256()
            temporary.unlink(missing_ok=True)
            with urllib.request.urlopen(url, timeout=120) as response, temporary.open("wb") as stream:
                while chunk := response.read(1024 * 1024):
                    stream.write(chunk)
                    digest.update(chunk)
            if temporary.stat().st_size != item["size"]:
                raise RuntimeError(f"size mismatch: {item['key']}")
            temporary.replace(target)
            return {**item, "path": str(target), "sha256": digest.hexdigest(), "reused": False}
        except Exception as exc:
            last_error = exc
            temporary.unlink(missing_ok=True)
            if attempt < 5:
                time.sleep(attempt)
    raise RuntimeError(f"download failed: {item['key']}: {last_error}")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--catalog", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--workers", type=int, default=8)
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()
    if not 1 <= args.workers <= 16:
        raise ValueError("workers must be between 1 and 16")
    catalog = json.loads(args.catalog.read_text(encoding="utf-8"))
    subjects = {str(row["subjectId"]) for row in catalog["records"]}
    manifests = {modality: _manifest(modality) for modality in ("SEG", "SR")}
    selected = []
    for modality, rows in manifests.items():
        for row in rows:
            if str(row.get("PatientID")) not in subjects:
                continue
            series_uuid = str(row.get("crdc_series_uuid") or "")
            selected.append({"modality": modality, "patientId": str(row["PatientID"]), "series": row, "seriesUuid": series_uuid})
    total_bytes = sum(int(series["series"].get("series_size_MB") or 0) * 1024**2 for series in selected)
    summary = {
        "selectedPatients": len(subjects),
        "annotationSeries": len(selected),
        "annotationObjects": None if args.dry_run else "computed_after_download",
        "bytes": total_bytes,
        "gigabytes": total_bytes / 1024**3,
        "modalities": {modality: sum(1 for series in selected if series["modality"] == modality) for modality in ("SEG", "SR")},
    }
    if args.dry_run:
        print(json.dumps(summary, ensure_ascii=False))
        return
    args.output.mkdir(parents=True, exist_ok=True)
    args.output.mkdir(parents=True, exist_ok=True)
    commands_path = args.output.with_suffix(".s5cmd.txt")
    commands = []
    for series in selected:
        patient = series["patientId"]
        modality = series["modality"]
        series_id = series["seriesUuid"]
        target = args.output / patient / modality / series_id
        target.mkdir(parents=True, exist_ok=True)
        source = str(series["series"].get("series_aws_url") or f"s3://idc-open-data/{series_id}/*")
        commands.append(f"cp {source} {target}")
    commands_path.write_text("\n".join(commands) + "\n", encoding="utf-8")
    s5cmd = shutil.which("s5cmd") or "/root/miniconda3/envs/cloudbrain-lesion/bin/s5cmd"
    subprocess.run([s5cmd, "--no-sign-request", "run", str(commands_path)], check=True)
    downloaded = []
    for path in args.output.rglob("*"):
        if not path.is_file():
            continue
        digest = hashlib.sha256()
        with path.open("rb") as stream:
            while chunk := stream.read(1024 * 1024):
                digest.update(chunk)
        downloaded.append({"path": str(path.relative_to(args.output)), "size": path.stat().st_size, "sha256": digest.hexdigest()})
    summary["annotationObjects"] = len(downloaded)
    summary["bytes"] = sum(item["size"] for item in downloaded)
    summary["gigabytes"] = summary["bytes"] / 1024**3
    provenance = {
        "schema": "lidc-annotation-download-v1",
        "source": "https://www.cancerimagingarchive.net/collection/lidc-idri/",
        "catalog": str(args.catalog),
        "summary": summary,
        "series": [{"modality": item["modality"], "patientId": item["patientId"], "series": item["series"]} for item in selected],
        "files": downloaded,
        "technicalOnly": True,
        "limitation": "SEG/SR 尚未与 CT 逐层匹配，不能直接进入 FAISS 或作为病理真值。",
    }
    (args.output / "provenance.json").write_text(json.dumps(provenance, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(summary, ensure_ascii=False))


if __name__ == "__main__":
    main()
