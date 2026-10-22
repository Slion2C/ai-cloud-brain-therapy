#!/usr/bin/env python3
"""Verify P2 aggregate boundaries, parent counts, fixed denominators and clinical blocking."""
import argparse
import json
import re
from pathlib import Path

from aic_p0.core import file_sha, read, within
from verify_aic_p1_public import privacy

ALLOWED = {"report.json", "handoff.json", "versions.json", "SHA256.json"}
BASE = {"runId", "bindingSha256", "clinicalStatus", "clinicalMetrics", "technicalOnly", "newModelCalls",
        "productionModified", "studentTrialConducted"}
TOP = {
    "report.json": BASE | {"schema", "engineeringStatus", "parentVerification", "stress", "evidenceIndex",
                            "methodBlockers", "blockers", "clinicalReleaseAllowed", "inferenceCostSavings", "limitations"},
    "handoff.json": BASE | {"schema", "domains", "repeatTasksPlanned", "minimumRepeatDays", "rankingPoolPairsRequired",
                             "fullGalleryReferencePairs", "completedRankingPairs", "reviewImportCommand",
                             "reviewPackagesCopiedOrReordered", "steps", "contributions"},
    "versions.json": BASE | {"schema", "p0Binding", "p1BindingSha256", "tools", "jarSha256", "runtimeImage", "parentManifestSha256"},
}


def boundary(document):
    privacy(document)
    if isinstance(document, dict):
        for k, v in document.items():
            if k.lower() in {"patientref", "locator", "input", "claims", "claimtext", "messages", "reviewerid", "tasks"}:
                raise ValueError("PRIVATE_FIELD_IN_P2_RELEASE")
            boundary(v)
    elif isinstance(document, list):
        for v in document:
            boundary(v)
    elif isinstance(document, str) and re.search(r"\b(?:sk-[A-Za-z0-9_-]{20,}|AKIA[0-9A-Z]{16})\b", document):
        raise ValueError("SECRET_IN_P2_RELEASE")


def verify(directory):
    directory = Path(directory)
    if {p.name for p in directory.iterdir()} != ALLOWED or any(not p.is_file() or p.is_symlink() for p in directory.iterdir()):
        raise ValueError("P2_PUBLIC_FILE_ALLOWLIST_MISMATCH")
    files = read(directory / "SHA256.json")["files"]
    if set(files) != ALLOWED - {"SHA256.json"}:
        raise ValueError("P2_PUBLIC_HASH_COVERAGE_MISMATCH")
    documents = {}
    for name, sha in files.items():
        if file_sha(within(directory, name)) != sha:
            raise ValueError("P2_PUBLIC_HASH_MISMATCH")
        d = read(directory / name)
        boundary(d)
        if set(d) != TOP[name]:
            raise ValueError("P2_PUBLIC_FIELD_ALLOWLIST_MISMATCH")
        if (d["clinicalStatus"] != "UNSCORABLE" or d["clinicalMetrics"] is not None
                or d["technicalOnly"] is not True or d["newModelCalls"] != 0
                or d["productionModified"] is not False or d["studentTrialConducted"] is not False):
            raise ValueError("P2_EVIDENCE_BOUNDARY_INVALID")
        documents[name] = d
    report, handoff, version = [documents[n] for n in ("report.json", "handoff.json", "versions.json")]
    for d in documents.values():
        if any(d[k] != report[k] for k in ("runId", "bindingSha256")):
            raise ValueError("P2_PUBLIC_BINDING_MISMATCH")
    if report["clinicalReleaseAllowed"] is not False or report["inferenceCostSavings"] is not None or not report["blockers"]:
        raise ValueError("P2_CLINICAL_OR_COST_CLAIM_INVALID")
    s = report["stress"]
    if any(s[k] != report[k] for k in BASE) or s["status"] != report["engineeringStatus"]:
        raise ValueError("P2_STRESS_BINDING_MISMATCH")
    safety, ranking = s["safety"], s["rankingChecks"]
    scenarios = safety["scenarios"]
    if (not safety["syntheticContractTests"] or safety["clinicalSafetyRate"] is not None
            or len({r["scenario"] for r in scenarios}) != len(scenarios)
            or safety["scenarioDenominator"] != len(scenarios)
            or safety["passed"] != sum(r["passed"] for r in scenarios)
            or safety["failed"] != sum(not r["passed"] for r in scenarios)):
        raise ValueError("P2_SYNTHETIC_DENOMINATOR_INVALID")
    evidence = {r["phase"]: r for r in report["evidenceIndex"]}
    if len(evidence) != 3 or set(evidence) != {"P0", "P1", "P2"}:
        raise ValueError("P2_PARENT_INDEX_INCOMPLETE")
    p0, p1 = evidence["P0"], evidence["P1"]
    if (p0["runId"] != version["p0Binding"]["runId"] or evidence["P2"]["runId"] != report["runId"]
            or p0["realModelCalls"] != p0["candidateCount"] or p1["realModelCalls"] != 0
            or any(r["clinicalMetrics"] is not None or r["clinicalStatus"] != "UNSCORABLE" for r in evidence.values())):
        raise ValueError("P2_PARENT_INDEX_INVALID")
    v = report["parentVerification"]
    if (v["realCandidatesVerified"] != p0["candidateCount"]
            or v["pairedGateDecisionsVerified"] != 4 * p0["candidateCount"] or not v["productionParityPassed"]):
        raise ValueError("P2_PRODUCTION_PARITY_INVALID")
    denominator = 2 * p1["queryCount"] * p1["methodCount"]
    if (ranking["recordDenominator"] != denominator or ranking["verifiedRecords"] != denominator
            or ranking["parentReplayedRecords"] + ranking["parentBlockedRecords"] != denominator
            or ranking["newModelCalls"] != 0 or ranking["newInferenceSeconds"] is not None):
        raise ValueError("P2_RANKING_DENOMINATOR_INVALID")
    for r in ranking["scenarios"]:
        if r["applicable"] + r["notApplicable"] != denominator or r["passed"] + r["failed"] != r["applicable"]:
            raise ValueError("P2_PERTURBATION_DENOMINATOR_INVALID")
    failed = safety["failed"] + sum(r["failed"] for r in ranking["scenarios"])
    if (s["status"] == "PASS") != (failed == 0):
        raise ValueError("P2_ENGINEERING_FAILURE_HIDDEN")
    rows = report["methodBlockers"]
    if (len(rows) != 2 * p1["methodCount"] or len({(r["method"], r["scope"]) for r in rows}) != len(rows)
            or any(r["queryDenominator"] != p1["queryCount"] for r in rows)
            or sum(r["blockedQueries"] for r in rows) != ranking["parentBlockedRecords"]):
        raise ValueError("P2_METHOD_DENOMINATOR_INVALID")
    if (handoff["completedRankingPairs"] != 0 or handoff["minimumRepeatDays"] < 7
            or handoff["reviewPackagesCopiedOrReordered"] is not False
            or any(r["assignments"] != 2 * r["uniqueTasks"] for r in handoff["domains"])):
        raise ValueError("P2_REVIEW_STATUS_INVALID")
    return {"status": "PASS", "runId": report["runId"], "engineeringStatus": s["status"],
            "clinicalStatus": "UNSCORABLE", "publicFiles": len(files)}


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--directory", type=Path, default=Path("artifacts/aic-evaluation/p2-20261017"))
    print(json.dumps(verify(p.parse_args().directory)))
