#!/usr/bin/env python3
"""Build an aggregate AIC readiness report without reading clinical sources.

The source access registry and task descriptors are declarations.  This
command validates those declarations, keeps semantic mismatches visible, and
never treats readiness as clinical scoring eligibility.  Source files are
opened only when an explicitly authorized source is selected with
``--verify-source`` and a matching ``--source-root`` is supplied.
"""
from __future__ import annotations

import argparse
import json
import sys
from collections import Counter
from pathlib import Path

from aic_source_access import authorize_source, validate_source_access_registry, verify_source_files
from aic_task_compatibility import build_task_compatibility_report


SCHEMA = "aic-evaluation-readiness-v1"


def _load_json(path: Path):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, UnicodeError, json.JSONDecodeError):
        return None


def _source_key(source_id: str, version: str) -> str:
    return f"{source_id}@{version}"


def _aggregate_reasons(rows: list[dict]) -> list[str]:
    counts = Counter()
    for row in rows:
        for reason in row.get("reasons", []):
            if isinstance(reason, str):
                counts[reason] += 1
    return sorted(counts)


def build_readiness_report(source_registry, task_inputs=None, *, verification_roots=None,
                           verify_sources=None) -> dict:
    """Return a deterministic, aggregate-only readiness report.

    ``verification_roots`` maps an internal ``sourceId@version`` key to a
    filesystem root.  Those values are used only for explicitly selected
    ``verify_sources`` and are never copied into the result.
    """
    verification_roots = verification_roots or {}
    verify_sources = set(verify_sources or ())
    validation = validate_source_access_registry(source_registry)
    declared = source_registry.get("sources", []) if isinstance(source_registry, dict) else []
    if not isinstance(declared, list):
        declared = []

    authorization_rows: list[dict] = []
    verification_rows: list[dict] = []
    access_status_counts = Counter()
    checksum_status_counts = Counter()
    for source in declared:
        if not isinstance(source, dict):
            continue
        access_status_counts[source.get("accessStatus", "INVALID")] += 1
        checksum = source.get("officialChecksum")
        checksum_status_counts[(checksum or {}).get("status", "INVALID")
                               if isinstance(checksum, dict) else "INVALID"] += 1
        source_id = source.get("sourceId")
        version = source.get("version")
        if not isinstance(source_id, str) or not isinstance(version, str):
            authorization_rows.append({"authorized": False, "reasons": ["INVALID_SOURCE_VERSION"]})
            continue
        authorization = authorize_source(source_registry, source_id, version)
        authorization_rows.append(authorization)
        key = _source_key(source_id, version)
        if key in verify_sources and key in verification_roots:
            verification_rows.append(verify_source_files(
                source_registry, source_id, version, verification_roots[key]))

    task_report = build_task_compatibility_report(task_inputs)
    authorized_count = sum(bool(row.get("authorized")) for row in authorization_rows)
    blocked_count = len(authorization_rows) - authorized_count
    verified_count = sum(bool(row.get("verified")) for row in verification_rows)
    failed_count = len(verification_rows) - verified_count
    source_ready = validation["valid"] and blocked_count == 0 and bool(authorization_rows)
    if verify_sources:
        source_ready = source_ready and failed_count == 0 and verified_count == len(verify_sources)
    task_ready = task_report["summary"]["status"] == "COMPATIBLE"
    status = "READY_FOR_LABEL_REVIEW" if source_ready and task_ready else "PREPARATION_BLOCKED"
    reason_codes = list(validation.get("reasons", []))
    reason_codes.extend(_aggregate_reasons(authorization_rows))
    reason_codes.extend(_aggregate_reasons(verification_rows))
    reason_codes.extend(task_report["summary"].get("reasonCodes", []))
    if blocked_count:
        reason_codes.append("SOURCE_ACCESS_BLOCKED")
    if verify_sources and failed_count:
        reason_codes.append("SOURCE_FILE_VERIFICATION_FAILED")
    if not task_ready:
        reason_codes.append("TASK_COMPATIBILITY_BLOCKED")
    reason_codes = sorted(set(reason_codes))
    return {
        "schema": SCHEMA,
        "status": status,
        "clinicalMetricsEligible": False,
        "containsRawPatientData": False,
        "containsRawModelResponses": False,
        "sourceAccess": {
            "registryValid": validation["valid"],
            "sourcesDeclared": len(declared),
            "accessStatusCounts": dict(sorted(access_status_counts.items())),
            "officialChecksumStatusCounts": dict(sorted(checksum_status_counts.items())),
            "authorizedSources": authorized_count,
            "blockedSources": blocked_count,
            "fileVerificationRequested": len(verify_sources),
            "filesVerifiedSources": verified_count,
            "fileVerificationFailedSources": failed_count,
        },
        "taskCompatibility": task_report,
        "reasonCodes": reason_codes,
        "limitations": [
            "declarations do not prove personal data access or clinical label validity",
            "publisher labels are not project double-review labels",
            "training overlap, frozen labels, real predictions and human review remain required",
        ],
    }


def _parse_verify_source(value: str) -> str:
    if not isinstance(value, str) or "@" not in value:
        raise ValueError("verify source must be sourceId@version")
    source_id, version = value.split("@", 1)
    if not source_id or not version:
        raise ValueError("verify source must be sourceId@version")
    return _source_key(source_id, version)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Build AIC readiness report")
    parser.add_argument("--source-access-registry", type=Path, required=True)
    parser.add_argument("--task-inputs", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--source-root", type=Path)
    parser.add_argument("--verify-source", action="append", default=[])
    args = parser.parse_args(argv)
    registry = _load_json(args.source_access_registry)
    task_inputs = _load_json(args.task_inputs)
    if registry is None or task_inputs is None:
        print(json.dumps({"schema": SCHEMA, "status": "PREPARATION_BLOCKED",
                          "reasonCodes": ["INPUT_JSON_INVALID"]}, ensure_ascii=False))
        return 2
    try:
        verify_keys = [_parse_verify_source(value) for value in args.verify_source]
    except ValueError:
        print(json.dumps({"schema": SCHEMA, "status": "PREPARATION_BLOCKED",
                          "reasonCodes": ["VERIFY_SOURCE_ARGUMENT_INVALID"]}, ensure_ascii=False))
        return 2
    roots = {key: args.source_root for key in verify_keys} if args.source_root else {}
    report = build_readiness_report(registry, task_inputs,
                                    verification_roots=roots, verify_sources=verify_keys)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"schema": SCHEMA, "status": report["status"],
                      "clinicalMetricsEligible": False}, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
