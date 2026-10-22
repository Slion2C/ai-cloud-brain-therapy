#!/usr/bin/env python3
"""Freeze aggregate handoff and a private VM archive after real execution."""
from __future__ import annotations

import argparse
import json
import os
import subprocess
import tarfile
from collections import Counter
from pathlib import Path

from aic_p0.core import binding, digest, file_sha, load_run, now, public_base, read, write
from aic_p0.workflow import package


def release(base, output, archive_name=None):
    base, output = Path(base).resolve(), Path(output).resolve()
    if not str(base).startswith("/data/aic-p0/") or not output.is_relative_to(base):
        raise ValueError("VM_PRIVATE_ROOT_REQUIRED")
    run, _ = load_run(base / "run")
    package(base / "run", output)
    if read(output / "report.json")["status"] != "ENGINEERING_RUN_COMPLETE_PENDING_CLINICAL_REVIEW":
        raise ValueError("ENGINEERING_RUN_INCOMPLETE")
    imaging = read(base / "imaging-audit.json")
    if any(imaging.get(k) != v for k, v in binding(run).items()):
        raise ValueError("IMAGING_AUDIT_BINDING_MISMATCH")
    write(output / "imaging-audit.json", imaging)
    if (base / "run" / "gate-replay" / "aggregate.json").exists():
        write(output / "gate-replay.json", read(base / "run" / "gate-replay" / "aggregate.json"))
    compat = read(base / "run" / "compatibility" / "receipt.json")
    write(output / "compatibility.json", {**public_base("aic-p0-compatibility-summary-v1", run), **compat})
    exported = read(base / "run" / "reviews" / "export.json")
    requirements = {"triage": "physician", "lab": "laboratory physician or physician",
                    "prescription": "pharmacist", "imaging": "radiologist"}
    domains = []
    for domain, role in requirements.items():
        tasks = next(p["tasks"] for p in exported["packs"] if p["domain"] == domain and p["role"] == "A")
        domains.append({"domain": domain, "role": role, "uniqueTasks": tasks,
                        "pendingFirstRoundAssignments": tasks * 2, "qualifiedReviewersRegistered": 0,
                        "independentRaterSlotsMissing": 2, "adjudicatorSlotsMissing": 1,
                        "repeatPairsPlanned": 30 if domain == "imaging" else 0})
    write(output / "discipline-handoff.json", {**public_base("aic-p0-discipline-handoff-v1", run),
          "domains": domains, "status": "AWAITING_REAL_PROFESSIONAL_REVIEW",
          "returnSteps": ["Register qualified humans and private credential evidence",
                          "Distribute only the assigned role directory and media",
                          "Return actual timestamps, answers, rationale and confirmation",
                          "Import returns, resolve C adjudication, wait seven days for repeats",
                          "Convert only resolved labels with verified independence evidence; rerun the clinical gate"],
          "blockingReasons": ["HUMAN_REVIEW_INCOMPLETE", "TRAINING_MEMBERSHIP_UNKNOWN",
                              "NO_QUALIFIED_INDEPENDENT_IMAGING_COHORT", "GPU_TUNNEL_UNAVAILABLE",
                              "OFFICIAL_COMPETITION_RULES_PENDING"]})
    isolation = read(base / "isolation.json")
    ai = json.loads(subprocess.check_output(["docker", "inspect", "cloudbrain-ai"]))[0]
    if ai["Image"] != isolation["productionImageSha256"] or not ai["State"]["Running"]:
        raise ValueError("PRODUCTION_RUNTIME_CHANGED_REQUIRES_REVIEW")
    prior = []
    for previous in sorted(base.parent.glob("aic-p0-20261017-v*")):
        if previous == base or not previous.is_dir():
            continue
        attempts = previous / "run" / "attempts"
        calls, unknown = 0, 0
        for request in attempts.glob("*.request.json"):
            transport = request.with_name(request.name.replace(".request.json", ".transport.json"))
            if transport.exists():
                calls += read(transport)["modelCallCount"]
            else:
                unknown += 1
        prior.append({"runId": previous.name, "reservedAttempts": len(list(attempts.glob("*.request.json"))),
                      "confirmedModelCalls": calls, "unknownTransportAttempts": unknown,
                      "status": "PRESERVED_PRELIMINARY_OR_INFRASTRUCTURE_RUN"})
    write(output / "release.json", {**public_base("aic-p0-engineering-release-v1", run), "createdAt": now(),
          "toolSha256": file_sha(Path(__file__)), "productionImageUnchanged": True,
          "databaseBackupSha256": isolation["databaseBackupSha256"], "preliminaryRuns": prior,
          "engineeringStatus": "REAL_RUN_COMPLETE_REVIEW_HANDOFF_READY",
          "clinicalStatus": "UNSCORABLE", "clinicalReleasePassed": False,
          "gpuAndIndependenceResolved": False, "publicDisclosure": "AGGREGATE_ONLY"})
    if archive_name and (Path(archive_name).name != archive_name or not archive_name.endswith(".tar.gz")):
        raise ValueError("ARCHIVE_NAME_INVALID")
    archive = base.parent / (archive_name or (run["runId"] + "-private.tar.gz"))
    if archive.exists():
        raise ValueError("PRIVATE_ARCHIVE_ALREADY_EXISTS")
    excluded = base.name + "/" + output.relative_to(base).as_posix()
    descriptor = os.open(archive, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(descriptor, "wb") as stream:
        with tarfile.open(fileobj=stream, mode="w:gz") as tar:
            tar.add(base, arcname=base.name,
                    filter=lambda info: None if info.name == excluded or info.name.startswith(excluded + "/") else info)
    write(output / "private-archive-receipt.json", {**public_base("aic-p0-private-archive-receipt-v1", run),
          "archiveSha256": file_sha(archive), "bytes": archive.stat().st_size, "location": "VM_PRIVATE_ONLY"})
    write(output / "SHA256.json", {p.name: file_sha(p) for p in sorted(output.glob("*.json")) if p.name != "SHA256.json"})
    return {"runId": run["runId"], "status": "ENGINEERING_ARCHIVED_CLINICAL_UNSCORABLE",
            "publicFiles": len(list(output.glob("*.json"))), "archiveSha256": file_sha(archive)}


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--base", required=True)
    p.add_argument("--output", required=True)
    p.add_argument("--archive-name")
    args = p.parse_args()
    print(json.dumps(release(args.base, args.output, args.archive_name)))
