#!/usr/bin/env python3
"""Validate the reviewed aggregate receipt without opening private VM data."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
from pathlib import Path

FILES = {"report.json", "clinical-handoff.json", "imaging-handoff.json", "reproduction.json",
         "imaging-audit.json", "compatibility.json", "discipline-handoff.json", "release.json",
         "private-archive-receipt.json", "gate-replay.json"}
PRIVATE_KEYS = {"caseid", "subjectid", "patientid", "patientref", "seriesid", "roiid", "locator",
                "prompt", "messages", "response", "candidate", "context", "input", "tasks",
                "caseanswers", "reviewerid", "credentialevidence", "password", "apikey", "token"}
SECRET = re.compile(r"\b(?:sk-[A-Za-z0-9_-]{20,}|AKIA[0-9A-Z]{16}|LTAI[A-Za-z0-9]{16,})\b")


def private_fields(value):
    if isinstance(value, dict):
        return any(k.lower() in PRIVATE_KEYS or private_fields(v) for k, v in value.items())
    if isinstance(value, list):
        return any(private_fields(v) for v in value)
    return isinstance(value, str) and (bool(SECRET.search(value)) or bool(re.match(r"^(?:/data/|[A-Za-z]:[\\/])", value)))


def validate(directory):
    directory = Path(directory)
    errors = []
    paths = {p.name: p for p in directory.glob("*.json")}
    if set(paths) != FILES | {"SHA256.json"}:
        return ["PUBLIC_FILE_ALLOWLIST_MISMATCH"]
    data = {name: json.loads(path.read_text(encoding="utf-8")) for name, path in paths.items()}
    hashes = data.pop("SHA256.json")
    if set(hashes) != FILES:
        errors.append("PUBLIC_CHECKSUM_ALLOWLIST_MISMATCH")
    for name, document in data.items():
        # The VM writes LF. Git can check JSON out as CRLF on Windows.
        sha = hashlib.sha256(paths[name].read_bytes().replace(b"\r\n", b"\n")).hexdigest()
        if hashes.get(name) != sha:
            errors.append("PUBLIC_CHECKSUM_MISMATCH")
        if private_fields(document):
            errors.append("PRIVATE_CONTENT_IN_PUBLIC_RECEIPT")
        for flag in ("clinicalUse", "clinicalMetricsEligible", "containsRawPatientData", "containsRawMedia",
                     "containsPrompts", "containsModelResponses", "containsCredentials"):
            if document.get(flag) is not False:
                errors.append("PUBLIC_BOUNDARY_FLAG_INVALID")
        if any(document.get(k) != data["report.json"].get(k) for k in ("runId", "cohortSha256", "versionsSha256")):
            errors.append("PUBLIC_BINDING_MISMATCH")
    report, replay = data["report.json"], data["gate-replay.json"]
    if (report.get("frozenCases") != 40 or report.get("generated") != {"triage": 20, "lab": 10, "prescription": 10}
            or report.get("actualModelCalls") != 40 or report.get("unknownTransportAttempts") != 0
            or report.get("reservedAttempts") != 40 or report.get("missing") or report.get("failureSummary")):
        errors.append("PRIMARY_RUN_COUNTS_INVALID")
    paired = list(report.get("pairedInputs", {}).values())
    if len(paired) != 4 or any(p != paired[0] or p.get("cases") != 40 for p in paired):
        errors.append("PAIRED_INPUTS_MISMATCH")
    if (not paired or replay.get("candidateSetSha256") != paired[0].get("candidateSetSha256")
            or replay.get("gateCounts") != report.get("gateCounts") or replay.get("gateMillis") != report.get("gateMillis")
            or replay.get("productionParityPassed") is not True or replay.get("actualModelCalls") != 0
            or replay.get("networkAccess") is not False or replay.get("databaseAccess") is not False
            or report.get("gateReplaySha256") != hashes.get("gate-replay.json")):
        errors.append("ISOLATED_REPLAY_INVALID")
    if (report.get("clinicalMetrics") is not None or report.get("clinicalStatus") != "UNSCORABLE"
            or data["release.json"].get("clinicalReleasePassed") is not False
            or data["compatibility.json"].get("statisticsStatus") != "COMPLETED_UNSCORABLE"):
        errors.append("PENDING_CLINICAL_GATE_MUST_FAIL")
    return sorted(set(errors))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", type=Path, default=Path("artifacts/aic-evaluation/p0-20261017"))
    args = parser.parse_args()
    try:
        reasons = validate(args.input)
    except Exception:
        reasons = ["PUBLIC_RECEIPT_INVALID"]
    print(json.dumps({"schema": "aic-p0-public-verification-v1", "ok": not reasons, "reasons": reasons}))
    raise SystemExit(1 if reasons else 0)
