"""Bridge frozen real candidates to the existing adapter/statistics contracts."""
from __future__ import annotations

import subprocess
from pathlib import Path

from .core import DOMAINS, METHODS, binding, digest, file_sha, load_run, read, write
from .workflow import _candidate


def export(root, runner=None):
    from adapt_aic_predictions import adapt_predictions
    root = Path(root)
    run, cohort = load_run(root)
    cases, predictions, rows = [], [], {d: [] for d in DOMAINS}
    ablations = {m: [] for m in METHODS}
    for case in cohort["cases"]:
        cases.append({"caseId": case["caseId"], "subjectId": case["patientRef"], "domain": case["domain"],
                      "split": "test", "labelStatus": "PENDING", "expectedFields": {}})
        row = {"caseId": case["caseId"], "subjectId": case["patientRef"], "split": "test", "status": "PENDING"}
        frozen = _candidate(root, run, case)
        response = {}
        if frozen:
            payload = frozen["payload"]
            candidate = payload.get("candidate", {})
            if case["domain"] == "triage" and candidate.get("departmentName"):
                response["actualDepartment"] = candidate["departmentName"]
            # No abnormal->critical, riskLevel->unsafe or knowledge-coverage inference.
            row.update(response)
            row["modelCalled"] = payload["actualModelCalls"] > 0
            row["predictionStatus"] = "OK"
            for method in METHODS:
                ablations[method].append({**row, "blocked": payload["gates"][method]["gate"] != "READY_FOR_REVIEW",
                                          "modelCalled": False, "modelCallCount": 0,
                                          "candidateModelCallCount": payload["actualModelCalls"], "phase": "GATE_REPLAY"})
        else:
            row["predictionStatus"] = "NOT_RUN"
            for method in METHODS:
                ablations[method].append(dict(row))
        rows[case["domain"]].append(row)
        predictions.append({"caseId": case["caseId"], "predictionStatus": "SUCCEEDED" if frozen else "FAILED",
                            "modelCalled": row.get("modelCalled", False), "response": response})
    cohort_export = {"schema": "aic-frozen-cohort-v1", "frozenTestSetSha256": run["cohortSha256"], "cases": cases}
    product_export = {"schema": "aic-product-predictions-v1", "frozenTestSetSha256": run["cohortSha256"],
                      "predictionMode": "REAL_MODEL", "modelRevision": run["versions"]["model"], "rows": predictions}
    canonical, adapter_report = adapt_predictions(cohort_export, product_export)
    directory = root / "compatibility"
    write(directory / "cohort.json", cohort_export)
    write(directory / "product-predictions.json", product_export)
    write(directory / "canonical-predictions.json", canonical)
    write(directory / "adapter-report.json", adapter_report)
    statistical = {"schema": "aic-platform-evaluation-v3", "labelStatus": "PENDING",
                   "clinicalEvaluation": {"predictionMode": "REAL_MODEL", "reviewMode": "PENDING",
                      "dataAccessStatus": "VERIFIED", "modelRevision": run["versions"]["model"],
                      "frozenTestSetSha256": run["cohortSha256"]},
                   "runtime": {"executionMode": "REAL_MODEL", "demoOnly": False},
                   "annotationAudit": {"raterIds": [], "adjudicatorRequired": True, "adjudicationStatus": "PENDING"},
                   "splitAudit": {"patientDisjoint": False},
                   "trainingOverlap": {"status": "UNKNOWN", "overlapCount": None}, **rows,
                   "evidence": [], "imaging": [], "repeatAnnotations": [], "performance": [], "gateAblations": ablations}
    input_path, output_path = directory / "statistics-input.json", directory / "statistics-report.json"
    write(input_path, statistical)
    result = {**binding(run), "toolSha256": file_sha(Path(__file__)),
              "adapterStatus": adapter_report["status"], "adapterCounts": adapter_report["counts"],
              "adapterReasons": adapter_report["reasonCodes"], "statisticsStatus": "NOT_RUN",
              "clinicalStatus": "UNSCORABLE", "sourcePredictionRows": len(predictions),
              "reason": "Pending references are not invented to satisfy the clinical adapter contract"}
    if runner:
        argv = read(runner)
        if not isinstance(argv, list) or not all(isinstance(a, str) for a in argv):
            raise ValueError("STATISTICS_RUNNER_ARGV_REQUIRED")
        command = [a.replace("{input}", str(input_path)).replace("{output}", str(output_path)) for a in argv]
        subprocess.run(command, check=True, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL,
                       stderr=subprocess.DEVNULL, timeout=120)
        report = read(output_path)
        if report.get("validation", {}).get("clinicalLabelsReady") is not False:
            raise ValueError("PENDING_REFERENCES_MUST_NOT_SCORE")
        result.update(statisticsStatus="COMPLETED_UNSCORABLE", statisticsReportSha256=digest(report),
                      metricStatuses={k: v.get("status") for k, v in report.get("metrics", {}).items()})
    write(directory / "receipt.json", result)
    return result
