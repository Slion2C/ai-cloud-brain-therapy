"""Build a patient-level LIDC-IDRI text catalog without downloading CT pixels.

The catalog is an auditable staging artifact. It is intentionally not a Corpus
manifest: each patient still needs DICOM/SEG geometry matching and ROI review
before it can enter the lesion vector index.
"""

from __future__ import annotations

import argparse
import json
import time
import urllib.request
from collections import Counter, defaultdict
from pathlib import Path
from typing import Any


API_ROOT = "https://api.imaging.datacommons.cancer.gov/v3"
COLLECTION = "lidc_idri"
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


def _manifest(modality: str) -> list[dict[str, Any]]:
    rows: list[dict[str, Any]] = []
    page = 0
    page_size = 100
    while True:
        result = _post(
            "cohort/manifest",
            {
                "filters": {"terms": {"collection_id": [COLLECTION], "Modality": [modality]}},
                "page": page,
                "page_size": page_size,
                "include_rows": True,
            },
        )
        batch = result.get("series", [])
        rows.extend(batch)
        total = int(result.get("total_series") or len(rows))
        if not batch or len(rows) >= total:
            break
        page += 1
    unique: dict[str, dict[str, Any]] = {}
    for row in rows:
        uid = str(row.get("SeriesInstanceUID") or row.get("crdc_series_uuid") or "")
        if uid:
            unique[uid] = row
    return list(unique.values())


def _choose_ct(rows: list[dict[str, Any]]) -> dict[str, dict[str, Any]]:
    grouped: dict[str, list[dict[str, Any]]] = defaultdict(list)
    for row in rows:
        patient = str(row.get("PatientID") or "")
        description = str(row.get("SeriesDescription") or "").lower()
        if patient and int(row.get("instanceCount") or 0) >= 20 and "scout" not in description and "topogram" not in description:
            grouped[patient].append(row)
    selected: dict[str, dict[str, Any]] = {}
    for patient, candidates in grouped.items():
        selected[patient] = sorted(
            candidates,
            key=lambda row: (-int(row.get("instanceCount") or 0), str(row.get("SeriesInstanceUID") or "")),
        )[0]
    return selected


def build_catalog(limit: int) -> dict[str, Any]:
    if not 1 <= limit <= 1010:
        raise ValueError("limit must be between 1 and 1010")
    ct_rows = _manifest("CT")
    seg_rows = _manifest("SEG")
    sr_rows = _manifest("SR")
    selected_ct = _choose_ct(ct_rows)
    patients = sorted(selected_ct)[:limit]
    seg_by_patient = Counter(str(row.get("PatientID")) for row in seg_rows if row.get("PatientID"))
    sr_by_patient = Counter(str(row.get("PatientID")) for row in sr_rows if row.get("PatientID"))
    records = []
    for patient in patients:
        ct = selected_ct[patient]
        seg_count = int(seg_by_patient.get(patient, 0))
        sr_count = int(sr_by_patient.get(patient, 0))
        annotation_status = "SEG_AND_SR_AVAILABLE" if seg_count and sr_count else (
            "SEG_AVAILABLE" if seg_count else "SR_AVAILABLE" if sr_count else "NO_IDC_ANNOTATION_SERIES"
        )
        description = (
            f"LIDC-IDRI 患者级目录：胸部 CT，{int(ct.get('instanceCount') or 0)} 张切片，"
            f"SeriesInstanceUID={ct.get('SeriesInstanceUID', '')}；"
            f"IDC 标注系列状态={annotation_status}（SEG={seg_count}, SR={sr_count}）；"
            "结节数量、病灶空间对应关系、读者属性和病理状态均待逐例核验。"
        )
        records.append(
            {
                "caseId": f"LIDC-{patient}-catalog-v1",
                "subjectId": patient,
                "dataset": "LIDC-IDRI",
                "source": SOURCE,
                "version": "IDC-v3-lidc_idri",
                "split": "pending_review",
                "association": "PATIENT_CATALOG",
                "evidenceType": "RADIOLOGIST_RATING" if seg_count or sr_count else "NONE",
                "clinicalReviewStatus": "PENDING_DICOM_SEG_ROI",
                "hasAnnotationCandidates": bool(seg_count or sr_count),
                "eligibleForLesionIndex": False,
                "textDescription": description,
                "ctSeries": {
                    "seriesInstanceUID": ct.get("SeriesInstanceUID"),
                    "studyInstanceUID": ct.get("StudyInstanceUID"),
                    "instanceCount": int(ct.get("instanceCount") or 0),
                    "seriesSizeMB": float(ct.get("series_size_MB") or 0),
                    "crdcSeriesUuid": ct.get("crdc_series_uuid"),
                },
                "annotationSeriesCounts": {"SEG": seg_count, "SR": sr_count},
            }
        )
    return {
        "schema": "lesion-lidc-patient-text-catalog-v1",
        "technicalOnly": True,
        "downloadedPixels": False,
        "source": SOURCE,
        "collection": COLLECTION,
        "createdAtEpoch": int(time.time()),
        "selection": {
            "requestedPatients": limit,
            "selectedPatients": len(records),
            "sourceCtSeries": len(ct_rows),
            "sourceCtPatientsWithUsableSeries": len(selected_ct),
            "sourceSegSeries": len(seg_rows),
            "sourceSrSeries": len(sr_rows),
        },
        "coverage": dict(Counter(row["textDescription"].split("状态=")[1].split("（", 1)[0] for row in records)),
        "records": records,
        "limitation": "文本目录不是病灶证据；必须下载并匹配 DICOM SEG/SR、完成 ROI 审核后才能进入 FAISS。",
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--limit", type=int, default=1000)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    result = build_catalog(args.limit)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result["selection"], ensure_ascii=False))


if __name__ == "__main__":
    main()
