#!/usr/bin/env python3
"""Retrospective, aggregate-only input audit; never dispatches inference."""
from __future__ import annotations

import argparse
import json
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
from aic_p0.core import digest, file_sha, now, read, within, write


def audit(root: Path, adapter: Path, manifest: Path) -> dict:
    root, adapter, manifest = Path(root), Path(adapter), Path(manifest)
    run, cohort = read(root / "run.json"), read(root / "cohort.json")
    if digest({k: v for k, v in run.items() if k != "bindingSha256"}) != run["bindingSha256"]:
        raise ValueError("RUN_TAMPERED")
    if (digest(cohort) != run["cohortSha256"]
            or digest(cohort["gallery"]) != run["gallerySha256"]
            or digest([{"queryId": q["queryId"], "pool": q["pool"]}
                       for q in cohort["queries"]]) != run["candidatePoolSha256"]):
        raise ValueError("COHORT_OR_POOL_TAMPERED")
    config, sources = read(adapter), read(manifest)
    if config["bindingSha256"] != run["bindingSha256"]:
        raise ValueError("GPU_ADAPTER_BINDING_MISMATCH")
    by_id = {row["caseId"]: row for row in sources}
    if len(by_id) != len(sources):
        raise ValueError("DUPLICATE_SOURCE_CASE")
    rows = cohort["queries"] + cohort["gallery"]
    known = {row["caseId"]: row for row in rows}
    source_matches = sum(row["caseId"] in by_id and digest(by_id[row["caseId"]]) == row["sourceSha256"]
                         for row in rows)
    checks = []
    for roi in config["rois"]:
        source = by_id[roi["caseId"]]
        binding = known[roi["caseId"]]
        input_path = within(adapter.parent, roi["input"])
        payload = read(input_path)
        images = []
        for image in payload["images"]:
            for scale in ("tight", "context"):
                path = within(adapter.parent, image[scale])
                matches = [record[scale + "SHA256"] for record in source["images"]
                           if Path(record[scale + "Path"]).name == path.name]
                images.append(len(matches) == 1 and file_sha(path) == matches[0])
        checks.append({
            "sourceMatchesCohort": digest(source) == roi["sourceSha256"] == binding["sourceSha256"],
            "patientAndPartitionMatch": all(source.get(k) == binding.get(k)
                                             for k in ("subjectId", "partition", "evidenceId")),
            "authorizedNonRevoked": binding["authorized"] is True and binding["revoked"] is False
                                    and source.get("revoked", False) is False,
            "preprocessingMatches": source["pipeline"] == payload["preprocessing"] == run["versions"]["preprocessing"],
            "inputHashMatches": file_sha(input_path) == roi["inputSha256"],
            "imageFiles": len(images), "matchingImageHashes": sum(images),
            "selectedSlices": len(payload["images"]), "frozenSlices": len(source["images"]),
            "fullRepresentativeSetUsed": len(payload["images"]) == len(source["images"])
                                        and all(images),
        })
    smoke = read(root / "infer-smoke.json")
    outputs = [read(p) for p in sorted((root / "smoke-output").glob("*.json"))]
    # Legacy adapter hard-coded these fields; its output cannot attest the service's device.
    blockers = ["CUDA_DEVICE_NOT_ATTESTED_BY_SERVICE", "AZURE_GATEWAY_TUNNEL_INFERENCE_NOT_EXERCISED",
                "FRESH_BOUND_AUTHENTICATED_PROBE_REQUIRED"]
    if source_matches != len(rows):
        blockers.append("COHORT_SOURCE_MISMATCH")
    if not all(c["fullRepresentativeSetUsed"] for c in checks):
        blockers.append("FROZEN_REPRESENTATIVE_SLICES_INCOMPLETE")
    if not all(all(c[k] for k in ("sourceMatchesCohort", "patientAndPartitionMatch", "authorizedNonRevoked",
                                  "preprocessingMatches", "inputHashMatches"))
               and c["matchingImageHashes"] == c["imageFiles"] for c in checks):
        blockers.append("ROI_INPUT_AUDIT_FAILED")
    return {
        "schema": "aic-p1-smoke-retrospective-audit-v1", "createdAt": now(),
        "runId": run["runId"], "bindingSha256": run["bindingSha256"],
        "parentRunId": run["parentRunId"], "parentBindingSha256": run["parentBindingSha256"],
        "cohortSha256": run["cohortSha256"], "gallerySha256": run["gallerySha256"],
        "candidatePoolSha256": run["candidatePoolSha256"], "sourceManifestSha256": file_sha(manifest),
        "queryCount": len(cohort["queries"]), "galleryCount": len(cohort["gallery"]),
        "cohortRows": len(rows), "matchingSourceRows": source_matches, "roiInputChecks": checks,
        "adapterSha256": file_sha(within(adapter.parent, config["executable"])),
        "smokeReceiptSha256": file_sha(root / "infer-smoke.json"),
        "recordedSmokeStatus": smoke["status"], "dispatchAttempts": smoke["dispatchAttempts"],
        "recordedRoiEncodeRequests": smoke["newModelCalls"], "privateOutputFiles": len(outputs),
        "returnedVectorDimensions": [len(output.get("vector", [])) for output in outputs],
        "scope": "AUTODL_LOOPBACK_SINGLE_SLICE_ENCODING", "cudaExecutionVerified": False,
        "gatewayTunnelInferenceVerified": False, "acceptanceStatus": "BLOCKED",
        "blockers": blockers, "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None,
        "auditToolSha256": file_sha(Path(__file__)),
    }


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, required=True)
    parser.add_argument("--adapter", type=Path, required=True)
    parser.add_argument("--source-manifest", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if args.output.exists():
        raise ValueError("AUDIT_RECEIPT_ALREADY_EXISTS")
    report = audit(args.root, args.adapter, args.source_manifest)
    write(args.output, report, immutable=True)
    print(json.dumps({k: report[k] for k in ("runId", "cohortRows", "matchingSourceRows",
                                           "dispatchAttempts", "acceptanceStatus", "blockers")}))


if __name__ == "__main__":
    main()
