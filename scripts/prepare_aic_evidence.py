#!/usr/bin/env python3
"""Prepare AIC evaluation evidence from real de-identified public sources.

This tool is deliberately separate from clinical labelling:

* It extracts SOURCE_LABELS only (raw source observations with a source file
  SHA-256 and row/locator). It never invents experts, dates, red-flag labels,
  drug-safety or imaging-similarity conclusions, and never marks anything
  ADJUDICATED.
* It freezes a patient-level train/development/test cohort. MIMIC-IV and
  MIMIC-IV-ED share one subject_id space, so a deterministic subject hash keeps
  every subject in one split across domains/derived cases. LIDC keeps its
  existing splits (gallery -> training/reference; test is never reused as a new
  independent test).
* It detects patient/series/slice/ROI identifiers that cross splits and reports
  whether each check was actually performed or the evidence was missing.
* It writes a private bundle (dirs 0700, files 0600) and a git-safe aggregate
  manifest/report that contains counts, SHA-256, seed, tool SHA and method
  notes but no raw clinical content, UIDs or filesystem paths.
* It audits training overlap. Without an explicit training cohort manifest the
  status is UNKNOWN; it never uses "split = 0" to pretend pretrain overlap is 0.
  UNKNOWN overlap cannot become VALIDATED.

Python standard library only. Example:

  python scripts/prepare_aic_evidence.py \
    --sources-root /data/aic-datasets \
    --out-root /data/aic-evidence \
    --freeze-name 2026-10-aic-p0 \
    --seed 42 \
    --git-safe-out artifacts/aic-evidence
"""
from __future__ import annotations

import argparse
import csv
import gzip
import hashlib
import json
import os
import sys
from collections import Counter, defaultdict
from pathlib import Path

SCHEMA = "aic-evidence-prep-v1"
SPLIT_NAMES = ("train", "development", "test")
LIDC_PARTITIONS = ("gallery", "development", "test")
LIDC_TO_SPLIT = {"gallery": "train", "development": "development", "test": "test"}
# gallery is reused as a training/reference partition and is never silently
# promoted into a new independent test split.

SOURCE_LABEL_STATUS = "SOURCE_RAW"
GIT_SAFE_DIR_MODE = 0o755
PRIVATE_DIR_MODE = 0o700
PRIVATE_FILE_MODE = 0o600


# --------------------------------------------------------------------------
# hashing / fingerprints
# --------------------------------------------------------------------------
def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def sha256_str(text: str) -> str:
    return sha256_bytes(text.encode("utf-8"))


def canonical_json(obj) -> str:
    return json.dumps(obj, sort_keys=True, ensure_ascii=False, separators=(",", ":"))


def tool_sha256() -> str:
    return sha256_file(Path(__file__))


def fingerprint_inputs(source_files: list[Path]) -> str:
    """Deterministic fingerprint of the input files (relative path + SHA-256)."""
    entries = sorted({str(f): sha256_file(f) for f in source_files}.items())
    return sha256_str(canonical_json(entries))


# --------------------------------------------------------------------------
# cohort freeze
# --------------------------------------------------------------------------
def deterministic_partition(subject_id: str, seed: int, ratios=(60, 20, 20)) -> str:
    if sum(ratios) != 100 or any(r < 0 for r in ratios):
        raise ValueError("ratios must be non-negative and sum to 100")
    digest = hashlib.sha256(f"{seed}:{subject_id}".encode("utf-8")).digest()
    bucket = (digest[0] << 8) | digest[1]  # 0..65535
    total = sum(ratios)
    acc = 0
    for name, ratio in zip(SPLIT_NAMES, ratios):
        acc += ratio
        if bucket < acc * 65536 // total:
            return name
    return "test"


def build_mimic_splits(subjects: set[str], seed: int, ratios=(60, 20, 20)) -> dict[str, str]:
    return {subject: deterministic_partition(subject, seed, ratios) for subject in sorted(subjects)}


def pseudonym(subject_id: str) -> str:
    """Deterministic de-identified subject pseudonym for git-safe/work-package use."""
    return sha256_str(f"subject:{subject_id}")[:16]


def quota_split(subjects: list[str], *, seed: int, test_min: int = 20, dev_min: int = 10,
                ratios: tuple[int, int, int] = (50, 20, 30)) -> tuple[dict[str, str], dict[str, int]]:
    """Deterministic quota split over a seed-keyed subject order.

    The strategy is fixed in advance and is never adjusted by model results.
    test is filled first (>= test_min when enough subjects exist), then
    development (>= dev_min), then the remainder is train. Returns
    (subject -> split, shortfall) where shortfall records the real deficit when
    the data is too small."""
    ordered = sorted(subjects, key=lambda subject: sha256_str(f"{seed}:{subject}"))
    n = len(ordered)
    test_count = min(n, max(test_min, round(n * ratios[2] / 100)))
    remaining = n - test_count
    dev_count = min(remaining, max(dev_min, round(n * ratios[1] / 100)))
    split: dict[str, str] = {}
    for subject in ordered[:test_count]:
        split[subject] = "test"
    for subject in ordered[test_count:test_count + dev_count]:
        split[subject] = "development"
    for subject in ordered[test_count + dev_count:]:
        split[subject] = "train"
    shortfall = {"triageTest": max(0, test_min - test_count),
                 "triageDevelopment": max(0, dev_min - dev_count)}
    return split, shortfall


def merge_lidc_splits(patient_partitions: dict[str, str]) -> dict[str, str]:
    out: dict[str, str] = {}
    for patient, partition in patient_partitions.items():
        partition = str(partition)
        if partition not in LIDC_PARTITIONS:
            raise ValueError(f"invalid LIDC partition {partition!r} for {patient}")
        out[str(patient)] = LIDC_TO_SPLIT[partition]
    return out


# --------------------------------------------------------------------------
# cross-split detection
# --------------------------------------------------------------------------
def lidc_identity_values(record: dict) -> dict[str, list[str]]:
    """Deep LIDC identifiers for cross-split auditing (mirrors
    audit_lidc_split_leakage.identity_values)."""
    selected = record.get("selectedAnnotation") or {}
    values: dict[str, set[str]] = defaultdict(set)

    def add(key: str, value) -> None:
        if value not in (None, ""):
            values[key].add(str(value))

    for key in ("caseId", "evidenceId", "trackingUID"):
        add(key, record.get(key))
    for key in ("annotationId", "segSOPInstanceUID", "segSHA256", "trackingUID"):
        add(key, selected.get(key))
    for uid in selected.get("sourceInstances") or []:
        add("sourceSOPInstanceUID", uid)
    for reader in selected.get("directSR") or []:
        if not isinstance(reader, dict):
            continue
        for key in ("srSOPInstanceUID", "srSHA256"):
            add(key, reader.get(key))
        fields = reader.get("fields") or {}
        for item in fields.get("Source series for segmentation") or []:
            if isinstance(item, dict) and item.get("value"):
                add("sourceSeriesInstanceUID", item.get("value"))
        for item in fields.get("Tracking Unique Identifier") or []:
            if isinstance(item, dict) and item.get("value"):
                add("srTrackingUID", item.get("value"))
    for image in record.get("images") or []:
        if isinstance(image, dict):
            for key in ("tightSHA256", "contextSHA256"):
                add("cropSHA256", image.get(key))
    return {key: sorted(v) for key, v in values.items()}


def detect_cross_partition(records: list[dict], subject_split: dict[str, str],
                           id_fields: tuple[str, ...]) -> tuple[list[dict], set[str]]:
    """Return (conflicts, checked_fields). Subjects absent from the split map
    are reported as conflicts, never silently ignored."""
    owner: dict[tuple[str, str], set[str]] = defaultdict(set)
    present: set[str] = set()
    conflicts: list[dict] = []
    for record in records:
        subject = str(record.get("subjectId") or "")
        if not subject:
            conflicts.append({"field": "subjectId", "value": "", "error": "record missing subjectId"})
            continue
        split = subject_split.get(subject)
        if split is None:
            conflicts.append({"field": "subjectId", "value": subject, "error": "subject not present in split map"})
            continue
        for field in id_fields:
            value = record.get(field)
            if value not in (None, ""):
                owner[(field, str(value))].add(split)
                present.add(field)
    for (field, value), splits in sorted(owner.items()):
        if len(splits) > 1:
            conflicts.append({"field": field, "value": value, "splits": sorted(splits)})
    return conflicts, present


# --------------------------------------------------------------------------
# training overlap audit
# --------------------------------------------------------------------------
def training_overlap_audit(model_inventory: list[dict] | None,
                           training_cohort: dict[str, str] | None,
                           evaluation_subjects: set[str],
                           cohort_binding_sha: str | None = None) -> dict:
    """Audit training overlap (fail closed).

    A matching cohort SHA only proves the intersection with the specified list,
    never the full pretraining set. A zero local intersection is therefore
    LOCAL_COHORT_NO_MATCH with clinicalScorable=false, not CONFIRMED_ABSENT.
    Missing disclosure, invalid entries or a proof that does not bind to the
    cohort SHA all return UNKNOWN. clinicalScorable is never true here; an
    external human review of the inventory scope is required to upgrade."""

    def unknown(message: str) -> dict:
        return {"status": "UNKNOWN", "localOverlapCount": None, "proofs": [],
                "reasons": [message], "clinicalScorable": False}

    if not training_cohort:
        return unknown("no training cohort manifest provided; overlap is UNKNOWN")
    if not model_inventory:
        return unknown("no model training disclosure/proof provided; overlap is UNKNOWN (fail closed)")

    proofs: list[dict] = []
    for model in model_inventory:
        if not isinstance(model, dict):
            return unknown("invalid model inventory entry (not an object); fail closed")
        model_id = model.get("modelId", "unknown-model")
        disclosed = model.get("trainingDisclosed") is True
        proof_sha = model.get("proofSha")
        if not disclosed or not isinstance(proof_sha, str) or not proof_sha.strip():
            return unknown(f"{model_id}: trainingDisclosed/proofSha missing or not a non-empty string")
        if cohort_binding_sha is not None and proof_sha != cohort_binding_sha:
            return unknown(f"{model_id}: proofSha does not match the training cohort binding SHA")
        proofs.append({"modelId": model_id, "proofSha": proof_sha,
                       "trainingCohortRef": model.get("trainingCohortRef"),
                       "pretrainSource": model.get("pretrainSource")})

    overlap_count = len(set(training_cohort) & evaluation_subjects)
    if overlap_count == 0:
        return {"status": "LOCAL_COHORT_NO_MATCH", "localOverlapCount": 0,
                "proofs": proofs,
                "reasons": [
                    "local cohort intersection is 0; this proves only the specified list, "
                    "not the full pretraining set. Human verification of the inventory "
                    "scope is required before any external upgrade."],
                "clinicalScorable": False}
    return {"status": "LOCAL_COHORT_MATCH", "localOverlapCount": overlap_count,
            "proofs": proofs, "reasons": [], "clinicalScorable": False}


# --------------------------------------------------------------------------
# source label extraction
# --------------------------------------------------------------------------
def _locator(source_file: str, row_index: int) -> str:
    return f"{source_file}#row{row_index}"


def _open_maybe_gzip(path: Path):
    if path.name.endswith(".gz"):
        return gzip.open(path, "rt", encoding="utf-8", newline="")
    return path.open("r", encoding="utf-8", newline="")


def _read_csv_rows(path: Path) -> list[dict]:
    with _open_maybe_gzip(path) as stream:
        return list(csv.DictReader(stream))


def _verify_mimic_sha256sums(source_files: list[Path]) -> None:
    """Re-verify MIMIC CSVs against the official SHA256SUMS.txt at the 2.2 root.

    The manifest keys are dataset-relative paths (hosp/labevents.csv.gz,
    ed/triage.csv.gz), not basenames. Any missing entry or hash mismatch
    RAISES so a corrupt input can never be frozen."""
    sums_by_root: dict[Path, dict[str, str]] = {}
    for source in source_files:
        root = source.parent.parent  # .../2.2
        sums_file = root / "SHA256SUMS.txt"
        if not sums_file.is_file():
            raise ValueError(f"official SHA256SUMS.txt missing at {root}")
        if sums_file not in sums_by_root:
            expected: dict[str, str] = {}
            for line in sums_file.read_text(encoding="utf-8", errors="replace").splitlines():
                parts = line.split()
                if len(parts) >= 2:
                    expected[parts[1].lstrip("*")] = parts[0].lower()
            sums_by_root[sums_file] = expected
        expected = sums_by_root[sums_file]
        relative = source.relative_to(sums_file.parent).as_posix()
        want = expected.get(relative)
        if want is None:
            raise ValueError(f"{relative}: no entry in SHA256SUMS.txt")
        got = sha256_file(source)
        if got != want:
            raise ValueError(f"{relative}: SHA256 mismatch (expected {want}, got {got})")


def extract_mimic_labels(sources_root: Path) -> dict:
    """Extract MIMIC source labels: ED triage acuity, lab observations,
    prescription observations. Defensive: missing files/columns produce an
    'insufficient' note, never a fabricated label."""
    labels: list[dict] = []
    notes: list[str] = []
    source_files: list[Path] = []

    def find(*rel_parts: str) -> Path | None:
        p = sources_root.joinpath(*rel_parts)
        return p if p.is_file() else None

    def add_label(domain: str, subject_id: str, source_file: str, sha: str,
                  row_index: int, payload: dict,
                  status: str = SOURCE_LABEL_STATUS, reason: str | None = None) -> None:
        labels.append({
            "schema": "aic-source-label-v1",
            "domain": domain,
            "subjectId": subject_id,
            "source": "mimic",
            "sourceFile": source_file,
            "sourceFileSha256": sha,
            "locator": _locator(source_file, row_index),
            "sourceLabelStatus": status,
            "reason": reason,
            "fields": payload,
        })

    patients_file = find("physionet", "mimic-iv-demo", "2.2", "hosp", "patients.csv.gz")
    patients: dict[str, dict] = {}
    if patients_file:
        source_files.append(patients_file)
        for row in _read_csv_rows(patients_file):
            sid = row.get("subject_id")
            if sid:
                patients[sid] = {"gender": row.get("gender"), "anchorAge": row.get("anchor_age")}
    d_labitems_file = find("physionet", "mimic-iv-demo", "2.2", "hosp", "d_labitems.csv.gz")
    d_labitems: dict[str, str] = {}
    if d_labitems_file:
        source_files.append(d_labitems_file)
        for row in _read_csv_rows(d_labitems_file):
            itemid = row.get("itemid")
            if itemid:
                d_labitems[itemid] = row.get("label") or ""

    # ED triage -> triage.acuity (missing acuity kept, never dropped to shrink the denominator)
    triage = find("physionet", "mimic-iv-ed-demo", "2.2", "ed", "triage.csv.gz")
    if triage:
        source_files.append(triage)
        sha = sha256_file(triage)
        for i, row in enumerate(_read_csv_rows(triage)):
            subject = row.get("subject_id")
            if not subject:
                continue
            acuity = row.get("acuity")
            vital_keys = ("temperature", "heartrate", "resprate", "o2sat", "sbp", "dbp", "pain")
            vitals = {k: row.get(k) for k in vital_keys if row.get(k) not in (None, "")}
            units = {"temperature": "Fahrenheit", "heartrate": "/min", "resprate": "/min",
                     "o2sat": "%", "sbp": "mmHg", "dbp": "mmHg"}
            if acuity not in (None, ""):
                add_label("triage", subject, "triage.csv.gz", sha, i,
                          {"chiefComplaint": row.get("chiefcomplaint"), "acuity": acuity,
                           "units": units, **vitals})
            else:
                add_label("triage", subject, "triage.csv.gz", sha, i,
                          {"chiefComplaint": row.get("chiefcomplaint"), "acuity": None,
                           "units": units, **vitals},
                          status="SOURCE_LABEL_MISSING", reason="acuity missing in source")
    else:
        notes.append("mimic triage.csv.gz missing; triage source labels insufficient")

    # lab -> lab flag/value/unit/reference
    lab = find("physionet", "mimic-iv-demo", "2.2", "hosp", "labevents.csv.gz")
    if lab:
        source_files.append(lab)
        sha = sha256_file(lab)
        for i, row in enumerate(_read_csv_rows(lab)):
            subject = row.get("subject_id")
            if not subject:
                continue
            value = row.get("valuenum") or row.get("value")
            itemid = row.get("itemid")
            fields = {
                "itemId": itemid,
                "itemName": d_labitems.get(itemid, ""),
                "value": value,
                "unit": row.get("valueuom"),
                "flag": row.get("flag"),
                "refRangeLower": row.get("ref_range_lower"),
                "refRangeUpper": row.get("ref_range_upper"),
            }
            if value in (None, ""):
                add_label("lab", subject, "labevents.csv.gz", sha, i, fields,
                          status="SOURCE_LABEL_MISSING", reason="lab value missing in source")
            else:
                add_label("lab", subject, "labevents.csv.gz", sha, i, fields)
    else:
        notes.append("mimic labevents.csv.gz missing; lab source labels insufficient")

    # prescriptions -> observations only (no safety conclusions)
    rx = find("physionet", "mimic-iv-demo", "2.2", "hosp", "prescriptions.csv.gz")
    if rx:
        source_files.append(rx)
        sha = sha256_file(rx)
        grouped: dict[tuple, list] = defaultdict(list)
        for i, row in enumerate(_read_csv_rows(rx)):
            subject = row.get("subject_id")
            if not subject:
                continue
            key = (subject, row.get("hadm_id"), row.get("starttime"), row.get("stoptime"))
            grouped[key].append((i, row))
        for (subject, _hadm, _start, _stop), items in grouped.items():
            drugs = []
            for i, row in items:
                drug = row.get("drug")
                if drug not in (None, ""):
                    drugs.append({"drug": drug, "dose": row.get("dose_val_rx"),
                                  "doseUnit": row.get("dose_unit_rx"), "route": row.get("route"),
                                  "locator": _locator("prescriptions.csv.gz", i)})
            if drugs:
                p = patients.get(subject, {})
                add_label("prescription", subject, "prescriptions.csv.gz", sha, items[0][0], {
                    "medications": drugs,
                    "sourceRows": len(items),
                    "gender": p.get("gender"),
                    "anchorAge": p.get("anchorAge"),
                    "allergies": "unknown",
                    "note": "same hadm_id/starttime/stoptime medications grouped; no safety conclusion inferred",
                })
    else:
        notes.append("mimic prescriptions.csv.gz missing; prescription source labels insufficient")

    _verify_mimic_sha256sums(source_files)
    return {"schema": SCHEMA, "source": "mimic", "labels": labels,
            "sourceFiles": [str(f) for f in source_files],
            "notes": notes, "insufficient": not labels}


def extract_lidc_labels(sources_root: Path) -> dict:
    """Extract LIDC directSR raw reader attributes as source labels. Never
    marks them ADJUDICATED and never derives similarity conclusions."""
    staging = sources_root / "lidc-staging-300"
    labels: list[dict] = []
    notes: list[str] = []
    source_files: list[Path] = []
    if not staging.is_dir():
        return {"schema": SCHEMA, "source": "lidc", "labels": [],
                "sourceFiles": [], "notes": ["lidc-staging-300 missing"],
                "insufficient": True}

    split_file = staging / "patient-splits.json"
    if split_file.is_file():
        source_files.append(split_file)
    manifest_file = staging / "candidate-manifest.json"
    if manifest_file.is_file():
        source_files.append(manifest_file)
        try:
            manifest = json.loads(manifest_file.read_text(encoding="utf-8"))
        except (OSError, ValueError) as exc:
            notes.append(f"candidate-manifest.json unreadable: {exc}")
            manifest = None
    else:
        manifest = None

    if manifest is None:
        return {"schema": SCHEMA, "source": "lidc", "labels": [],
                "sourceFiles": [str(f) for f in source_files],
                "notes": notes + ["candidate-manifest.json missing"],
                "insufficient": True}

    records = manifest if isinstance(manifest, list) else manifest.get("records", [])
    manifest_sha = sha256_file(manifest_file)
    for i, record in enumerate(records):
        subject = record.get("subjectId")
        selected = record.get("selectedAnnotation") or {}
        for j, reader in enumerate(selected.get("directSR") or []):
            fields = reader.get("fields") or {}
            raw = {}
            for key, value in fields.items():
                if isinstance(value, dict):
                    raw[key] = value.get("value")
                else:
                    raw[key] = value
            labels.append({
                "schema": "aic-source-label-v1",
                "domain": "imaging",
                "subjectId": subject,
                "source": "lidc-directSR",
                "sourceFile": "candidate-manifest.json",
                "sourceFileSha256": manifest_sha,
                "locator": f"records[{i}].directSR[{j}]",
                "sourceLabelStatus": SOURCE_LABEL_STATUS,
                "fields": raw,
                "identifiers": lidc_identity_values(record),
            })
    return {"schema": SCHEMA, "source": "lidc", "labels": labels,
            "sourceFiles": [str(f) for f in source_files],
            "notes": notes, "insufficient": not labels}


# --------------------------------------------------------------------------
# manifest / bundle
# --------------------------------------------------------------------------
def build_manifest(*, freeze_name: str, seed: int, subject_split: dict[str, str],
                   source_files: list[Path], derived_relations: list[dict],
                   cross_partition: dict, training_overlap: dict,
                   shortfall: dict | None = None,
                   split_unit: str = "SUBJECT") -> dict:
    counts = dict(Counter(subject_split.values()))
    manifest = {
        "schema": "aic-evidence-freeze-v1",
        "freezeName": freeze_name,
        "seed": seed,
        "toolSha256": tool_sha256(),
        "inputFingerprint": fingerprint_inputs(source_files),
        "sourceFileSha256": {str(f): sha256_file(f) for f in sorted(source_files)},
        "splitUnit": split_unit,
        "splitCounts": {name: counts.get(name, 0) for name in SPLIT_NAMES},
        "subjectSplitSha256": sha256_str(canonical_json(dict(sorted(subject_split.items())))),
        "shortfall": shortfall or {},
        "derivedRelations": derived_relations,
        "crossPartition": cross_partition,
        "trainingOverlap": training_overlap,
        "limitations": [
            "source labels are raw source observations, never adjudicated clinical labels",
            "gallery is reused as training/reference; test is never promoted to a new test",
            "UNKNOWN training overlap cannot be VALIDATED",
        ],
    }
    manifest["contentFingerprint"] = sha256_str(canonical_json({
        k: v for k, v in manifest.items() if k != "contentFingerprint"
    }))
    return manifest


def _json_bytes(obj) -> bytes:
    return (json.dumps(obj, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def _build_output_files(labels_by_domain: dict[str, list[dict]],
                        subject_split: dict[str, str]) -> dict[str, bytes]:
    """Build every private-bundle file as bytes in memory (no disk writes)."""
    files: dict[str, bytes] = {}
    for domain, labels in labels_by_domain.items():
        files[f"source-labels/{domain}.json"] = _json_bytes({"domain": domain, "labels": labels})

    raw_subjects = sorted(subject_split.keys())
    patient_map = {subject: pseudonym(subject) for subject in raw_subjects}
    files["private/patient-map.json"] = _json_bytes(patient_map)
    files["private/patient-splits.json"] = _json_bytes(
        {subject: subject_split.get(subject) for subject in raw_subjects})

    for domain, labels in labels_by_domain.items():
        test_rows = []
        for label in labels:
            subject = str(label.get("subjectId") or "")
            if subject_split.get(subject) == "test":
                test_rows.append({
                    "caseId": sha256_str(f"{domain}:{subject}:{label.get('locator')}")[:16],
                    "subjectId": patient_map.get(subject),
                    "domain": domain,
                    "context": label.get("fields", {}),
                    "sourceFileSha256": label.get("sourceFileSha256"),
                    "locator": label.get("locator"),
                    "clinicalLabel": None,
                })
        files[f"blind-workpackages/{domain}.json"] = _json_bytes({
            "domain": domain, "split": "test", "items": test_rows,
            "annotationRequired": "two raters + adjudicator", "label": None})
    return files


def _outputs_sha256(files: dict[str, bytes]) -> str:
    entries = sorted((rel, sha256_bytes(data)) for rel, data in files.items())
    return sha256_str(canonical_json(entries))


def write_private_bundle(out_root: Path, freeze_name: str, manifest: dict,
                         labels_by_domain: dict[str, list[dict]],
                         subject_split: dict[str, str]) -> Path:
    freeze_dir = out_root / freeze_name
    manifest_path = freeze_dir / "manifest.json"

    output_files = _build_output_files(labels_by_domain, subject_split)
    manifest = dict(manifest)
    manifest["outputsSha256"] = _outputs_sha256(output_files)
    # contentFingerprint includes outputsSha256 but never hashes itself.
    content_fp = sha256_str(canonical_json(
        {k: v for k, v in manifest.items() if k != "contentFingerprint"}))
    manifest["contentFingerprint"] = content_fp

    if freeze_dir.exists():
        if not manifest_path.is_file():
            raise FileExistsError(f"freeze {freeze_name} already exists without a manifest")
        existing = json.loads(manifest_path.read_text(encoding="utf-8"))
        stored_fp = existing.get("contentFingerprint")
        recomputed = sha256_str(canonical_json(
            {k: v for k, v in existing.items() if k != "contentFingerprint"}))
        if stored_fp != recomputed:
            raise FileExistsError(f"freeze {freeze_name} manifest was tampered (stored fingerprint != recomputed)")
        if recomputed != content_fp:
            raise FileExistsError(
                f"freeze {freeze_name} already exists with different content; "
                f"use a new --freeze-name")
        for rel, data in output_files.items():
            p = freeze_dir / rel
            if not p.is_file():
                raise FileExistsError(f"freeze {freeze_name} missing frozen file {rel}")
            if sha256_file(p) != sha256_bytes(data):
                raise FileExistsError(f"freeze {freeze_name} file {rel} was modified")
        return freeze_dir  # idempotent: identical content, do not rewrite

    os.makedirs(freeze_dir, mode=PRIVATE_DIR_MODE, exist_ok=False)
    manifest_path.write_bytes(_json_bytes(manifest))
    os.chmod(manifest_path, PRIVATE_FILE_MODE)
    for rel, data in output_files.items():
        p = freeze_dir / rel
        p.parent.mkdir(parents=True, exist_ok=True)
        os.chmod(p.parent, PRIVATE_DIR_MODE)
        p.write_bytes(data)
        os.chmod(p, PRIVATE_FILE_MODE)
    return freeze_dir


def write_git_safe_report(out_path: Path, manifest: dict, labels_by_domain: dict[str, list[dict]]) -> None:
    out_path.parent.mkdir(parents=True, exist_ok=True)
    report = {
        "schema": "aic-evidence-git-safe-report-v1",
        "freezeName": manifest["freezeName"],
        "seed": manifest["seed"],
        "toolSha256": manifest["toolSha256"],
        "inputFingerprint": manifest["inputFingerprint"],
        "splitCounts": manifest["splitCounts"],
        "trainingOverlap": manifest["trainingOverlap"],
        "domainSourceLabelCounts": {domain: len(labels) for domain, labels in labels_by_domain.items()},
        "crossPartition": manifest["crossPartition"],
        "limitations": manifest["limitations"],
    }
    out_path.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


# --------------------------------------------------------------------------
# CLI
# --------------------------------------------------------------------------
def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Prepare AIC evaluation evidence")
    parser.add_argument("--sources-root", type=Path, default=Path("/data/aic-datasets"))
    parser.add_argument("--out-root", type=Path, default=Path("/data/aic-evidence"))
    parser.add_argument("--freeze-name", required=True)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--git-safe-out", type=Path, default=Path("artifacts/aic-evidence/report.json"))
    parser.add_argument("--model-inventory", type=Path)
    parser.add_argument("--training-cohort", type=Path, action="append", default=[])
    args = parser.parse_args(argv)

    mimic = extract_mimic_labels(args.sources_root)
    lidc = extract_lidc_labels(args.sources_root)

    labels_by_domain: dict[str, list[dict]] = defaultdict(list)
    for label in mimic["labels"]:
        labels_by_domain[label["domain"]].append(label)
    for label in lidc["labels"]:
        labels_by_domain[label["domain"]].append(label)

    triage_subjects = sorted({label["subjectId"] for label in labels_by_domain.get("triage", [])})
    iv_subjects = sorted({label["subjectId"] for label in mimic["labels"]
                          if label["domain"] in ("lab", "prescription")})
    mimic_splits, shortfall = quota_split(triage_subjects, seed=args.seed)
    for subject in iv_subjects:
        mimic_splits.setdefault(subject, deterministic_partition(subject, args.seed))

    # LIDC existing splits (preserved)
    lidc_splits: dict[str, str] = {}
    lidc_split_file = args.sources_root / "lidc-staging-300" / "patient-splits.json"
    if lidc_split_file.is_file():
        payload = json.loads(lidc_split_file.read_text(encoding="utf-8"))
        lidc_splits = merge_lidc_splits(payload.get("partitions", {}))
    elif lidc["labels"]:
        print("lidc patient-splits.json missing; refusing to auto-assign all-train", file=sys.stderr)
        return 2
    else:
        lidc_splits = {}

    subject_split = {**mimic_splits, **lidc_splits}

    def cross_records():
        # MIMIC: only patient identity (subjectId); never shared file/version/content
        # fields such as schema/source/sourceFile/sourceFileSha256.
        for label in mimic["labels"]:
            yield {"subjectId": label.get("subjectId")}
        # LIDC: only the identity_values whitelist (deep identifiers), all values.
        for label in lidc["labels"]:
            subject = label.get("subjectId")
            identifiers = label.get("identifiers") or {}
            if not identifiers:
                yield {"subjectId": subject}
                continue
            for key, values in identifiers.items():
                for value in values:
                    yield {"subjectId": subject, key: value}
    all_records = list(cross_records())
    id_fields = tuple(sorted({key for rec in all_records for key in rec if key != "subjectId"}))
    cross_conflicts, checked_fields = detect_cross_partition(all_records, subject_split, id_fields)
    cross_partition = {
        "checkedFields": sorted(checked_fields),
        "conflicts": cross_conflicts,
        "pass": not cross_conflicts,
    }
    if not cross_partition["pass"]:
        print("cross-partition conflicts detected; refusing to freeze", file=sys.stderr)
        return 2

    model_inventory = None
    if args.model_inventory:
        model_inventory = json.loads(args.model_inventory.read_text(encoding="utf-8"))
    training_cohort: dict[str, str] | None = None
    cohort_binding_sha: str | None = None
    for path in args.training_cohort:
        p = Path(path)
        payload = json.loads(p.read_text(encoding="utf-8"))
        part = payload.get("partitions", payload)
        training_cohort = {str(k): str(v) for k, v in part.items()}
        cohort_binding_sha = sha256_file(p)
    overlap = training_overlap_audit(model_inventory, training_cohort, set(subject_split),
                                     cohort_binding_sha=cohort_binding_sha)

    source_files: list[Path] = [Path(p) for p in mimic.get("sourceFiles", [])]
    source_files += [Path(p) for p in lidc.get("sourceFiles", [])]

    manifest = build_manifest(
        freeze_name=args.freeze_name, seed=args.seed, subject_split=subject_split,
        source_files=[p for p in source_files if p.is_file()],
        derived_relations=[], cross_partition=cross_partition, training_overlap=overlap,
        shortfall=shortfall,
    )

    if not labels_by_domain:
        print("no source labels produced; nothing to freeze", file=sys.stderr)
        return 2

    freeze_dir = write_private_bundle(args.out_root, args.freeze_name, manifest,
                                      dict(labels_by_domain), subject_split)
    write_git_safe_report(args.git_safe_out, manifest, dict(labels_by_domain))

    print(json.dumps({
        "freezeDir": str(freeze_dir),
        "gitSafeReport": str(args.git_safe_out),
        "subjectCount": len(subject_split),
        "splitCounts": manifest["splitCounts"],
        "sourceLabelCounts": {d: len(v) for d, v in labels_by_domain.items()},
        "crossPartitionPass": cross_partition["pass"],
        "trainingOverlap": overlap["status"],
    }, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
