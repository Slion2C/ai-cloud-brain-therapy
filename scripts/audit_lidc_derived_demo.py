#!/usr/bin/env python3
"""Audit the private LIDC-derived YOLO slice archive without extracting it.

The archive is useful for an internal slice-level engineering walkthrough.  It
is not the raw LIDC/LUNA volume release, and the supplied train/valid/test
folders are not a patient-frozen evaluation split.  This command therefore
emits two deliberately separate statuses: ``internalTechnicalMetricsEligible``
may be true for private engineering measurements, while ``clinicalScorable``
is always false.

Only aggregate counts and the archive digest are written.  Patient numbers,
file names, labels, and image bytes never leave the ZIP reader.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import os
import re
import zipfile
from collections import Counter
from pathlib import Path


SCHEMA = "aic-lidc-derived-demo-audit-v1"
SPLITS = ("train", "valid", "test")
IMAGE_EXTENSIONS = {".jpg", ".jpeg", ".png"}
PATIENT_RE = re.compile(r"LIDC-IDRI-(\d{4})", re.IGNORECASE)
DEFAULT_CLASSES = ("Benign", "Equivocal", "Malignant")


def _sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def _normal_name(name: str) -> str:
    return name.replace("\\", "/")


def _unsafe(name: str) -> bool:
    normalized = _normal_name(name)
    if normalized.startswith("/"):
        return True
    parts = normalized.split("/")
    return any(part in {"..", ""} for part in parts[:-1]) or ":" in parts[0]


def _classes(zf: zipfile.ZipFile) -> tuple[str, ...]:
    try:
        raw = zf.read("data.yaml").decode("utf-8", errors="replace")
    except KeyError:
        return DEFAULT_CLASSES
    match = re.search(r"^\s*names\s*:\s*\[([^]]+)\]", raw, re.MULTILINE)
    if not match:
        return DEFAULT_CLASSES
    values = tuple(part.strip().strip("'\"") for part in match.group(1).split(","))
    return values if values and all(values) else DEFAULT_CLASSES


def _label_counts(zf: zipfile.ZipFile, names: list[str], classes: tuple[str, ...]) -> tuple[Counter, int]:
    counts: Counter[str] = Counter()
    invalid = 0
    for name in names:
        with zf.open(name) as stream:
            text = stream.read().decode("utf-8", errors="replace")
        for line in text.splitlines():
            fields = line.split()
            if not fields:
                continue
            try:
                class_id = int(fields[0])
                values = [float(value) for value in fields[1:]]
                valid = (
                    0 <= class_id < len(classes)
                    and len(values) == 4
                    and all(math.isfinite(value) and 0 <= value <= 1 for value in values)
                )
            except (TypeError, ValueError):
                valid = False
                class_id = -1
            if not valid:
                invalid += 1
            else:
                counts[classes[class_id]] += 1
    return counts, invalid


def audit_archive(archive: Path) -> dict:
    if not archive.is_file() or archive.is_symlink():
        raise ValueError("archive must be a regular file")
    digest = _sha256(archive)
    with zipfile.ZipFile(archive) as zf:
        entries = zf.infolist()
        names = [_normal_name(entry.filename) for entry in entries]
        normalized = set()
        unsafe_members = 0
        duplicate_members = 0
        for name in names:
            if _unsafe(name):
                unsafe_members += 1
            if name in normalized:
                duplicate_members += 1
            normalized.add(name)

        classes = _classes(zf)
        split_rows: dict[str, dict] = {}
        patient_sets: dict[str, set[str]] = {}
        for split in SPLITS:
            prefix = f"{split}/"
            images = [
                name for name in names
                if name.startswith(f"{prefix}images/") and Path(name).suffix.lower() in IMAGE_EXTENSIONS
            ]
            labels = [
                name for name in names
                if name.startswith(f"{prefix}labels/") and Path(name).suffix.lower() == ".txt"
            ]
            # Images and labels live in sibling directories, so pair by the
            # archive-relative basename stem rather than the full path.
            image_stems = {Path(name).stem for name in images}
            label_stems = {Path(name).stem for name in labels}
            patients: set[str] = set()
            extraction_failures = 0
            for name in images:
                match = PATIENT_RE.search(Path(name).name)
                if match:
                    patients.add(match.group(1))
                else:
                    extraction_failures += 1
            class_counts, invalid_rows = _label_counts(zf, labels, classes)
            patient_sets[split] = patients
            split_rows[split] = {
                "images": len(images),
                "labels": len(labels),
                "imageLabelPairs": len(image_stems & label_stems),
                "missingLabels": len(image_stems - label_stems),
                "orphanLabels": len(label_stems - image_stems),
                "patients": len(patients),
                "patientExtractionFailures": extraction_failures,
                "classCounts": {name: class_counts.get(name, 0) for name in classes},
                "invalidLabelRows": invalid_rows,
                "duplicateImageStems": len(images) - len(image_stems),
                "duplicateLabelStems": len(labels) - len(label_stems),
            }

        overlap: dict[str, int] = {}
        for left, right in (("train", "valid"), ("train", "test"), ("valid", "test")):
            overlap[f"{left}__{right}"] = len(patient_sets[left] & patient_sets[right])
        class_totals = Counter()
        for row in split_rows.values():
            class_totals.update(row["classCounts"])
        total_images = sum(row["images"] for row in split_rows.values())
        total_labels = sum(row["labels"] for row in split_rows.values())
        warnings = [
            "DERIVED_2D_NOT_RAW_LIDC",
            "PATIENT_OVERLAP_ACROSS_SPLITS",
            "NOT_ELIGIBLE_FOR_CLINICAL_METRICS",
            "NO_DOUBLE_BLIND_CLINICAL_REVIEW_EVIDENCE",
            "NO_TRAINING_MEMBERSHIP_PROOF",
        ]
        return {
            "schema": SCHEMA,
            "dataset": "lidc-derived-yolo-slices-demo",
            "source": {
                "archiveName": archive.name,
                "archiveSha256": digest,
                "archiveBytes": archive.stat().st_size,
                "format": "DERIVED_2D_YOLO_SLICES",
                "modality": "CT-derived 2-D slices",
                "officialRawLidcOrLuna": False,
                "containsDicomVolumes": False,
                "containsOfficialLunaAnnotations": False,
            },
            "useScope": {
                "privateUseOnly": True,
                "studentVisible": False,
                "internalTechnicalMetricsEligible": True,
                "internalMetricScope": "slice-level engineering only",
                "clinicalScorable": False,
                "clinicalStatus": "UNSCORABLE",
                "trainingOverlapStatus": "UNKNOWN",
                "patientSplitStatus": "OVERLAP_DETECTED",
                "purpose": "private CPU demonstration and slice-level pipeline integration only",
            },
            "archive": {
                "members": len(entries),
                "unsafeMembers": unsafe_members,
                "duplicateMembers": duplicate_members,
            },
            "splits": split_rows,
            "crossSplitPatientOverlap": overlap,
            "warnings": warnings,
            "ok": unsafe_members == 0 and duplicate_members == 0,
            "totals": {
                "images": total_images,
                "labels": total_labels,
                "patientsBySplit": sum(row["patients"] for row in split_rows.values()),
                "classCounts": dict(class_totals),
            },
        }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Audit a private LIDC-derived YOLO archive")
    parser.add_argument("--archive", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args(argv)
    report = audit_archive(args.archive.resolve())
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    try:
        os.chmod(args.output, 0o600)
    except OSError:
        # Windows ACLs are managed outside POSIX mode bits; the caller still
        # controls the destination and the archive is never copied there.
        pass
    print(json.dumps({"ok": report["ok"], "clinicalStatus": report["useScope"]["clinicalStatus"],
                      "internalTechnicalMetricsEligible": report["useScope"]["internalTechnicalMetricsEligible"]}))
    return 0 if report["ok"] else 1


if __name__ == "__main__":
    raise SystemExit(main())
