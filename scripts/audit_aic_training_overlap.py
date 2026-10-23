#!/usr/bin/env python3
"""Reproducible training-overlap audit for the imaging model.

The audit matches the official MONAI LUNA16 fold0 split against the local LIDC
catalog. Two joins are unioned:

* series join: the first path segment of each image in the series fold
  (LUNA16_datasplit/dataset_fold0.json) is a SeriesInstanceUID; it is mapped to
  a subject through the LIDC catalog.
* patient join: the first path segment of each image in the patient fold
  (LUNA16_datasplit/dicom_original/dataset_fold0.json) is a patient id; it is
  matched directly against the cohort subjects.

The union prevents another series of the same patient from hiding an overlap
when the series-fold uid is not present in the catalog.

Proof binding is mandatory. --proof-file must be the LUNA16 datasplit archive
whose SHA-256 equals --proof-sha, and the bytes of --luna-fold0 (and the
optional --patient-fold0) must equal the corresponding named member inside that
archive. The audit never treats a fold with no cohort overlap as proof of
independence: the status is PUBLISHED_FOLD_NO_MATCH and testIndependence is
"unknown".

The committed report is aggregate only; raw subject/series intersections are
written only to the private output directory (mode 0600). The public report
records file hashes and archive member names, never source ids or paths.

Example:
  python scripts/audit_aic_training_overlap.py \
    --proof-file /data/aic-evidence/sources-20261010/luna-folds.zip \
    --proof-sha 0b7cfeae77cffdf02dad4fe194f5a23895390e6b0ae29c66df04f17730329a68 \
    --luna-fold0 /data/aic-evidence/sources-20261010/LUNA16_datasplit/dataset_fold0.json \
    --patient-fold0 /data/aic-evidence/sources-20261010/dicom_original/dataset_fold0.json \
    --lidc-catalog .../lidc-catalog-300.json \
    --patient-splits /data/aic-datasets/lidc-staging-300/patient-splits.json \
    --model monai-luna16-fold0 \
    --revision 9d6622fda0e52be0a4155fed2e0afb9c17bcd80b \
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
SERIES_FOLD_MEMBER = "LUNA16_datasplit/dataset_fold0.json"
PATIENT_FOLD_MEMBER = "LUNA16_datasplit/dicom_original/dataset_fold0.json"
LIDC_TO_SPLIT = {"gallery": "train", "development": "development", "test": "test"}
SPLIT_KEYS = ("training", "validation")
PARTITIONS = ("train", "development", "test")
PRIVATE_DIR_MODE = 0o700
PRIVATE_FILE_MODE = 0o600


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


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


def read_zip_member(archive_path: Path, member: str) -> bytes:
    """Return the raw bytes of a named member inside a zip archive."""
    try:
        with zipfile.ZipFile(archive_path) as zf:
            names = set(zf.namelist())
            if member not in names:
                raise ValueError(
                    f"archive {archive_path.name!r} does not contain member {member!r}"
                )
            return zf.read(member)
    except zipfile.BadZipFile as exc:
        raise ValueError(f"--proof-file {archive_path} is not a valid zip archive") from exc


def verify_file_is_member(file_path: Path, archive_path: Path, member: str) -> str:
    """Prove file_path bytes equal the named zip member; return the member SHA-256."""
    member_bytes = read_zip_member(archive_path, member)
    file_bytes = file_path.read_bytes()
    if file_bytes != member_bytes:
        raise ValueError(
            f"{file_path.name!r} bytes do not match archive member {member!r} in "
            f"{archive_path.name!r}; the input is not the published fold"
        )
    return sha256_bytes(member_bytes)


def load_fold_series(fold_path: Path) -> dict[str, list[str]]:
    """Return {split_key: [series uid]} where the series uid is the first path
    segment of each image."""
    payload = json.loads(fold_path.read_text(encoding="utf-8"))
    out: dict[str, list[str]] = {}
    for split_key in SPLIT_KEYS:
        rows = payload.get(split_key) or []
        uids: list[str] = []
        for row in rows:
            if not isinstance(row, dict):
                continue
            image = str(row.get("image") or "")
            first = image.split("/")[0] if image else ""
            if first:
                uids.append(first)
        out[split_key] = uids
    return out


def load_patient_fold(fold_path: Path) -> dict[str, list[str]]:
    """Return {split_key: [patient id]} where the patient id is the first path
    segment of each image in the patient (dicom_original) fold."""
    payload = json.loads(fold_path.read_text(encoding="utf-8"))
    out: dict[str, list[str]] = {}
    for split_key in SPLIT_KEYS:
        rows = payload.get(split_key) or []
        pids: list[str] = []
        for row in rows:
            if not isinstance(row, dict):
                continue
            image = str(row.get("image") or "")
            first = image.split("/")[0] if image else ""
            if first:
                pids.append(first)
        out[split_key] = pids
    return out


def load_catalog_series(catalog_path: Path) -> dict[str, str]:
    """Return {series uid: subject} from the LIDC catalog.

    A series uid mapped to two different subjects is a data inconsistency and
    is rejected.
    """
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
                    f"series {uid!r} maps to conflicting subjects {existing!r} and {subject!r}"
                )
            mapping[uid] = subject
    if not mapping:
        raise ValueError("catalog contains no series-to-subject mappings")
    return mapping


def load_patient_splits(path: Path) -> dict[str, str]:
    """Return {subject: normalized partition} from patient-splits.json."""
    payload = json.loads(path.read_text(encoding="utf-8"))
    partitions = payload.get("partitions", {})
    if not isinstance(partitions, dict):
        raise ValueError("patient-splits.json must contain a partitions object")
    if not partitions:
        raise ValueError("patient-splits.json contains an empty partitions object")
    result: dict[str, str] = {}
    for patient, partition in partitions.items():
        partition = str(partition)
        if partition not in LIDC_TO_SPLIT:
            raise ValueError(f"invalid LIDC partition {partition!r} for {patient}")
        result[str(patient)] = LIDC_TO_SPLIT[partition]
    return result


def audit(fold_series: dict[str, list[str]],
          patient_fold: dict[str, list[str]] | None,
          series_to_subject: dict[str, str],
          splits: dict[str, str],
          model_id: str,
          revision: str,
          proof_sha: str,
          evidence: dict) -> dict:
    """Audit cohort overlap given already-loaded, verified source data.

    ``splits`` maps a subject to a normalized partition (train/development/test)
    or a LIDC partition (gallery/development/test). ``evidence`` carries the
    verified archive/file hashes and member names recorded in the public report.
    """
    if not splits:
        raise ValueError("patient splits map is empty; cannot audit")

    catalog_subjects = set(series_to_subject.values())
    split_subjects = set(splits)

    missing_split = sorted(catalog_subjects - split_subjects)
    if missing_split:
        preview = ", ".join(missing_split[:5])
        suffix = " ..." if len(missing_split) > 5 else ""
        raise ValueError(
            f"{len(missing_split)} catalog subject(s) missing from patient splits: "
            f"{preview}{suffix}"
        )

    for subject, partition in splits.items():
        normalized = LIDC_TO_SPLIT.get(partition, partition)
        if normalized not in PARTITIONS:
            raise ValueError(f"invalid partition {partition!r} for subject {subject!r}")

    if not any(fold_series.values()):
        raise ValueError("fold0 series split is empty; cannot audit")

    subjects_not_in_catalog = sorted(split_subjects - catalog_subjects)

    overlap = {"training": Counter(), "validation": Counter()}
    raw = {"training": defaultdict(list), "validation": defaultdict(list)}
    published = {"training": set(), "validation": set()}
    published_by_partition: dict[str, set] = defaultdict(set)
    seen_subject: set[tuple] = set()

    def merge(split_key: str, subject: str, entry: dict) -> None:
        if subject is None or subject not in splits:
            return
        partition = LIDC_TO_SPLIT.get(splits[subject], splits[subject])
        key = (split_key, partition, subject)
        if key in seen_subject:
            return  # patient dedup: a subject counts once per (fold split, partition)
        seen_subject.add(key)
        overlap[split_key][partition] += 1
        raw[split_key][partition].append(entry)
        published[split_key].add(subject)
        published_by_partition[partition].add(subject)

    for split_key in SPLIT_KEYS:
        for uid in fold_series.get(split_key, []):
            subject = series_to_subject.get(uid)
            if subject is not None:
                merge(split_key, subject,
                      {"via": "series", "seriesInstanceUID": uid, "subjectId": subject})
        if patient_fold:
            for pid in patient_fold.get(split_key, []):
                if pid in split_subjects:
                    merge(split_key, pid,
                          {"via": "patient", "patientId": pid, "subjectId": pid})

    published_subjects = set().union(*published.values()) if any(published.values()) else set()
    test_overlap = len(published_by_partition["test"])
    dev_overlap = len(published_by_partition["development"])
    not_in_published = len(split_subjects - published_subjects)

    if published_subjects:
        status = "KNOWN_OVERLAP"
        caveats = [
            "subjects absent from the published fold0 are not evidence of no other pretraining overlap",
            "LUNA16 derives from LIDC; this split cannot be presented as an independent training/test separation",
        ]
        if test_overlap or dev_overlap:
            test_independence = False
            exclusion_reason = (
                f"{model_id} trained/validated on LUNA16 fold0, which overlaps the evaluation "
                f"cohort (test {test_overlap}, development {dev_overlap}); the imaging test split is "
                f"not independent for this model"
            )
        else:
            test_independence = "unknown"
            exclusion_reason = (
                f"{model_id} trained/validated on LUNA16 fold0, which overlaps evaluation "
                f"cohort gallery subjects only; test independence is not certified"
            )
    else:
        status = "PUBLISHED_FOLD_NO_MATCH"
        test_independence = "unknown"
        exclusion_reason = (
            "no cohort subject matched the published LUNA16 fold0 series or patient members; "
            "this does not establish independence from other pretraining"
        )
        caveats = [
            "no match against the published fold0 is not evidence of no other pretraining overlap",
            "the model may still overlap the cohort through other pretraining or development data",
        ]

    return {
        "schema": SCHEMA,
        "modelId": model_id,
        "revision": revision,
        "proofSha": proof_sha,
        "status": status,
        "testIndependence": test_independence,
        "clinicalScorable": False,
        "overlapCounts": {
            "training": {k: overlap["training"].get(k, 0) for k in PARTITIONS},
            "validation": {k: overlap["validation"].get(k, 0) for k in PARTITIONS},
        },
        "testOverlapSubjects": test_overlap,
        "developmentOverlapSubjects": dev_overlap,
        "cohortSubjects": len(split_subjects),
        "subjectsNotInPublishedFold": not_in_published,
        "subjectsNotInCatalog": len(subjects_not_in_catalog),
        "exclusionReason": exclusion_reason,
        "caveats": caveats,
        "evidence": {
            "archiveName": evidence.get("archiveName"),
            "archiveSha256": evidence.get("archiveSha256") or proof_sha,
            "seriesFoldMember": evidence.get("seriesFoldMember"),
            "seriesFoldSha256": evidence.get("seriesFoldSha256"),
            "patientFoldMember": evidence.get("patientFoldMember"),
            "patientFoldSha256": evidence.get("patientFoldSha256"),
            "catalogSha256": evidence.get("catalogSha256"),
            "patientSplitsSha256": evidence.get("patientSplitsSha256"),
        },
        "rawIntersections": {
            "training": {k: v for k, v in raw["training"].items() if v},
            "validation": {k: v for k, v in raw["validation"].items() if v},
        },
    }


def aggregate_report(report: dict) -> dict:
    """Public report: drop raw source-id intersections."""
    return {k: v for k, v in report.items() if k != "rawIntersections"}


def write_private_raw(out_dir: Path, report: dict) -> Path:
    os.makedirs(out_dir, mode=PRIVATE_DIR_MODE, exist_ok=True)
    path = out_dir / f"{report['modelId']}-raw-intersections.json"
    path.write_text(json.dumps({
        "schema": SCHEMA,
        "modelId": report["modelId"],
        "revision": report["revision"],
        "status": report["status"],
        "rawIntersections": report["rawIntersections"],
    }, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    os.chmod(path, PRIVATE_FILE_MODE)
    return path


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Audit imaging training overlap")
    parser.add_argument("--proof-file", type=Path, required=True,
                        help="the LUNA16 datasplit archive; its SHA-256 must equal --proof-sha")
    parser.add_argument("--proof-sha", required=True,
                        help="expected SHA-256 of --proof-file")
    parser.add_argument("--luna-fold0", type=Path, required=True,
                        help=f"series fold file; bytes must equal archive member {SERIES_FOLD_MEMBER}")
    parser.add_argument("--patient-fold0", type=Path,
                        help=f"optional patient fold file; bytes must equal archive member {PATIENT_FOLD_MEMBER}")
    parser.add_argument("--lidc-catalog", type=Path, required=True)
    parser.add_argument("--patient-splits", type=Path, required=True)
    parser.add_argument("--model", required=True)
    parser.add_argument("--revision", required=True)
    parser.add_argument("--private-out", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args(argv)

    proof_sha = args.proof_sha.lower()

    try:
        archive_sha = sha256_file(args.proof_file)
    except OSError as exc:
        print(f"cannot read --proof-file {args.proof_file}: {exc}", file=sys.stderr)
        return 2
    if archive_sha != proof_sha:
        print(f"--proof-file SHA256 {archive_sha} does not match --proof-sha {proof_sha}",
              file=sys.stderr)
        return 2

    try:
        fold_sha = verify_file_is_member(args.luna_fold0, args.proof_file, SERIES_FOLD_MEMBER)
        patient_fold_sha = None
        if args.patient_fold0:
            patient_fold_sha = verify_file_is_member(args.patient_fold0, args.proof_file,
                                                     PATIENT_FOLD_MEMBER)
    except (ValueError, OSError) as exc:
        print(f"proof binding failed: {exc}", file=sys.stderr)
        return 2

    try:
        fold_series = load_fold_series(args.luna_fold0)
        patient_fold = load_patient_fold(args.patient_fold0) if args.patient_fold0 else None
        series_to_subject = load_catalog_series(args.lidc_catalog)
        splits = load_patient_splits(args.patient_splits)
    except (ValueError, OSError, json.JSONDecodeError) as exc:
        print(f"input validation failed: {exc}", file=sys.stderr)
        return 2

    evidence = {
        "archiveName": args.proof_file.name,
        "archiveSha256": archive_sha,
        "seriesFoldMember": SERIES_FOLD_MEMBER,
        "seriesFoldSha256": fold_sha,
        "patientFoldMember": PATIENT_FOLD_MEMBER if args.patient_fold0 else None,
        "patientFoldSha256": patient_fold_sha,
        "catalogSha256": sha256_file(args.lidc_catalog),
        "patientSplitsSha256": sha256_file(args.patient_splits),
    }

    report = audit(fold_series, patient_fold, series_to_subject, splits,
                   args.model, args.revision, proof_sha, evidence)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(aggregate_report(report), ensure_ascii=False, indent=2) + "\n",
                           encoding="utf-8")
    private_path = write_private_raw(args.private_out, report)

    print(json.dumps({
        "status": report["status"],
        "testIndependence": report["testIndependence"],
        "overlapCounts": report["overlapCounts"],
        "testOverlapSubjects": report["testOverlapSubjects"],
        "developmentOverlapSubjects": report["developmentOverlapSubjects"],
        "subjectsNotInPublishedFold": report["subjectsNotInPublishedFold"],
        "subjectsNotInCatalog": report["subjectsNotInCatalog"],
        "privateRaw": str(private_path),
    }, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
