#!/usr/bin/env python3
"""Independently verify aggregate P1 release privacy, pairing and byte checksums."""
import argparse
import json
import re
from pathlib import Path

from aic_p0.core import file_sha, read, within

ALLOWED = {"report.json", "versions.json", "infer-smoke.json", "gpu-probe.json",
           "production-verification.json", "private-archive-receipt.json", "README.md", "SHA256.json"}
FORBIDDEN_KEYS = {"subjectId", "patientId", "caseId", "queryId", "queryCaseId", "candidateCaseId",
                  "ranking", "rankings", "imageScores", "vector", "vectors", "prompt", "response",
                  "password", "apiKey", "token", "credential", "context", "excerpt", "previewPath"}


def privacy(data):
    if isinstance(data, dict):
        for key, value in data.items():
            if key in FORBIDDEN_KEYS:
                raise ValueError("PRIVATE_FIELD_IN_PUBLIC_RELEASE")
            privacy(value)
    elif isinstance(data, list):
        for value in data:
            privacy(value)
    elif isinstance(data, str):
        if re.search(r"LIDC-IDRI-|(?:[A-Z]:[\\/]|/data/|/root/|/home/)|-----BEGIN|Bearer\s+|data:image", data):
            raise ValueError("PRIVATE_CONTENT_IN_PUBLIC_RELEASE")


def verify(directory):
    directory = Path(directory)
    entries = {p.name for p in directory.iterdir()}
    if not entries <= ALLOWED or any(p.is_dir() or p.is_symlink() for p in directory.iterdir()):
        raise ValueError("UNEXPECTED_PUBLIC_ARTIFACT")
    files = read(directory / "SHA256.json")["files"]
    if set(files) != entries - {"SHA256.json"}:
        raise ValueError("PUBLIC_CHECKSUM_COVERAGE_MISMATCH")
    for name, sha in files.items():
        p = within(directory, name)
        if file_sha(p) != sha:
            raise ValueError("PUBLIC_CHECKSUM_MISMATCH")
        if p.suffix == ".json":
            privacy(read(p))
        elif re.search(r"LIDC-IDRI-|-----BEGIN|Bearer\s+", p.read_text(encoding="utf-8")):
            raise ValueError("PRIVATE_CONTENT_IN_PUBLIC_README")
    report, versions, smoke = (read(directory / name) for name in ("report.json", "versions.json", "infer-smoke.json"))
    for value in (report, versions, smoke):
        if (value["runId"] != report["runId"] or value["bindingSha256"] != report["bindingSha256"]
                or value["clinicalMetrics"] is not None or value["clinicalStatus"] != "UNSCORABLE"):
            raise ValueError("PUBLIC_RUN_OR_CLINICAL_STATUS_MISMATCH")
    if report["performance"]["newModelCalls"] != 0 or report["performance"]["newInferenceSeconds"] is not None:
        raise ValueError("CACHE_REPLAY_IS_NOT_NEW_INFERENCE")
    if report["validMethodRanking"] is not None or report["independentValidation"] or report["modelSelectionAllowed"]:
        raise ValueError("HISTORICAL_EVIDENCE_UPGRADED")
    grouped = {}
    for row in report["results"]:
        key = (row["scope"], row["method"])
        grouped.setdefault(key, []).append(row)
        if row["queryDenominator"] != row["replayedQueries"] + row["blockedQueries"]:
            raise ValueError("FAILURE_DENOMINATOR_LOST")
        if row["clinicalMetrics"] is not None or row["newModelCalls"] != 0:
            raise ValueError("UNREVIEWED_METRIC_OR_FALSE_MODEL_CALL")
        if row["method"] == "full_proxy" and (row["validControl"] or row["replayedQueries"]):
            raise ValueError("CIRCULAR_PROXY_IN_VALID_RANKING")
        if row["rankShiftPairedBootstrap"] and row["rankShiftPairedBootstrap"]["improvementProven"]:
            raise ValueError("RANK_CHANGE_IS_NOT_QUALITY_IMPROVEMENT")
    if len(grouped) != 2 * report["methodCount"]:
        raise ValueError("METHOD_SCOPE_MISSING")
    for rows in grouped.values():
        if {r["partition"] for r in rows} != {"development", "test"} or sum(r["queryDenominator"] for r in rows) != report["queryCount"]:
            raise ValueError("PAIRED_QUERY_DENOMINATOR_CHANGED")
    return {"status": "PASS", "runId": report["runId"], "publicFiles": len(files),
            "pairedMethods": report["methodCount"], "clinicalStatus": "UNSCORABLE"}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--directory", type=Path, default=Path("artifacts/aic-evaluation/p1-20261017"))
    print(json.dumps(verify(parser.parse_args().directory)))
