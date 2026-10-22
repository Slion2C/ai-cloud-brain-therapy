#!/usr/bin/env python3
"""Prepare private imaging history inventory and source-only blind pair tasks."""
from __future__ import annotations

import argparse
import random
import shutil
import subprocess
from collections import defaultdict
from pathlib import Path

from aic_p0.core import binding, digest, file_sha, load_run, now, read, write


def history(root, output):
    root = Path(root)
    files = sorted({*root.glob("*phase*/**/*.json"), *root.glob("**/training-report.json"), *root.glob("**/candidate-manifest.json")})
    reports, cohorts, models = [], [], []
    case_patients = {}
    for path in files:
        if path.name == "candidate-manifest.json":
            for row in read(path):
                case_patients[row["caseId"]] = (row.get("subjectId"), row.get("partition"))
    for path in files:
        data = read(path)
        if path.name == "candidate-manifest.json" and isinstance(data, list):
            subjects = sorted({r.get("subjectId") for r in data if r.get("subjectId")})
            cohorts.append({"artifactSha256": file_sha(path), "patients": subjects, "records": len(data),
                            "source": path.parent.name,
                            "authorizationStatus": "UNVERIFIED_UNTIL_SOURCE_RECEIPT_BOUND"})
        elif isinstance(data, dict):
            test_subjects = set()
            for name in ("newTestQueries", "outcomes"):
                for row in data.get(name, []):
                    subject, partition = case_patients.get(row.get("queryCaseId"), (None, None))
                    if name == "newTestQueries" or row.get("partition", partition) == "test":
                        subject = row.get("querySubjectId", subject)
                        if subject:
                            test_subjects.add(subject)
            reports.append({"artifact": str(path.relative_to(root)), "sha256": file_sha(path),
                            "schema": data.get("schema"), "manifestSha256": data.get("manifestSHA256"),
                            "trainPatients": data.get("trainPatients"), "partition": data.get("partition"),
                            "testSubjects": sorted(test_subjects), "inputSha256": data.get("inputSHA256", {}),
                            "historicalUse": "TRAINING" if path.name == "training-report.json" else "MODEL_SELECTION_OR_EVALUATION"})
            if path.name == "training-report.json":
                models.append({"id": path.parent.name, "stage": "encoder-training", "version": file_sha(path),
                               "evidenceSha256": file_sha(path), "trainingPatientIdentities": "UNRESOLVED"})
    for model in models:
        linked = [r for r in reports if Path(r["artifact"]).parts[0] == model["id"]]
        refs = {sha for r in linked for sha in (r["inputSha256"].values() if isinstance(r["inputSha256"], dict) else []) if isinstance(sha, str)}
        linked += [r for r in reports if r["sha256"] in refs]
        model["historicalTestPatients"] = sorted({s for r in linked for s in r["testSubjects"]})
    overlap = root.resolve().parents[2] / "artifacts" / "aic-evaluation" / "training-overlap-report.json"
    value = {"schema": "aic-p0-imaging-history-v1", "reports": reports, "cohorts": cohorts, "models": models,
             "overlapAudit": {"sha256": file_sha(overlap), "report": read(overlap)} if overlap.exists() else None,
             "status": "HISTORICAL_USE_RECORDED_NO_INDEPENDENCE_INFERRED"}
    write(output, value, immutable=True)
    return {"historyReports": len(reports), "cohorts": len(cohorts), "models": len(models)}


def prepare(manifest, history_path, run_root, output):
    output = Path(output)
    run, _ = load_run(run_root)
    records = read(manifest)
    if not records or not all("CC" in str(r.get("license", "")) and r.get("sourceDOI") for r in records):
        raise ValueError("IMAGING_SOURCE_AUTHORIZATION_UNVERIFIED")
    past = read(history_path)
    models = [{"id": "monai-luna16-fold0", "stage": "detector", "version": "9d6622fda0e52be0a4155fed2e0afb9c17bcd80b"},
              {"id": "rad-dino-pretrained", "stage": "encoder", "version": "UNKNOWN_TRAINING_MEMBERSHIP"},
              {"id": "structured-fusion", "stage": "fusion", "version": "HISTORICAL_SELECTION_REUSED"}, *past["models"]]
    by_patient = defaultdict(list)
    for record in records:
        by_patient[record["subjectId"]].append(record)
    patients = []
    for subject, lesions in sorted(by_patient.items()):
        first = sorted(lesions, key=lambda r: r["caseId"])[0]
        geometries = [read(r["geometryPath"]) for r in lesions]
        patients.append({"patientId": subject, "seriesId": geometries[0].get("seriesInstanceUID"),
                         "roiId": first.get("evidenceId"), "fileSha256": file_sha(first["previewPath"]),
                         "seriesIds": sorted({g["seriesInstanceUID"] for g in geometries if g.get("seriesInstanceUID")}),
                         "roiIds": [r["evidenceId"] for r in lesions if r.get("evidenceId")],
                         "fileSha256s": [file_sha(r["previewPath"]) for r in lesions],
                         "authorization": "VERIFIED" if "10.7937" in str(first.get("sourceDOI", "")) and "CC" in str(first.get("license", "")) else "UNKNOWN",
                         "identityComplete": all(g.get("patientId") == subject and g.get("seriesInstanceUID") for g in geometries),
                         "annotationStatus": "PENDING_PROJECT_HUMAN_REVIEW",
                         "modelHistory": {m["id"]: {"trainingMembership": "UNKNOWN", "historicalTestUse": True if subject in m.get("historicalTestPatients", []) else None,
                                                    "historyEvidenceSha256": digest(past)} for m in models}})
    # Additional local cohorts remain separate candidates with unresolved access/identity/history evidence.
    existing = set(by_patient)
    for cohort in past["cohorts"]:
        for subject in cohort["patients"]:
            if subject in existing:
                continue
            existing.add(subject)
            patients.append({"patientId": subject, "authorization": "UNKNOWN", "identityComplete": False,
                             "annotationStatus": "UNKNOWN", "modelHistory": {m["id"]: {
                                 "trainingMembership": "UNKNOWN", "historicalTestUse": None,
                                 "historyEvidenceSha256": cohort["artifactSha256"]} for m in models}})
    media = output / "media"
    media.mkdir(parents=True, exist_ok=True, mode=0o700)
    selected = []
    for subject, lesions in sorted(by_patient.items()):
        first = sorted(lesions, key=lambda r: r["caseId"])[0]
        if first.get("partition") != "test":
            continue
        paths = [first["previewPath"]]
        if first.get("images"):
            paths.append(first["images"][0]["contextPath"])
        previews = []
        for source in paths:
            sha = file_sha(source)
            target = media / (sha + ".png")
            if not target.exists():
                shutil.copyfile(source, target)
                target.chmod(0o600)
            previews.append({"path": "media/" + target.name, "sha256": sha})
        selected.append({"patient": subject, "previews": previews, "spacing": first.get("spacing"),
                         "box": first.get("box"), "caseId": first["caseId"]})
    combinations = [(a, b) for i, a in enumerate(selected) for b in selected[i + 1:]]
    random.Random(42).shuffle(combinations)
    tasks = []
    for left, right in combinations[:300]:
        pair_id = "pair-" + digest([42, left["caseId"], right["caseId"]])[:24]
        tasks.append({"caseId": pair_id, "split": "test", "input": {
            "previews": [{**p, "side": side} for side, row in (("left", left), ("right", right)) for p in row["previews"]],
            "geometry": [{"side": "left", "spacing": left["spacing"], "box": left["box"]},
                         {"side": "right", "spacing": right["spacing"], "box": right["box"]}],
            "scale": "0=dissimilar, 1=partly similar, 2=highly similar; morphology, density, margin and size",
            "clinicalUse": False}, "source": {"manifestSha256": file_sha(manifest),
            "license": "CC-BY-3.0; TCIA LIDC-IDRI attribution required", "technicalOnly": True}})
    write(output / "pair-key.json", {t["caseId"]: {"leftPatient": a["patient"], "rightPatient": b["patient"]}
                                    for t, (a, b) in zip(tasks, combinations)}, immutable=True)
    write(output / "review-tasks.json", {"binding": binding(run), "toolSha256": file_sha(Path(__file__)), "authorizationStatus": "VERIFIED",
          "tasks": tasks, "repeatSelection": {"count": min(30, len(tasks)),
          "privateCaseIds": [t["caseId"] for t in tasks[:30]], "releaseAfterActualSevenDays": True},
          "independentTest": False, "fullLibraryRecallEligible": False}, immutable=True)
    runtime = __import__("json").loads(subprocess.check_output(["docker", "inspect", "cloudbrain-lesion-tunnel"]))[0]
    gpu = {"status": runtime["State"]["Status"], "restartCount": runtime["RestartCount"],
           "modelFilesOnVm": len(list(Path("/data/lesion-models").glob("*"))), "checkedAt": now()}
    overlap = (past.get("overlapAudit") or {}).get("report", {})
    write(output / "inventory.json", {"schema": "aic-p0-imaging-inventory-v1", "binding": binding(run), "toolSha256": file_sha(Path(__file__)),
          "patients": patients, "models": models, "historicalEvidenceSha256": digest(past),
          "knownPublishedFoldOverlap": {"originalCohort": overlap.get("cohortSubjects"), "testOverlap": overlap.get("testOverlapSubjects"),
          "evidenceSha256": (past.get("overlapAudit") or {}).get("sha256"),
          "status": "KNOWN_OVERLAP_AGGREGATE_IN_EXISTING_AUDIT_NOT_RESOLVED_TO_THIS_INVENTORY"},
          "reviewPairsAvailable": len(tasks), "repeatPairsPlanned": min(30, len(tasks)),
          "gpu": gpu}, immutable=True)
    return {"candidatePatients": len(patients), "modelStages": len(models), "reviewPairs": len(tasks),
            "repeatPairsPlanned": min(30, len(tasks)), "independentTest": False}


def main():
    p = argparse.ArgumentParser(description=__doc__)
    sub = p.add_subparsers(dest="command", required=True)
    a = sub.add_parser("history")
    a.add_argument("--root", type=Path, required=True)
    a.add_argument("--output", type=Path, required=True)
    a = sub.add_parser("prepare")
    a.add_argument("--manifest", type=Path, required=True)
    a.add_argument("--history", type=Path, required=True)
    a.add_argument("--run-root", type=Path, required=True)
    a.add_argument("--output", type=Path, required=True)
    args = p.parse_args()
    result = history(args.root, args.output) if args.command == "history" else prepare(args.manifest, args.history, args.run_root, args.output)
    print(__import__("json").dumps(result))


if __name__ == "__main__":
    main()
