"""Versioned, immutable private experiment files and aggregate-safe receipts."""
from __future__ import annotations

import datetime as dt
import hashlib
import json
import os
import re
import tempfile
from pathlib import Path

DOMAINS = ("triage", "lab", "prescription")
METHODS = ("none", "source_validity", "source_version", "claim_level")
TARGETS = {"triage": 20, "lab": 10, "prescription": 10}


def now():
    return dt.datetime.now(dt.timezone.utc).isoformat()


def digest(value):
    return hashlib.sha256(json.dumps(value, ensure_ascii=False, sort_keys=True,
                                     separators=(",", ":")).encode()).hexdigest()


def file_sha(path):
    h = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def read(path):
    return json.loads(Path(path).read_text(encoding="utf-8-sig"))


def write(path, value, *, immutable=False):
    path = Path(path)
    if immutable and path.exists():
        if read(path) != value:
            raise ValueError("IMMUTABLE_ARTIFACT_CONFLICT")
        return
    path.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    os.chmod(path.parent, 0o700)
    handle, tmp = tempfile.mkstemp(dir=path.parent, prefix=".aic-")
    try:
        with os.fdopen(handle, "w", encoding="utf-8", newline="\n") as stream:
            json.dump(value, stream, ensure_ascii=False, sort_keys=True, indent=2)
            stream.write("\n")
            stream.flush()
            os.fsync(stream.fileno())
        os.chmod(tmp, 0o600)
        os.replace(tmp, path)
    finally:
        if os.path.exists(tmp):
            os.unlink(tmp)


def safe_id(value):
    if not isinstance(value, str) or not re.fullmatch(r"[A-Za-z0-9_.-]{1,100}", value) or value in {".", ".."}:
        raise ValueError("INVALID_ARTIFACT_ID")
    return value


def within(root, relative):
    root = Path(root).resolve()
    path = (root / relative).resolve()
    if not path.is_relative_to(root) or path == root:
        raise ValueError("PATH_OUTSIDE_PRIVATE_ROOT")
    return path


def verified(path, expected):
    if not isinstance(expected, str) or not re.fullmatch(r"[0-9a-f]{64}", expected) or file_sha(path) != expected:
        raise ValueError("ARTIFACT_HASH_MISMATCH")
    return read(path)


def binding(run):
    return {key: run[key] for key in ("runId", "cohortSha256", "versionsSha256")}


def load_run(root):
    run = read(Path(root) / "run.json")
    safe_id(run["runId"])
    cohort = verified(Path(root) / "cohort.json", run["cohortFileSha256"])
    if digest(cohort) != run["cohortSha256"] or digest(run["versions"]) != run["versionsSha256"]:
        raise ValueError("RUN_BINDING_MISMATCH")
    return run, cohort


def public_base(schema, run=None):
    return {"schema": schema, **(binding(run) if run else {}),
            "clinicalUse": False, "clinicalMetricsEligible": False,
            "containsRawPatientData": False, "containsRawMedia": False,
            "containsPrompts": False, "containsModelResponses": False,
            "containsCredentials": False}


def timestamp(value):
    try:
        time = dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
    except (ValueError, TypeError, AttributeError):
        raise ValueError("INVALID_REVIEW_TIMESTAMP") from None
    if time.tzinfo is None or time > dt.datetime.now(dt.timezone.utc) + dt.timedelta(minutes=5):
        raise ValueError("INVALID_REVIEW_TIMESTAMP")
    return time
