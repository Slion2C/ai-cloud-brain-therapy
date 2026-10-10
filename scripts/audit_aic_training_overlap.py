#!/usr/bin/env python3
"""Reproducible training-overlap audit for the imaging model.

The audit binds a published LUNA16 fold0 split to a proof ZIP archive and then
joins it against the local LIDC catalog (SeriesUID -> subject) and the frozen
patient splits. Two independent joins are supported:

* series join  -- `LUNA16_datasplit/dataset_fold0.json` (first image-path
  segment = SeriesInstanceUID) resolved through the catalog.
* patient join -- optional `LUNA16_datasplit/dicom_original/dataset_fold0.json`
  (first image-path segment = patient/subject id) intersected directly with the
  cohort splits.

The two joins are unioned; patients are deduplicated within each published
split and across the training/validation totals. Raw SeriesUID / subject IDs
are written ONLY to the private output directory (mode 0600). The committed
report is aggregate metadata: counts, file/member names and SHA-256 hashes.

Rejections (fail closed):
* --proof-file SHA-256 must equal --proof-sha.
* the extracted series fold must byte-equal the ZIP member
  `LUNA16_datasplit/dataset_fold0.json`.
* the optional extracted patient fold must byte-equal the ZIP member
  `LUNA16_datasplit/dicom_original/dataset_fold0.json`.
* empty patient splits are rejected.
* the catalog must be non-empty and every catalog subject must have a split
  entry (validated up front, not only the subjects the published fold matches).
* a SeriesUID that maps to more than one subject is rejected.

`PUBLISHED_FOLD_NO_MATCH` is returned only when the published fold has no
intersection with the cohort anywhere (train, development or test). Any
non-empty intersection is `KNOWN_OVERLAP`; `testIndependence` is False only
when a test-partition subject overlaps, otherwise it stays UNKNOWN (train or
development overlap alone does not establish test independence).
`clinicalScorable` is never true.

The real MONAI LUNA16 datasplit archive SHA-256 is:
  0b7cfeae77cffdf02dad4fe194f5a23895390e6b0ae29c66df04f17730329a68

Example:
  python scripts/audit_aic_training_overlap.py \
    --luna-fold0 /data/aic-evidence/sources-20261010/LUNA16_datasplit/dataset_fold0.json \
    --lidc-catalog .../lidc-catalog-300.json \
    --patient-splits /data/aic-datasets/lidc-staging-300/patient-splits.json \
    --model monai-luna16-fold0 \
    --revision 9d6622fda0e52be0a4155fed2e0afb9c17bcd80b \
    --proof-file .../LUNA16_datasplit-20220615T233840Z-001.zip \
    --proof-sha 0b7cfeae77cffdf02dad4fe194f5a23895390e6b0ae29c66df04f17730329a68 \
    --patient-fold0 .../LUNA16_datasplit/dicom_original/dataset_fold0.json \
    --private-out /data/aic-evidence/sources-20261010/private-overlap \
    --output artifacts/aic-evaluation/training-overlap-report.json
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import sys
import zipfile
from collections import Counter, defaultdict
from pathlib import Path

SCHEMA = "aic-training-overlap-audit-v1"
LIDC_TO_SPLIT = {"gallery": "train", "development": "development", "test": "test"}
PRIVATE_DIR_MODE = 0o700
PRIVATE_FILE_MODE = 0o600

SERIES_FOLD_MEMBER = "LUNA16_datasplit/dataset_fold0.json"
PATIENT_FOLD_MEMBER = "LUNA16_datasplit/dicom_original/dataset_fold0.json"

# SHA-256 of the real MONAI LUNA16 datasplit archive (0.8.1 release).
REAL_ARCHIVE_SHA256 = "0b7cfeae77cffdf02dad4fe194f5a23895390e6b0ae29c66df04f17730329a68"


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def sha256_str(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def _find_strings(node, key: str, out: set[str]) -> None:
    if isinstance(node, dict):
        for k, value in node.items():
            if k == key and isinstance(value, str) and value:
                out.add(value)
            else:
                _find_strings(value, key, out)
    elif isinstance(node, list):
        for item in node:
            _find_strings(item, key, out)


def read_member_bytes(proof_file: Path, member: str) -> bytes:
    """Return the bytes of a ZIP member; a missing member raises ValueError."""
    try:
        with zipfile.ZipFile(proof_file) as zf:
            return zf.read(member)
    except KeyError as exc:
        raise ValueError(f"proof archive missing member {member}") from exc


def load_fold_series(fold_path: Path) -> dict[str, list[str]]:
    """Return {training:[...], validation:[...]} of first image-path segments."""
    payload = json.loads(fold_path.read_text(encoding="utf-8"))
    out: dict[str, list[str]] = {}
    for split_key in ("training", "validation"):
        rows = payload.get(split_key) or []
        ids: list[str] = []
        for row in rows:
            if not isinstance(row, dict):
                continue
            image = str(row.get("image") or "")
            first = image.split("/")[0] if image else ""
            if first:
                ids.append(first)
        out[split_key] = ids
    return out


def load_catalog_series(catalog_path: Path) -> dict[str, str]:
    """SeriesUID -> subject mapping. A UID mapping to multiple subjects raises."""
    payload = json.loads(catalog_path.read_text(encoding="utf-8"))
    records = payload if isinstance(payload, list) else payload.get("records") or payload.get("patients") or []
    if isinstance(records, dict):
        records = list(records.values())
    mapping: dict[str, str] = {}
    for record in records:
        if not isinstance(record, dict):
            continue
        subject = record.get("subjectId") or record.get("subject_id") or record.get("patientId")
        if not subject:
            continue
        subject = str(subject)
        uids: set[str] = set()
        for key in ("seriesInstanceUID", "series_instance_uid", "SeriesInstanceUID"):
            _find_strings(record, key, uids)
        for uid in uids:
            existing = mapping.get(uid)
            if existing is not None and existing != subject:
                raise ValueError(
                    f"series {uid} maps to both subject {existing} and {subject}; conflicting catalog")
            mapping[uid] = subject
    return mapping


def load_patient_splits(path: Path) -> dict[str, str]:
    payload = json.loads(path.read_text(encoding="utf-8"))
    partitions = payload.get("partitions", {})
    if not isinstance(partitions, dict):
        raise ValueError("patient-splits.json must contain a partitions object")
    if not partitions:
        raise ValueError("patient-splits.json partitions is empty; cannot audit")
    result: dict[str, str] = {}
    for patient, partition in partitions.items():
        partition = str(partition)
        if partition not in LIDC_TO_SPLIT:
            raise ValueError(f"invalid LIDC partition {partition!r} for {patient}")
        result[str(patient)] = LIDC_TO_SPLIT[partition]
    return result


def _record(split_key: str, subject: str, splits: dict[str, str],
            overlap: dict, raw: dict, subjects: dict, entry: dict) -> None:
    """Dedup one patient within a published split and accumulate counts."""
    if subject in subjects[split_key]:
        return
    subjects[split_key].add(subject)
    partition = splits[subject]
    overlap[split_key][partition] += 1
    raw[split_key][partition].append(entry)


def audit(series_fold: Path, catalog: Path, patient_splits: Path,
          proof_file: Path, proof_sha: str, model_id: str, revision: str,
          patient_fold: Path | None = None) -> dict:
    actual = sha256_file(proof_file)
    if actual != proof_sha.lower():
        raise ValueError(f"proof file SHA256 mismatch: expected {proof_sha.lower()}, got {actual}")

    series_member = read_member_bytes(proof_file, SERIES_FOLD_MEMBER)
    if not series_fold.is_file() or series_fold.read_bytes() != series_member:
        raise ValueError(f"series fold {series_fold} does not byte-equal ZIP member {SERIES_FOLD_MEMBER}")

    if patient_fold is not None:
        patient_member = read_member_bytes(proof_file, PATIENT_FOLD_MEMBER)
        if not patient_fold.is_file() or patient_fold.read_bytes() != patient_member:
            raise ValueError(f"patient fold {patient_fold} does not byte-equal ZIP member {PATIENT_FOLD_MEMBER}")

    series = load_fold_series(series_fold)
    patients = load_fold_series(patient_fold) if patient_fold is not None else {"training": [], "validation": []}
    if not any(series.values()):
        raise ValueError("series fold0 split is empty; cannot audit")

    series_to_subject = load_catalog_series(catalog)
    splits = load_patient_splits(patient_splits)

    if not series_to_subject:
        raise ValueError("catalog is empty; cannot audit")
    catalog_subjects = set(series_to_subject.values())
    cohort_subjects = set(splits)
    catalog_subjects_missing_splits = catalog_subjects - cohort_subjects
    if catalog_subjects_missing_splits:
        raise ValueError(
            "catalog subject(s) missing from patient-splits.json: "
            + ", ".join(sorted(catalog_subjects_missing_splits)))

    overlap = {"training": Counter(), "validation": Counter()}
    raw = {"training": defaultdict(list), "validation": defaultdict(list)}
    subjects = {"training": set(), "validation": set()}
    unmatched_series: set[str] = set()
    unmatched_patients: set[str] = set()

    for split_key in ("training", "validation"):
        for uid in series.get(split_key, []):
            subject = series_to_subject.get(uid)
            if subject is None:
                unmatched_series.add(uid)
                continue
            _record(split_key, subject, splits, overlap, raw, subjects,
                    {"seriesInstanceUID": uid, "subjectId": subject})
        for pid in patients.get(split_key, []):
            if pid not in splits:
                unmatched_patients.add(pid)
                continue
            _record(split_key, pid, splits, overlap, raw, subjects,
                    {"patientId": pid, "subjectId": pid})

    published_subjects = subjects["training"] | subjects["validation"]
    test_subjects = {s for s in published_subjects if splits[s] == "test"}
    development_subjects = {s for s in published_subjects if splits[s] == "development"}
    train_subjects = {s for s in published_subjects if splits[s] == "train"}

    test_overlap = len(test_subjects)
    development_overlap = len(development_subjects)
    train_overlap = len(train_subjects)
    subjects_not_in_published = len(cohort_subjects - published_subjects)
    missing_catalog_subjects = len(cohort_subjects - catalog_subjects)
    unmatched_published_series = len(unmatched_series)
    unmatched_published_patients = len(unmatched_patients)

    if published_subjects:
        status = "KNOWN_OVERLAP"
        test_independence = False if test_overlap > 0 else "UNKNOWN"
        if test_overlap > 0:
            exclusion_reason = (
                f"{model_id} trained/validated on LUNA16 fold0, which overlaps the evaluation cohort "
                f"(test {test_overlap}, development {development_overlap}); the imaging test split is not "
                f"independent for this model."
            )
        else:
            exclusion_reason = (
                f"{model_id} trained/validated on LUNA16 fold0, which overlaps the evaluation cohort "
                f"only in train/development subjects (train {train_overlap}, development "
                f"{development_overlap}, test 0); test split independence remains UNKNOWN because "
                f"train/development overlap does not establish test independence."
            )
    else:
        status = "PUBLISHED_FOLD_NO_MATCH"
        test_independence = "UNKNOWN"
        exclusion_reason = (
            f"{model_id}: no overlap with the evaluation cohort anywhere in the published fold. "
            f"Independence remains UNKNOWN because the published fold only covers the disclosed subset "
            f"and cannot establish absence of other pretraining overlap."
        )

    caveats = [
        "subjects absent from the published fold are not evidence of no other pretraining overlap",
        "LUNA16 derives from LIDC; this split cannot be presented as an independent training/test separation",
    ]
    if missing_catalog_subjects:
        caveats.append(
            f"{missing_catalog_subjects} cohort subject(s) have no entry in the local catalog "
            f"(missing from the catalog).")
    if unmatched_published_series or unmatched_published_patients:
        caveats.append(
            f"{unmatched_published_series} published series and {unmatched_published_patients} "
            f"published patient reference(s) do not resolve to the local catalog/cohort; these are "
            f"references outside the local cohort, NOT selected patients missing from the cohort.")

    return {
        "schema": SCHEMA,
        "modelId": model_id,
        "revision": revision,
        "proofSha": proof_sha.lower(),
        "status": status,
        "testIndependence": test_independence,
        "clinicalScorable": False,
        "overlapCounts": {
            "training": {k: overlap["training"].get(k, 0) for k in ("train", "development", "test")},
            "validation": {k: overlap["validation"].get(k, 0) for k in ("train", "development", "test")},
        },
        "testOverlapSubjects": test_overlap,
        "developmentOverlapSubjects": development_overlap,
        "cohortSubjects": len(cohort_subjects),
        "subjectsNotInPublishedFold": subjects_not_in_published,
        "missingCatalogSubjects": missing_catalog_subjects,
        "unmatchedPublishedSeriesCount": unmatched_published_series,
        "unmatchedPublishedPatientCount": unmatched_published_patients,
        "exclusionReason": exclusion_reason,
        "caveats": caveats,
        "foldFile": {"name": series_fold.name, "sha256": sha256_file(series_fold),
                     "zipMember": SERIES_FOLD_MEMBER},
        "patientFoldFile": (
            {"name": patient_fold.name, "sha256": sha256_file(patient_fold),
             "zipMember": PATIENT_FOLD_MEMBER}
            if patient_fold is not None else None
        ),
        "proofFile": {"name": proof_file.name, "sha256": actual},
        "catalogFile": {"name": catalog.name, "sha256": sha256_file(catalog)},
        "patientSplitsFile": {"name": patient_splits.name, "sha256": sha256_file(patient_splits)},
        "rawIntersections": {
            "training": {k: v for k, v in raw["training"].items() if v},
            "validation": {k: v for k, v in raw["validation"].items() if v},
        },
    }


def aggregate_report(report: dict) -> dict:
    return {k: v for k, v in report.items() if k != "rawIntersections"}


def write_private_raw(out_dir: Path, report: dict) -> Path:
    os.makedirs(out_dir, mode=PRIVATE_DIR_MODE, exist_ok=True)
    path = out_dir / f"{report['modelId']}-raw-intersections.json"
    path.write_text(json.dumps({
        "schema": SCHEMA,
        "modelId": report["modelId"],
        "status": report["status"],
        "rawIntersections": report["rawIntersections"],
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    os.chmod(path, PRIVATE_FILE_MODE)
    return path


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Audit imaging training overlap")
    parser.add_argument("--luna-fold0", type=Path, required=True,
                        help="extracted LUNA16_datasplit/dataset_fold0.json (series-level)")
    parser.add_argument("--lidc-catalog", type=Path, required=True)
    parser.add_argument("--patient-splits", type=Path, required=True)
    parser.add_argument("--model", required=True)
    parser.add_argument("--revision", required=True)
    parser.add_argument("--proof-sha", required=True)
    parser.add_argument("--proof-file", type=Path, required=True,
                        help="LUNA16 datasplit ZIP archive; SHA256 must equal --proof-sha")
    parser.add_argument("--patient-fold0", type=Path,
                        help="optional extracted LUNA16_datasplit/dicom_original/dataset_fold0.json")
    parser.add_argument("--private-out", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args(argv)

    try:
        report = audit(args.luna_fold0, args.lidc_catalog, args.patient_splits,
                       args.proof_file, args.proof_sha, args.model, args.revision,
                       patient_fold=args.patient_fold0)
    except (ValueError, OSError, zipfile.BadZipFile) as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 2

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        json.dumps(aggregate_report(report), ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8")
    private_path = write_private_raw(args.private_out, report)

    print(json.dumps({
        "status": report["status"],
        "testIndependence": report["testIndependence"],
        "overlapCounts": report["overlapCounts"],
        "testOverlapSubjects": report["testOverlapSubjects"],
        "developmentOverlapSubjects": report["developmentOverlapSubjects"],
        "subjectsNotInPublishedFold": report["subjectsNotInPublishedFold"],
        "missingCatalogSubjects": report["missingCatalogSubjects"],
        "privateRaw": str(private_path),
    }, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
