#!/usr/bin/env python3
"""Read-only, reproducible audit of imported AIC datasets.

Verifies transfer/package checksums and structural integrity of the locally
staged public datasets. The report is aggregate-only: it never contains patient
text, raw IDs, DICOM paths, label rows or untrusted filenames/values. Failures
are reported as fixed reason codes only.

Clinical status is fixed:
    clinicalMetricsEligible = false
    clinicalStatus = UNSCORABLE
    trainingOverlap = UNKNOWN
    patientSplitStatus = UNVERIFIABLE (CXR patient/study UID fields are empty)

All source files are opened read-only. The report file is 0600, new private
directories 0700. Non-zero exit on any hard failure while still writing a report.

Usage:
  python scripts/audit_imported_aic_datasets.py \
    --sources-root /data/aic-datasets \
    --output /data/aic-evidence/imported-dataset-audit.json \
    [--verify-pixels]
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
import math
import os
import sys
import zipfile
from collections import Counter, defaultdict
from pathlib import Path

SCHEMA = "aic-imported-dataset-audit-v1"
MANIFEST_NAME = "checksums.json"
DEFAULT_EXPECTED_MANIFEST_SHA = "3fb37b8a4bb64c890a3523aabbb16b8ac7c84eebfb319a492ff01cc299d35cbd"
DIR_MODE = 0o700
FILE_MODE = 0o600

# Fixed reason codes; never emit untrusted filenames, IDs, label values or
# exception messages in the report.
R = {
    "PATH_ESCAPE": "PATH_ESCAPE", "ABSOLUTE_PATH": "ABSOLUTE_PATH", "DRIVE_PATH": "DRIVE_PATH",
    "SYMLINK_REJECTED": "SYMLINK_REJECTED", "EMPTY_PATH": "EMPTY_PATH", "INVALID_PATH": "INVALID_PATH",
    "SHA_MISMATCH": "SHA_MISMATCH", "BYTES_MISMATCH": "BYTES_MISMATCH", "MISSING_FILE": "MISSING_FILE",
    "DUPLICATE_PATH": "DUPLICATE_PATH", "INVALID_HASH": "INVALID_HASH", "INVALID_BYTES": "INVALID_BYTES",
    "EMPTY_MANIFEST": "EMPTY_MANIFEST", "MANIFEST_INVALID_JSON": "MANIFEST_INVALID_JSON",
    "MANIFEST_SHA_MISMATCH": "MANIFEST_SHA_MISMATCH",
    "MANIFEST_FIELD_MISSING": "MANIFEST_FIELD_MISSING", "MANIFEST_COUNT_MISMATCH": "MANIFEST_COUNT_MISMATCH",
    "SHA_MANIFEST_INVALID": "SHA_MANIFEST_INVALID", "SHA_MANIFEST_DUPLICATE": "SHA_MANIFEST_DUPLICATE",
    "DUPLICATE_IMAGE": "DUPLICATE_IMAGE", "MISSING_IMAGE": "MISSING_IMAGE", "EXTRA_IMAGE": "EXTRA_IMAGE",
    "LABEL_INVALID": "LABEL_INVALID", "LABEL_CONTRADICTION": "LABEL_CONTRADICTION",
    "LABEL_HEADER_INVALID": "LABEL_HEADER_INVALID", "LABEL_MISMATCH": "LABEL_MISMATCH",
    "ANNOTATION_MISMATCH": "ANNOTATION_MISMATCH", "ANNOTATION_INVALID": "ANNOTATION_INVALID",
    "ANNOTATION_COORD_INVALID": "ANNOTATION_COORD_INVALID",
    "ANNOTATION_HEADER_INVALID": "ANNOTATION_HEADER_INVALID",
    "NO_FINDING_WITH_COORDS": "NO_FINDING_WITH_COORDS", "ABNORMAL_MISMATCH": "ABNORMAL_MISMATCH",
    "NOFINDING_MISMATCH": "NOFINDING_MISMATCH", "EMPTY_SHA_MANIFEST": "EMPTY_SHA_MANIFEST",
    "EXPERT_INVALID": "EXPERT_INVALID", "FINAL_INVALID": "FINAL_INVALID", "ACUITY_INVALID": "ACUITY_INVALID",
    "DUPLICATE_SUBJECT": "DUPLICATE_SUBJECT", "EMPTY_SUBJECT": "EMPTY_SUBJECT",
    "REQUIRED_FIELD_MISSING": "REQUIRED_FIELD_MISSING",
    "ZIP_BAD_MEMBER": "ZIP_BAD_MEMBER", "ZIP_DUPLICATE_MEMBER": "ZIP_DUPLICATE_MEMBER",
    "ZIP_SHA_DUPLICATE": "ZIP_SHA_DUPLICATE", "ZIP_SHA_INVALID": "ZIP_SHA_INVALID",
    "PIXEL_DECODE_FAILED": "PIXEL_DECODE_FAILED", "PIXEL_DECODE_UNAVAILABLE": "PIXEL_DECODE_UNAVAILABLE",
    "DICOM_READ_FAILED": "DICOM_READ_FAILED", "OUTPUT_INSIDE_SOURCES": "OUTPUT_INSIDE_SOURCES",
    "DATASET_DIR_MISSING": "DATASET_DIR_MISSING",
}

try:
    import pydicom  # type: ignore
    _HAS_PYDICOM = True
except Exception:
    pydicom = None  # type: ignore
    _HAS_PYDICOM = False


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def _is_hex(value, n: int) -> bool:
    return isinstance(value, str) and len(value) == n and all(c in "0123456789abcdef" for c in value.lower())


def _is_hex_sha(value) -> bool:
    return _is_hex(value, 64)


def _is_hex_32(value) -> bool:
    return _is_hex(value, 32)


def _normalize_rel(rel: str) -> str:
    return "/".join(p for p in rel.replace("\\", "/").split("/") if p not in ("", "."))


def _path_problem_code(rel: str) -> str | None:
    """Return a reason code for an unsafe relative path, or None if acceptable.
    Checks absolute/UNC/drive/.. before any normalization so that a leading
    slash is never silently stripped away."""
    if not isinstance(rel, str) or rel.strip() == "":
        return R["EMPTY_PATH"]
    normalized = rel.replace("\\", "/").strip()
    if normalized.startswith("/"):
        return R["ABSOLUTE_PATH"]
    parts = [p for p in normalized.split("/") if p != ""]
    if not parts:
        return R["EMPTY_PATH"]
    if any(p == ".." for p in parts):
        return R["PATH_ESCAPE"]
    if any(":" in p for p in parts):
        return R["DRIVE_PATH"]
    return None


def safe_join(root: Path, rel: str) -> Path:
    """Resolve a manifest-relative path; reject absolute/drive/UNC/../symlink
    (including symlinked intermediate directories)."""
    if not isinstance(rel, str) or not rel or rel.strip() == "":
        raise ValueError(R["EMPTY_PATH"])
    normalized = rel.replace("\\", "/").strip()
    if normalized.startswith("/"):
        raise ValueError(R["ABSOLUTE_PATH"])
    parts = [p for p in normalized.split("/") if p != ""]
    if not parts:
        raise ValueError(R["EMPTY_PATH"])
    if any(p == ".." for p in parts):
        raise ValueError(R["PATH_ESCAPE"])
    if any(":" in p for p in parts):
        raise ValueError(R["DRIVE_PATH"])
    cur = root
    for p in parts:
        cur = cur / p
        if os.path.islink(os.fspath(cur)):
            raise ValueError(R["SYMLINK_REJECTED"])
    resolved = cur.resolve()
    try:
        resolved.relative_to(root.resolve())
    except ValueError:
        raise ValueError(R["PATH_ESCAPE"])
    return resolved


def _reject_symlink_ancestors(path: Path) -> None:
    if os.path.islink(os.fspath(path)):
        raise ValueError(R["SYMLINK_REJECTED"])
    probe = path.parent
    while True:
        if os.path.islink(os.fspath(probe)):
            raise ValueError(R["SYMLINK_REJECTED"])
        parent = probe.parent
        if parent == probe:
            break
        probe = parent


def _write_private(path: Path, payload: dict) -> None:
    _reject_symlink_ancestors(path)
    # Create only missing directories level by level (0700 each); never chmod
    # an existing parent directory.
    missing = []
    d = path.parent
    while not d.exists():
        missing.append(d)
        parent = d.parent
        if parent == d:
            break
        d = parent
    for d in reversed(missing):
        d.mkdir(mode=DIR_MODE)
        os.chmod(d, DIR_MODE)
    tmp = path.with_name(path.name + ".tmp")
    fd = os.open(os.fspath(tmp), os.O_CREAT | os.O_EXCL | os.O_WRONLY, FILE_MODE)
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            f.write(json.dumps(payload, ensure_ascii=False, indent=2) + "\n")
        os.chmod(tmp, FILE_MODE)
        os.replace(tmp, path)
    except Exception:
        try:
            os.unlink(tmp)
        except OSError:
            pass
        raise


def _read_csv_rows(path: Path) -> tuple[list[str], list[list[str]]]:
    with path.open("r", encoding="utf-8", errors="replace", newline="") as stream:
        reader = csv.reader(stream)
        header = next(reader, [])
        rows = list(reader)
    return header, rows


def _read_csv(root: Path, rel: str) -> tuple[list[str], list[list[str]]]:
    """safe_join + read CSV; raises ValueError(reason_code) on bad path/missing."""
    path = safe_join(root, rel)
    if not path.is_file():
        raise ValueError(R["MISSING_FILE"])
    return _read_csv_rows(path)


# --------------------------------------------------------------------------
# transfer manifest (top-level JSON array)
# --------------------------------------------------------------------------
def _parse_transfer_manifest(payload) -> list[dict]:
    if isinstance(payload, list):
        return payload
    if isinstance(payload, dict) and isinstance(payload.get("files"), list):
        return payload["files"]
    raise ValueError(R["EMPTY_MANIFEST"])


def verify_transfer_manifest(root: Path, expected_sha: str) -> dict:
    result = {"filesVerified": 0, "failures": []}

    def fail(code: str) -> None:
        if code not in result["failures"]:
            result["failures"].append(code)

    try:
        manifest_path = safe_join(root, MANIFEST_NAME)
    except ValueError as exc:
        fail(str(exc))
        return result
    if not manifest_path.is_file():
        fail(R["MISSING_FILE"])
        return result
    actual = sha256_file(manifest_path)
    if actual != expected_sha.lower():
        fail(R["MANIFEST_SHA_MISMATCH"])
    try:
        payload = json.loads(manifest_path.read_text(encoding="utf-8"))
    except ValueError:
        fail(R["MANIFEST_INVALID_JSON"])
        return result
    try:
        entries = _parse_transfer_manifest(payload)
    except ValueError as exc:
        fail(str(exc))
        return result
    if not entries:
        fail(R["EMPTY_MANIFEST"])
        return result

    seen: set[str] = set()
    root_resolved = root.resolve()
    for entry in entries:
        if not isinstance(entry, dict):
            fail(R["INVALID_BYTES"])
            continue
        rel = entry.get("path")
        if not isinstance(rel, str) or not rel.strip():
            fail(R["EMPTY_PATH"])
            continue
        sha = entry.get("sha256")
        size = entry.get("bytes")
        if not _is_hex_sha(sha):
            fail(R["INVALID_HASH"])
            continue
        if not isinstance(size, int) or isinstance(size, bool) or size < 0:
            fail(R["INVALID_BYTES"])
            continue
        try:
            path = safe_join(root, rel)
        except ValueError as exc:
            fail(str(exc))
            continue
        norm = path.relative_to(root_resolved).as_posix()
        if norm in seen:
            fail(R["DUPLICATE_PATH"])
            continue
        seen.add(norm)
        if not path.is_file():
            fail(R["MISSING_FILE"])
            continue
        actual_size = path.stat().st_size
        if actual_size != size:
            fail(R["BYTES_MISMATCH"])
        actual_sha = sha256_file(path)
        if actual_sha != sha.lower():
            fail(R["SHA_MISMATCH"])
        if actual_size == size and actual_sha == sha.lower():
            result["filesVerified"] += 1
    return result


# --------------------------------------------------------------------------
# package-internal SHA256SUMS.txt
# --------------------------------------------------------------------------
def _parse_sha256sums_text(text: str) -> tuple[dict[str, str], list[str]]:
    entries: dict[str, str] = {}
    problems: list[str] = []
    for line in text.splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split()
        if len(parts) != 2 or not _is_hex_sha(parts[0]):
            problems.append(R["SHA_MANIFEST_INVALID"])
            continue
        raw_name = parts[1].lstrip("*")
        code = _path_problem_code(raw_name)
        if code is not None:
            problems.append(code)
            continue
        name = _normalize_rel(raw_name)
        if not name:
            problems.append(R["SHA_MANIFEST_INVALID"])
            continue
        if name in entries:
            problems.append(R["SHA_MANIFEST_DUPLICATE"])
            continue
        entries[name] = parts[0].lower()
    return entries, problems


def verify_sha256sums_file(root: Path, rel: str) -> dict:
    result = {"entries": 0, "verified": 0, "failures": []}

    def fail(code: str) -> None:
        if code not in result["failures"]:
            result["failures"].append(code)

    try:
        path = safe_join(root, rel)
    except ValueError as exc:
        fail(str(exc))
        return result
    if not path.is_file():
        fail(R["MISSING_FILE"])
        return result
    entries, problems = _parse_sha256sums_text(path.read_text(encoding="utf-8", errors="replace"))
    for p in problems:
        fail(p)
    result["entries"] = len(entries)
    if not entries:
        fail(R["EMPTY_SHA_MANIFEST"])
        return result
    for name, want in entries.items():
        try:
            target = safe_join(path.parent, name)
        except ValueError as exc:
            fail(str(exc))
            continue
        if not target.is_file():
            fail(R["MISSING_FILE"])
            continue
        if sha256_file(target) == want:
            result["verified"] += 1
        else:
            fail(R["SHA_MISMATCH"])
    return result


# --------------------------------------------------------------------------
# VinDr-CXR
# --------------------------------------------------------------------------
def audit_vindr(root: Path, verify_pixels: bool) -> dict:
    result = {
        "name": "vindr-cxr-demo", "status": "UNVERIFIED", "patientSplitStatus": "UNVERIFIABLE",
        "images": {"count": 0, "duplicates": 0, "missing": 0, "extra": 0},
        "selectedImageLabels": {"rows": 0, "abnormal": 0, "noFinding": 0},
        "selectedAnnotations": {"rows": 0},
        "pixelDecodeVerified": False,
        "failures": [],
    }

    def fail(code: str) -> None:
        if code not in result["failures"]:
            result["failures"].append(code)

    def read_csv(rel: str):
        try:
            return _read_csv(base, rel)
        except ValueError as exc:
            fail(str(exc))
            return [], []

    try:
        base = safe_join(root, "vindr-cxr-demo")
    except ValueError as exc:
        fail(str(exc))
        result["status"] = "FAIL"
        return result
    if not base.is_dir():
        fail(R["DATASET_DIR_MISSING"])
        result["status"] = "FAIL"
        return result

    # selection manifest
    manifest_data: dict = {}
    try:
        manifest_path = safe_join(base, "selection-manifest.json")
    except ValueError as exc:
        fail(str(exc))
        manifest_path = None
    if manifest_path is None or not manifest_path.is_file():
        fail(R["MISSING_FILE"])
    else:
        try:
            manifest_data = json.loads(manifest_path.read_text(encoding="utf-8"))
            if not isinstance(manifest_data, dict):
                fail(R["MANIFEST_INVALID_JSON"])
                manifest_data = {}
        except ValueError:
            fail(R["MANIFEST_INVALID_JSON"])
    for key in ("imageIds", "selectedCount", "labelRows", "annotationRows"):
        if key not in manifest_data:
            fail(R["MANIFEST_FIELD_MISSING"])
    image_ids = [str(x) for x in manifest_data.get("imageIds", [])]
    if len(image_ids) != 50:
        fail(R["EXTRA_IMAGE"] if len(image_ids) > 50 else R["MISSING_IMAGE"])
    if len(set(image_ids)) != len(image_ids):
        fail(R["DUPLICATE_IMAGE"])
    for iid in image_ids:
        if not _is_hex_32(iid):
            fail(R["LABEL_INVALID"])

    # downloaded images
    try:
        images_dir = safe_join(base, "images")
    except ValueError as exc:
        fail(str(exc))
        images_dir = None
    dcm_files = sorted(images_dir.glob("*.dicom")) if images_dir is not None and images_dir.is_dir() else []
    result["images"]["count"] = len(dcm_files)
    downloaded = {p.stem for p in dcm_files}
    result["images"]["duplicates"] = len(dcm_files) - len(downloaded)
    if result["images"]["duplicates"]:
        fail(R["DUPLICATE_IMAGE"])
    expected = set(image_ids)
    result["images"]["missing"] = len(expected - downloaded)
    result["images"]["extra"] = len(downloaded - expected)
    if result["images"]["missing"]:
        fail(R["MISSING_IMAGE"])
    if result["images"]["extra"]:
        fail(R["EXTRA_IMAGE"])

    # DICOM identity + dimensions (identity/pixel decode are optional extras)
    dims_by_id: dict[str, tuple[int, int]] = {}
    if _HAS_PYDICOM:
        empty = Counter()
        jpeg2000 = 0
        meta_ok = True
        for p in dcm_files:
            try:
                p_safe = safe_join(images_dir, p.name)
            except ValueError as exc:
                fail(str(exc))
                meta_ok = False
                continue
            try:
                ds = pydicom.dcmread(str(p_safe), stop_before_pixels=True)
            except Exception:
                fail(R["DICOM_READ_FAILED"])
                meta_ok = False
                continue
            iid = p_safe.stem
            try:
                rows = int(getattr(ds, "Rows", 0) or 0)
                cols = int(getattr(ds, "Columns", 0) or 0)
            except (TypeError, ValueError):
                rows = cols = 0
            if rows and cols:
                dims_by_id[iid] = (rows, cols)
            for field, key in (("PatientID", "PatientID"), ("PatientName", "PatientName"),
                               ("StudyInstanceUID", "StudyInstanceUID"), ("Modality", "Modality")):
                if getattr(ds, field, None) in (None, ""):
                    empty[key] += 1
            try:
                tf = str(ds.file_meta.TransferSyntaxUID)
            except Exception:
                tf = ""
            if tf.endswith((".90", ".91")):
                jpeg2000 += 1
        result["dicom"] = {
            "verified": meta_ok,
            "emptyPatientId": empty.get("PatientID", 0),
            "emptyPatientName": empty.get("PatientName", 0),
            "emptyStudyInstanceUid": empty.get("StudyInstanceUID", 0),
            "emptyModality": empty.get("Modality", 0),
            "jpeg2000Count": jpeg2000,
        }
        if verify_pixels:
            ok = True
            try:
                import numpy as np  # type: ignore
            except Exception:
                ok = False
            for p in dcm_files:
                if not ok:
                    break
                try:
                    p_safe = safe_join(images_dir, p.name)
                except ValueError:
                    ok = False
                    break
                try:
                    ds = pydicom.dcmread(str(p_safe))
                    arr = ds.pixel_array
                except Exception:
                    ok = False
                    break
                if arr is None or getattr(arr, "size", 0) == 0:
                    ok = False
                    break
                try:
                    rows = int(getattr(ds, "Rows", 0) or 0)
                    cols = int(getattr(ds, "Columns", 0) or 0)
                except (TypeError, ValueError):
                    rows = cols = 0
                if not rows or not cols:
                    ok = False
                    break
                if getattr(arr, "ndim", 0) != 2 or tuple(arr.shape) != (rows, cols):
                    ok = False
                    break
                try:
                    if not bool(np.isfinite(arr).all()):
                        ok = False
                        break
                except Exception:
                    ok = False
                    break
            result["pixelDecodeVerified"] = ok
            if not ok:
                fail(R["PIXEL_DECODE_FAILED"])
        else:
            result["pixelDecodeVerified"] = False
    else:
        result["dicom"] = {"verified": False}
        result["pixelDecodeVerified"] = False
        if verify_pixels:
            fail(R["PIXEL_DECODE_UNAVAILABLE"])

    # label matrix (image_id + 28 0/1 columns)
    label_header, label_rows = read_csv("image_labels_selected_50.csv")
    full_label_header, full_label_rows = read_csv("image_labels_test.csv")
    result["selectedImageLabels"]["rows"] = len(label_rows)
    if not label_header or label_header[0].strip().lower() != "image_id":
        fail(R["LABEL_HEADER_INVALID"])
    if [h.strip() for h in label_header] != [h.strip() for h in full_label_header]:
        fail(R["LABEL_HEADER_INVALID"])
    label_cols = [h for h in label_header if h and h.strip().lower() != "image_id"]
    if len(set(h.strip().lower() for h in label_cols)) != len(label_cols):
        fail(R["LABEL_HEADER_INVALID"])
    no_finding_idx = None
    for i, c in enumerate(label_cols):
        if c.strip().lower() == "no finding":
            no_finding_idx = i
    if no_finding_idx is None:
        fail(R["LABEL_HEADER_INVALID"])
    full_label: dict[str, list[str]] = {}
    for row in full_label_rows:
        if len(row) < len(label_cols) + 1:
            fail(R["LABEL_INVALID"])
            continue
        iid = row[0].strip()
        if iid in full_label:
            fail(R["DUPLICATE_IMAGE"])
        full_label[iid] = [v.strip() for v in row[1:1 + len(label_cols)]]

    selected_by_id: dict[str, list[str]] = {}
    pure_no_finding_ids: set[str] = set()
    abnormal = no_finding = 0
    for row in label_rows:
        if len(row) < len(label_cols) + 1:
            fail(R["LABEL_INVALID"])
            continue
        iid = row[0].strip()
        if iid in selected_by_id:
            fail(R["DUPLICATE_IMAGE"])
        vals = [v.strip() for v in row[1:1 + len(label_cols)]]
        selected_by_id[iid] = vals
        if iid not in full_label:
            fail(R["LABEL_MISMATCH"])
        elif vals != full_label[iid]:
            fail(R["LABEL_MISMATCH"])
        try:
            bits = [int(v) for v in vals]
        except ValueError:
            fail(R["LABEL_INVALID"])
            continue
        if any(b not in (0, 1) for b in bits):
            fail(R["LABEL_INVALID"])
            continue
        nf = bits[no_finding_idx] if no_finding_idx is not None else 0
        has_finding = any(b == 1 for j, b in enumerate(bits) if j != no_finding_idx)
        if no_finding_idx is not None and nf == 1 and has_finding:
            fail(R["LABEL_CONTRADICTION"])
        if has_finding:
            abnormal += 1
        elif no_finding_idx is not None and nf == 1:
            no_finding += 1
            pure_no_finding_ids.add(iid)
    if abnormal != 25:
        fail(R["ABNORMAL_MISMATCH"])
    if no_finding != 25:
        fail(R["NOFINDING_MISMATCH"])
    result["selectedImageLabels"]["abnormal"] = abnormal
    result["selectedImageLabels"]["noFinding"] = no_finding

    # manifest count checks against observed rows
    if "selectedCount" in manifest_data and manifest_data["selectedCount"] != len(image_ids):
        fail(R["MANIFEST_COUNT_MISMATCH"])
    if "labelRows" in manifest_data and manifest_data["labelRows"] != len(label_rows):
        fail(R["MANIFEST_COUNT_MISMATCH"])

    # annotations: selected must exactly equal full multiset per selected image id
    ann_header, ann_rows = read_csv("annotations_selected_50.csv")
    full_ann_header, full_ann_rows = read_csv("annotations_test.csv")
    result["selectedAnnotations"]["rows"] = len(ann_rows)
    expected_ann = ["image_id", "class_name", "x_min", "y_min", "x_max", "y_max"]
    if [h.strip().lower() for h in ann_header] != expected_ann:
        fail(R["ANNOTATION_HEADER_INVALID"])
    if [h.strip() for h in ann_header] != [h.strip() for h in full_ann_header]:
        fail(R["ANNOTATION_HEADER_INVALID"])
    if "annotationRows" in manifest_data and manifest_data["annotationRows"] != len(ann_rows):
        fail(R["MANIFEST_COUNT_MISMATCH"])
    full_ann_by_id: dict[str, Counter] = defaultdict(Counter)
    for r in full_ann_rows:
        if r:
            full_ann_by_id[r[0].strip()][tuple(r)] += 1
    sel_ann_by_id: dict[str, Counter] = defaultdict(Counter)
    for r in ann_rows:
        if r:
            sel_ann_by_id[r[0].strip()][tuple(r)] += 1
    ids_set = set(image_ids)
    relevant_ids = set(sel_ann_by_id) | (set(full_ann_by_id) & ids_set)
    for iid in relevant_ids:
        if iid not in ids_set:
            fail(R["ANNOTATION_MISMATCH"])
        elif sel_ann_by_id.get(iid, Counter()) != full_ann_by_id.get(iid, Counter()):
            fail(R["ANNOTATION_MISMATCH"])

    for r in ann_rows:
        if len(r) < 6:
            fail(R["ANNOTATION_INVALID"])
            continue
        iid = r[0].strip()
        cls = r[1].strip()
        if not cls:
            fail(R["ANNOTATION_INVALID"])
            continue
        coord_cells = [c.strip() for c in r[2:6]]
        if cls.lower() == "no finding":
            if any(coord_cells):
                fail(R["NO_FINDING_WITH_COORDS"])
            continue
        if iid in pure_no_finding_ids:
            fail(R["NO_FINDING_WITH_COORDS"])
        if not all(coord_cells):
            fail(R["ANNOTATION_COORD_INVALID"])
            continue
        try:
            coords = [float(c) for c in coord_cells]
        except ValueError:
            fail(R["ANNOTATION_COORD_INVALID"])
            continue
        if any(not math.isfinite(c) for c in coords):
            fail(R["ANNOTATION_COORD_INVALID"])
            continue
        if coords[0] < 0 or coords[1] < 0:
            fail(R["ANNOTATION_COORD_INVALID"])
        if coords[0] > coords[2] or coords[1] > coords[3]:
            fail(R["ANNOTATION_COORD_INVALID"])
        dims = dims_by_id.get(iid)
        if dims and (coords[2] > dims[1] or coords[3] > dims[0]):
            fail(R["ANNOTATION_COORD_INVALID"])

    result["status"] = "FAIL" if result["failures"] else "PASS"
    return result


# --------------------------------------------------------------------------
# MIETIC
# --------------------------------------------------------------------------
def audit_mietic(root: Path) -> dict:
    result = {
        "name": "mietic-demo", "status": "UNVERIFIED",
        "sha256sums": {"entries": 0, "verified": 0, "failures": []},
        "mieticCsv": {"rows": 0},
        "validateSamples": {"rows": 0, "subjects": 0,
                            "expertOpinionCounts": {}, "finalDecisionCounts": {},
                            "acuityRange": None},
        "subjectIdHeaderNormalized": False,
        "failures": [],
    }

    def fail(code: str) -> None:
        if code not in result["failures"]:
            result["failures"].append(code)

    try:
        base = safe_join(root, "mietic-demo/mietic_1.0.0")
    except ValueError as exc:
        fail(str(exc))
        result["status"] = "FAIL"
        return result
    if not base.is_dir():
        fail(R["DATASET_DIR_MISSING"])
        result["status"] = "FAIL"
        return result

    sums = verify_sha256sums_file(base, "SHA256SUMS.txt")
    result["sha256sums"] = sums
    for f in sums["failures"]:
        fail(f)

    try:
        mi_header, mi_rows = _read_csv(base, "MIETIC.csv")
    except ValueError as exc:
        fail(str(exc))
        mi_header, mi_rows = [], []
    if not mi_header or [h.strip().lower() for h in mi_header[:3]] != ["instruction", "input", "output"]:
        fail(R["LABEL_HEADER_INVALID"])
    result["mieticCsv"]["rows"] = len(mi_rows)

    try:
        header, rows = _read_csv(base, "MIETIC-validate-samples.csv")
    except ValueError as exc:
        fail(str(exc))
        header, rows = [], []
    result["validateSamples"]["rows"] = len(rows)
    col: dict[str, int] = {}
    for i, h in enumerate(header):
        stripped = h.strip().lstrip("\ufeff")
        low = stripped.lower()
        if low.endswith("ubject_id"):
            col["subject"] = i
            result["subjectIdHeaderNormalized"] = True
        elif stripped == "acuity":
            col["acuity"] = i
        elif stripped == "Expert 1 Opinion":
            col["e1"] = i
        elif stripped == "Expert 2 Opinion":
            col["e2"] = i
        elif stripped == "Expert 3 Opinion":
            col["e3"] = i
        elif stripped == "Final Decision":
            col["final"] = i
    required_cols = ("subject", "acuity", "e1", "e2", "e3", "final")
    if all(k in col for k in required_cols):
        expert_counts: Counter = Counter()
        final_counts: Counter = Counter()
        subjects: set[str] = set()
        acuity_values: set[int] = set()
        for row in rows:
            if any(col[k] >= len(row) for k in ("subject", "acuity", "e1", "e2", "final")):
                fail(R["REQUIRED_FIELD_MISSING"])
                continue
            s = row[col["subject"]].strip()
            if not s:
                fail(R["EMPTY_SUBJECT"])
            elif s in subjects:
                fail(R["DUPLICATE_SUBJECT"])
            subjects.add(s)
            try:
                a = int(row[col["acuity"]].strip())
            except ValueError:
                fail(R["ACUITY_INVALID"])
            else:
                if a < 1 or a > 5:
                    fail(R["ACUITY_INVALID"])
                else:
                    acuity_values.add(a)
            for key in ("e1", "e2"):
                v = row[col[key]].strip().upper()
                if v in ("AGREE", "DISAGREE", "UNCERTAIN"):
                    expert_counts[v] += 1
                else:
                    fail(R["EXPERT_INVALID"])
            if col["e3"] < len(row):
                v = row[col["e3"]].strip().upper()
                if v in ("AGREE", "DISAGREE", "UNCERTAIN"):
                    expert_counts[v] += 1
                elif v != "":
                    fail(R["EXPERT_INVALID"])
            v = row[col["final"]].strip().upper()
            if v in ("RETAIN", "REMOVE"):
                final_counts[v] += 1
            else:
                fail(R["FINAL_INVALID"])
        result["validateSamples"]["subjects"] = len(subjects)
        result["validateSamples"]["expertOpinionCounts"] = dict(expert_counts)
        result["validateSamples"]["finalDecisionCounts"] = dict(final_counts)
        result["validateSamples"]["acuityRange"] = [min(acuity_values), max(acuity_values)] if acuity_values else None
    else:
        fail(R["LABEL_HEADER_INVALID"])

    result["status"] = "FAIL" if result["failures"] else "PASS"
    return result


# --------------------------------------------------------------------------
# MIMIC-IV-ED zip
# --------------------------------------------------------------------------
def audit_mimic_ed(root: Path) -> dict:
    result = {"name": "mimic4-ed-demo", "status": "UNVERIFIED",
              "zipMembers": 0, "macJunkMembers": 0, "shaManifestMembers": 0,
              "shaManifestVerified": 0, "failures": []}

    def fail(code: str) -> None:
        if code not in result["failures"]:
            result["failures"].append(code)

    try:
        zip_path = safe_join(root, "mimic4-ed-demo/mimic-iv-ed_2.2.zip")
    except ValueError as exc:
        fail(str(exc))
        result["status"] = "FAIL"
        return result
    if not zip_path.is_file():
        fail(R["MISSING_FILE"])
        result["status"] = "FAIL"
        return result
    try:
        with zipfile.ZipFile(zip_path) as zf:
            members = zf.infolist()
            result["zipMembers"] = len(members)
            result["macJunkMembers"] = sum(1 for m in members if "__MACOSX" in m.filename or m.filename.endswith(".DS_Store"))
            seen: set[str] = set()
            for m in members:
                name = m.filename.replace("\\", "/")
                if name in seen:
                    fail(R["ZIP_DUPLICATE_MEMBER"])
                seen.add(name)
                first = name.split("/")[0]
                if name.startswith("/") or ":" in first or any(p == ".." for p in name.split("/")):
                    fail(R["ZIP_BAD_MEMBER"])
            sha_member = None
            for m in members:
                if "__MACOSX" in m.filename or m.filename.endswith(".DS_Store"):
                    continue
                low = m.filename.lower()
                if low.endswith((".sha256", ".sha256sums", "sha256sums.txt", ".sha")):
                    sha_member = m
                    break
            if sha_member is None:
                fail(R["MISSING_FILE"])
            else:
                text = zf.read(sha_member).decode("utf-8", errors="replace")
                entries, problems = _parse_sha256sums_text(text)
                for p in problems:
                    fail(p)
                result["shaManifestMembers"] = len(entries)
                if not entries:
                    fail(R["EMPTY_SHA_MANIFEST"])
                by_name = {m.filename.replace("\\", "/"): m for m in members}
                sha_dir = "/".join(sha_member.filename.replace("\\", "/").split("/")[:-1])
                for name, want in entries.items():
                    # precise match by SHA manifest directory only (no root fallback)
                    key = (sha_dir + "/" + name) if sha_dir else name
                    member = by_name.get(key)
                    if member is None:
                        fail(R["MISSING_FILE"])
                        continue
                    h = hashlib.sha256()
                    with zf.open(member) as stream:
                        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                            h.update(chunk)
                    if h.hexdigest() != want:
                        fail(R["SHA_MISMATCH"])
                    else:
                        result["shaManifestVerified"] += 1
    except zipfile.BadZipFile:
        fail(R["MANIFEST_INVALID_JSON"])
    result["status"] = "FAIL" if result["failures"] else "PASS"
    return result


# --------------------------------------------------------------------------
# main
# --------------------------------------------------------------------------
def build_report(root: Path, verify_pixels: bool, expected_manifest_sha: str) -> dict:
    transfer = verify_transfer_manifest(root, expected_manifest_sha)
    datasets = {
        "vindr-cxr-demo": audit_vindr(root, verify_pixels),
        "mietic-demo": audit_mietic(root),
        "mimic4-ed-demo": audit_mimic_ed(root),
    }
    hard = bool(transfer["failures"]) or any(d["status"] == "FAIL" for d in datasets.values())
    return {
        "schema": SCHEMA,
        "clinicalMetricsEligible": False,
        "clinicalStatus": "UNSCORABLE",
        "trainingOverlap": "UNKNOWN",
        "patientSplitStatus": "UNVERIFIABLE",
        "transferManifest": transfer,
        "datasets": datasets,
        "ok": not hard,
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Audit imported AIC datasets (read-only)")
    parser.add_argument("--sources-root", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--verify-pixels", action="store_true")
    parser.add_argument("--expected-manifest-sha256", default=DEFAULT_EXPECTED_MANIFEST_SHA)
    args = parser.parse_args(argv)

    if os.path.islink(os.fspath(args.sources_root)):
        print("sources root must not be a symlink", file=sys.stderr)
        return 2
    root = args.sources_root.resolve()
    if not root.is_dir():
        print("sources root is not a directory", file=sys.stderr)
        return 2

    if os.path.islink(os.fspath(args.output)):
        print("output path is a symlink", file=sys.stderr)
        return 2
    out = args.output.resolve()
    try:
        out.relative_to(root)
        print("output must not be inside sources-root", file=sys.stderr)
        return 2
    except ValueError:
        pass

    try:
        _reject_symlink_ancestors(args.output)
    except ValueError:
        print("output has a symlink ancestor", file=sys.stderr)
        return 2

    try:
        report = build_report(root, args.verify_pixels, args.expected_manifest_sha256)
    except Exception as exc:  # defensive aggregate failure
        print(f"audit failed: {type(exc).__name__}", file=sys.stderr)
        report = {"schema": SCHEMA, "ok": False, "clinicalMetricsEligible": False,
                  "clinicalStatus": "UNSCORABLE", "trainingOverlap": "UNKNOWN",
                  "failure": type(exc).__name__}

    _write_private(args.output, report)
    print(json.dumps({"ok": report.get("ok", False),
                      "datasets": {k: v.get("status") for k, v in report.get("datasets", {}).items()}},
                     ensure_ascii=False))
    return 0 if report.get("ok") else 1


if __name__ == "__main__":
    raise SystemExit(main())
