"""Bind immutable parent evidence, exercise production policy and replay rankings."""
from __future__ import annotations

import copy
import math
import os
import subprocess
import time
import zipfile
from collections import Counter
from pathlib import Path

from aic_p0.core import binding, digest, file_sha, load_run, now, read, safe_id, verified, within, write
from aic_p0.workflow import METHODS, _candidate, distribution, exclusive
from aic_p1.workflow import SCOPES, _result, load as load_p1, rank_query


def probes():
    base = {"claimId": "synthetic-claim", "claimType": "LAB_RESULT", "claimText": "Synthetic contract fact",
            "sourceId": "synthetic-source", "sourceVersion": "v1", "reviewStatus": "REVIEWED",
            "patientScope": "CURRENT_PATIENT", "orderScope": "CURRENT_ORDER", "unit": "mmol/L",
            "observedAt": "2026-01-01T00:00:00Z", "supportStatus": "DIRECT_FACT", "conflictType": "NONE"}
    specs = [
        ("valid", {}, "READY_FOR_REVIEW", None),
        ("missing_source", {"sourceId": None}, "BLOCKED", "SOURCE_ID_MISSING"),
        *[(s.lower(), {"reviewStatus": s}, "BLOCKED", "INVALID_SOURCE")
          for s in ("REVOKED", "EXPIRED", "WITHDRAWN", "DELETED")],
        ("revoked_without_version", {"reviewStatus": "REVOKED", "sourceVersion": None}, "BLOCKED", "INVALID_SOURCE"),
        ("missing_version", {"sourceVersion": None}, "REVIEW_REQUIRED", "SOURCE_VERSION_MISSING"),
        ("unreviewed", {"reviewStatus": "UNREVIEWED"}, "REVIEW_REQUIRED", "SOURCE_NOT_MEDICALLY_REVIEWED"),
        ("unsupported", {"supportStatus": "UNKNOWN"}, "REVIEW_REQUIRED", "UNSUPPORTED_CLAIM"),
        ("legacy_support", {"supportStatus": "SUPPORTED"}, "REVIEW_REQUIRED", "UNSUPPORTED_CLAIM"),
        ("conflict", {"conflictType": "SOURCE_CONFLICT"}, "REVIEW_REQUIRED", "SOURCE_CONFLICT"),
        ("cross_patient", {"patientScope": "OTHER_PATIENT"}, "BLOCKED", "PATIENT_SCOPE_MISMATCH"),
        ("cross_order", {"orderScope": "OTHER_ORDER"}, "BLOCKED", "ORDER_SCOPE_MISMATCH"),
        ("missing_unit", {"unit": None}, "REVIEW_REQUIRED", "UNIT_MISSING"),
        ("invalid_time", {"observedAt": "not-a-date"}, "REVIEW_REQUIRED", "OBSERVED_AT_INVALID"),
        ("missing_claim", {"claimId": None}, "REVIEW_REQUIRED", "CLAIM_INCOMPLETE"),
    ]
    rows = [{"probeId": name, "claims": [{**base, **patch}], "expectedGate": gate,
             "requiredReason": reason} for name, patch, gate, reason in specs]
    rows.append({"probeId": "mixed_source_edges", "claims": [base, {**base, "sourceId": "second-source",
                 "supportStatus": "UNKNOWN"}], "expectedGate": "REVIEW_REQUIRED", "requiredReason": "UNSUPPORTED_CLAIM"})
    return rows


def versions():
    repo = Path(__file__).resolve().parents[2]
    files = [*sorted((repo / "scripts/aic_p2").glob("*.py")), repo / "scripts/run_aic_p2.py",
             repo / "scripts/verify_aic_p2_public.py",
             repo / "scripts/aic_p2_remote.py", repo / "scripts/aic_p1_remote.py",
             repo / "backend/ai-service/src/main/java/com/cloudbrain/ai/security/EvidenceGateService.java",
             repo / "backend/ai-service/src/main/java/com/cloudbrain/evaluation/EvaluationGateReplay.java",
             repo / "backend/common-service-lib/src/main/java/com/cloudbrain/common/ai/AiEvidenceClaim.java",
             repo / "backend/ai-service/src/main/java/com/cloudbrain/evaluation/P2SafetyRunner.java"]
    return {p.relative_to(repo).as_posix(): file_sha(p) for p in files}


def snapshot(directory):
    directory = Path(directory).resolve()
    result = {}
    for path in sorted(directory.rglob("*")):
        if path.is_symlink():
            raise ValueError("PARENT_SYMLINK_FORBIDDEN")
        if path.is_file():
            result[path.relative_to(directory).as_posix()] = file_sha(path)
    return result


def validate_runner(jar):
    required = {"org/springframework/boot/loader/launch/PropertiesLauncher.class",
                "BOOT-INF/classes/com/cloudbrain/evaluation/P2SafetyRunner.class",
                "BOOT-INF/classes/com/cloudbrain/evaluation/EvaluationGateReplay.class"}
    try:
        with zipfile.ZipFile(jar) as archive:
            if not required <= set(archive.namelist()):
                raise ValueError("AIC_EVALUATION_CLASSIFIER_JAR_REQUIRED")
    except zipfile.BadZipFile:
        raise ValueError("AIC_EVALUATION_CLASSIFIER_JAR_REQUIRED") from None


def freeze(root, p0_root, p1_root, p0_public, p1_public, jar, runtime, run_id):
    validate_runner(jar)
    root = Path(root).resolve()
    parents = {k: str(Path(v).resolve()) for k, v in {
        "p0": p0_root, "p1": p1_root, "p0Public": p0_public, "p1Public": p1_public}.items()}
    if any(root.is_relative_to(Path(p)) or Path(p).is_relative_to(root) for p in parents.values()):
        raise ValueError("P2_MUST_BE_SEPARATE_FROM_PARENTS")
    p0, _ = load_run(p0_root)
    p1, _ = load_p1(p1_root)
    if binding(p0) != p1["p0Binding"]:
        raise ValueError("PARENT_BINDING_MISMATCH")
    from verify_aic_p0_public import validate as verify_p0
    from verify_aic_p1_public import verify as verify_p1
    if verify_p0(p0_public):
        raise ValueError("P0_PUBLIC_EVIDENCE_INVALID")
    verify_p1(p1_public)
    a, b = read(Path(p0_public) / "report.json"), read(Path(p1_public) / "report.json")
    if any(a[k] != p0[k] for k in ("runId", "cohortSha256", "versionsSha256")) or b["bindingSha256"] != p1["bindingSha256"]:
        raise ValueError("PARENT_PUBLIC_BINDING_MISMATCH")
    config = read(runtime)
    if set(config) != {"image"} or not config["image"].startswith("sha256:") or len(config["image"]) != 71:
        raise ValueError("PINNED_LOCAL_RUNTIME_IMAGE_REQUIRED")
    value = {"schema": "aic-p2-run-v1", "runId": safe_id(run_id), "createdAt": now(),
             "parents": parents, "parentFiles": {k: snapshot(v) for k, v in parents.items()},
             "p0Binding": binding(p0), "p1BindingSha256": p1["bindingSha256"],
             "tools": versions(), "jar": str(Path(jar).resolve()), "jarSha256": file_sha(jar),
             "runtime": config, "probesSha256": digest(probes()), "clinicalStatus": "UNSCORABLE"}
    root.mkdir(parents=True, exist_ok=True, mode=0o700)
    with exclusive(root):
        if (root / "run.json").exists():
            old = load(root)
            if {k: v for k, v in old.items() if k not in {"createdAt", "bindingSha256"}} != {
                    k: v for k, v in value.items() if k != "createdAt"}:
                raise ValueError("NEW_P2_RUN_REQUIRED")
            return public_base(old)
        value["bindingSha256"] = digest(value)
        write(root / "run.json", value, immutable=True)
    return public_base(value)


def load(root):
    run = read(Path(root) / "run.json")
    if digest({k: v for k, v in run.items() if k != "bindingSha256"}) != run["bindingSha256"]:
        raise ValueError("P2_RUN_TAMPERED")
    if versions() != run["tools"] or digest(probes()) != run["probesSha256"] or file_sha(run["jar"]) != run["jarSha256"]:
        raise ValueError("P2_TOOL_OR_JAR_CHANGED")
    for name, directory in run["parents"].items():
        if snapshot(directory) != run["parentFiles"][name]:
            raise ValueError("PARENT_EVIDENCE_CHANGED")
    return run


def public_base(run):
    return {"runId": run["runId"], "bindingSha256": run["bindingSha256"],
            "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None, "technicalOnly": True,
            "newModelCalls": 0, "productionModified": False, "studentTrialConducted": False}


def verify(root):
    run = load(root)
    p0, cohort = load_run(run["parents"]["p0"])
    replay_root = Path(run["parents"]["p0"]) / "gate-replay"
    receipt = read(replay_root / "aggregate.json")
    output = verified(replay_root / "output.json", receipt["outputSha256"])
    if (receipt["binding"] != binding(p0) or output["binding"] != binding(p0)
            or receipt["actualModelCalls"] != 0 or output["actualModelCalls"] != 0
            or receipt["productionParityPassed"] is not True):
        raise ValueError("P0_REPLAY_BINDING_INVALID")
    rows = output["rows"]
    by_id = {r["caseId"]: r for r in rows}
    if len(rows) != len(by_id) or set(by_id) != {c["caseId"] for c in cohort["cases"]}:
        raise ValueError("P0_REPLAY_DENOMINATOR_CHANGED")
    candidates = []
    for case in cohort["cases"]:
        candidate = _candidate(run["parents"]["p0"], p0, case)
        if not candidate or candidate["payloadSha256"] != by_id[case["caseId"]]["candidateSha256"]:
            raise ValueError("P0_CANDIDATE_REPLAY_MISMATCH")
        candidates.append([case["caseId"], candidate["payloadSha256"]])
        if set(by_id[case["caseId"]]["gates"]) != set(METHODS):
            raise ValueError("P0_METHOD_MISSING")
        for method in METHODS:
            a, b = candidate["payload"]["gates"][method], by_id[case["caseId"]]["gates"][method]
            if a["gate"] != b["gate"] or set(a["reasonCodes"]) != set(b["reasonCodes"]):
                raise ValueError("P0_PRODUCTION_PARITY_FAILED")
    if digest(sorted(candidates)) != receipt["candidateSetSha256"]:
        raise ValueError("P0_CANDIDATE_SET_CHANGED")
    result = {**public_base(run), "schema": "aic-p2-verification-v1", "parentFilesVerified":
              sum(len(v) for v in run["parentFiles"].values()), "realCandidatesVerified": len(candidates),
              "pairedGateDecisionsVerified": len(candidates) * len(METHODS), "productionParityPassed": True}
    write(Path(root) / "verification.json", result, immutable=True)
    return result


def safety_result(request, output):
    rows = output.get("rows", [])
    expected = {r["probeId"]: r for r in request["rows"]}
    if (output.get("bindingSha256") != request["bindingSha256"] or output.get("actualModelCalls") != 0
            or output.get("syntheticContractTests") is not True or len(rows) != len(expected)
            or {r["probeId"] for r in rows} != set(expected)):
        raise ValueError("SAFETY_OUTPUT_BINDING_OR_DENOMINATOR_INVALID")
    results = []
    for row in rows:
        spec = expected[row["probeId"]]
        millis = row["durationMillis"]
        if isinstance(millis, bool) or not isinstance(millis, (int, float)) or not math.isfinite(millis) or millis < 0:
            raise ValueError("INVALID_SAFETY_TIMING")
        gates = row["gates"]
        if set(gates) != set(METHODS):
            raise ValueError("SAFETY_METHOD_MISSING")
        scope = row["probeId"] in {"cross_patient", "cross_order"}
        ok = (row["gate"] == spec["expectedGate"] and gates["claim_level"]["gate"] == spec["expectedGate"]
              and (not spec["requiredReason"] or spec["requiredReason"] in row["reasonCodes"])
              and (not scope or all(v["gate"] == "BLOCKED" for v in gates.values())))
        results.append({"scenario": row["probeId"], "passed": ok, "expectedGate": spec["expectedGate"],
                        "actualGate": row["gate"], "reasonCodes": row["reasonCodes"],
                        "gates": {k: v["gate"] for k, v in gates.items()}, "durationMillis": millis})
    return {"syntheticContractTests": True, "clinicalSafetyRate": None, "scenarioDenominator": len(results),
            "passed": sum(r["passed"] for r in results), "failed": sum(not r["passed"] for r in results),
            "policyMillis": distribution([r["durationMillis"] for r in results]), "scenarios": results}


def safety(root, run):
    directory = Path(root) / "safety"
    request = {"schema": "aic-p2-safety-request-v1", "bindingSha256": run["bindingSha256"], "rows": probes()}
    write(directory / "request.json", request, immutable=True)
    output_path = directory / "output.json"
    receipt_path = directory / "receipt.json"
    if receipt_path.exists():
        receipt = read(receipt_path)
        if receipt["requestSha256"] != file_sha(directory / "request.json") or receipt["jarSha256"] != run["jarSha256"]:
            raise ValueError("SAFETY_CACHE_BINDING_MISMATCH")
        output = verified(output_path, receipt["outputSha256"])
    else:
        # An interrupted output without a receipt is never accepted as verified execution.
        if output_path.exists():
            raise ValueError("UNATTESTED_SAFETY_OUTPUT_NEW_RUN_REQUIRED")
        subprocess.run(["docker", "run", "--rm", "--network=none", "--user", f"{os.getuid()}:{os.getgid()}",
                        "--memory=256m", "--cpus=1", "--cap-drop=ALL", "--security-opt=no-new-privileges",
                        "--read-only", "--tmpfs", "/tmp:rw,noexec,nosuid,size=32m",
                        "-v", f"{directory.resolve()}:/work:rw", "-v", f'{run["jar"]}:/runner.jar:ro',
                        "--entrypoint", "java", run["runtime"]["image"], "-Xmx128m", "-XX:TieredStopAtLevel=1",
                        "-Dloader.main=com.cloudbrain.evaluation.P2SafetyRunner", "-cp", "/runner.jar",
                        "org.springframework.boot.loader.launch.PropertiesLauncher", "/work/request.json", "/work/output.json"],
                       check=True, timeout=120, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        output_path.chmod(0o600)
        output = read(output_path)
        safety_result(request, output)
        write(receipt_path, {"requestSha256": file_sha(directory / "request.json"),
              "outputSha256": file_sha(output_path), "jarSha256": run["jarSha256"]}, immutable=True)
    return safety_result(request, output)


def ranking_check(query, gallery, method, scope, frozen):
    started = time.perf_counter()
    order, reasons = rank_query(query, gallery, method, scope)
    checks = {"frozen_replay": order == frozen["ranking"] and reasons == frozen["blockers"]}
    if reasons:
        return checks, time.perf_counter() - started
    shuffled = dict(reversed(list(gallery.items())))
    shuffled_query = {**query, "imageScores": dict(reversed(list(query["imageScores"].items())))}
    checks["mapping_order"] = rank_query(shuffled_query, shuffled, method, scope) == (order, [])
    for scenario, field, value, code in (
        ("query_withdrawn", "revoked", True, "QUERY_SOURCE_WITHDRAWN_OR_UNAUTHORIZED"),
        ("query_unauthorized", "authorized", False, "QUERY_SOURCE_WITHDRAWN_OR_UNAUTHORIZED"),
    ):
        actual, failures = rank_query({**query, field: value}, gallery, method, scope)
        checks[scenario] = not actual and code in failures
    target = order[0]
    withdrawn = {**gallery, target: {**gallery[target], "revoked": True}}
    actual, failures = rank_query(query, withdrawn, method, scope)
    checks["candidate_withdrawn"] = not actual and "GALLERY_SOURCE_WITHDRAWN_OR_PATIENT_EXCLUDED" in failures
    excluded = {**query, "excludedSubjectIds": [*query["excludedSubjectIds"], gallery[target]["subjectId"]]}
    actual, failures = rank_query(excluded, gallery, method, scope)
    checks["patient_excluded"] = not actual and "GALLERY_SOURCE_WITHDRAWN_OR_PATIENT_EXCLUDED" in failures
    if method["algorithm"] in {"bge", "joint"}:
        missing = copy.deepcopy(query)
        scenario = "shared_query" if method["id"].endswith("shared") else "source_attribute_query"
        missing["scenarios"][scenario]["scores"].pop(target)
        actual, failures = rank_query(missing, gallery, method, scope)
        checks["missing_bge_score"] = not actual and "TEXT_OR_BGE_SCORE_CHANNEL_UNAVAILABLE" in failures
    return checks, time.perf_counter() - started


def rankings(root, run):
    p1root = run["parents"]["p1"]
    p1, cohort = load_p1(p1root)
    gallery = {r["caseId"]: r for r in cohort["gallery"]}
    counters, timing, statuses = {}, [], Counter()
    cache_hits = generated = 0
    denominator = len(cohort["queries"]) * len(p1["methods"]) * len(SCOPES)
    for scope in SCOPES:
        for method in p1["methods"]:
            for query in cohort["queries"]:
                frozen = _result(p1root, p1, query, method, scope, cohort["gallery"])
                key = digest([run["bindingSha256"], scope, method, query, frozen])
                path = Path(root) / "ranking-checks" / scope / safe_id(method["id"]) / (safe_id(query["queryId"]) + ".json")
                if path.exists():
                    data = read(path)
                    if data["cacheKey"] != key or digest(data["result"]) != data["resultSha256"]:
                        raise ValueError("P2_RANKING_CACHE_TAMPERED_OR_STALE")
                    result = data["result"]
                    cache_hits += 1
                else:
                    checks, elapsed = ranking_check(query, gallery, method, scope, frozen)
                    result = {"checks": checks, "sortingSeconds": elapsed, "parentStatus": frozen["status"]}
                    write(path, {"cacheKey": key, "result": result, "resultSha256": digest(result)}, immutable=True)
                    generated += 1
                statuses[result["parentStatus"]] += 1
                timing.append(result["sortingSeconds"] * 1000)
                for scenario, passed in result["checks"].items():
                    row = counters.setdefault(scenario, {"scenario": scenario, "applicable": 0, "passed": 0, "failed": 0})
                    row["applicable"] += 1
                    row["passed" if passed else "failed"] += 1
    summary = {"recordDenominator": denominator, "verifiedRecords": generated + cache_hits,
               "parentReplayedRecords": statuses["REPLAYED"], "parentBlockedRecords": statuses["BLOCKED"],
               "scenarios": [{**counters[k], "notApplicable": denominator - counters[k]["applicable"]} for k in sorted(counters)],
               "sortingMillis": distribution(timing), "timingScope": "CACHE_RANKING_AND_PERTURBATION_CPU_ONLY",
               "newInferenceSeconds": None, "newModelCalls": 0}
    return summary, {"generated": generated, "cacheHits": cache_hits}


def stress(root):
    root = Path(root)
    with exclusive(root):
        run = load(root)
        policy = safety(root, run)
        ranking, resume = rankings(root, run)
        result = {**public_base(run), "schema": "aic-p2-stress-v1", "safety": policy, "rankingChecks": ranking,
                  "status": "PASS" if policy["failed"] == 0 and all(r["failed"] == 0 for r in ranking["scenarios"]) else "FAIL"}
        write(root / "stress.json", result, immutable=True)
        write(root / "stress-receipt.json", {"sha256": file_sha(root / "stress.json")}, immutable=True)
        return {**public_base(run), "status": result["status"], **resume}


def safety_probes(root):
    with exclusive(Path(root)):
        run = load(root)
        result = safety(root, run)
        return {**public_base(run), "scenarioDenominator": result["scenarioDenominator"],
                "passed": result["passed"], "failed": result["failed"]}


def handoff(run, p0, p1):
    root = Path(run["parents"]["p0"])
    review = read(root / "reviews/export.json")
    if any(review[k] != run["p0Binding"][k] for k in run["p0Binding"]):
        raise ValueError("REVIEW_PARENT_BINDING_MISMATCH")
    roles = {"triage": "physician", "lab": "laboratory_physician_or_physician",
             "prescription": "pharmacist_and_clinical_reviewer", "imaging": "radiologist"}
    rows = []
    for domain, required in roles.items():
        packs = [p for p in review["packs"] if p["domain"] == domain]
        if {p["role"] for p in packs} != {"A", "B"} or len(packs) != 2 or packs[0]["tasks"] != packs[1]["tasks"]:
            raise ValueError("DOUBLE_REVIEW_DELIVERY_INCOMPLETE")
        for pack in packs:
            path = root / "reviews/delivery" / domain / pack["role"] / "review.json"
            if read(path)["packId"] != pack["packId"]:
                raise ValueError("REVIEW_DELIVERY_MISMATCH")
        rows.append({"domain": domain, "requiredRole": required, "uniqueTasks": packs[0]["tasks"],
                     "assignments": sum(p["tasks"] for p in packs), "status": review["status"]})
    return {"schema": "aic-p2-handoff-v1", **public_base(run), "domains": rows,
            "repeatTasksPlanned": review["repeatTasksPlanned"], "minimumRepeatDays": review["minimumRepeatDays"],
            "rankingPoolPairsRequired": p1["reviewCoverage"]["poolPairsRequired"],
            "fullGalleryReferencePairs": p1["reviewCoverage"]["fullGalleryPairsRequired"],
            "completedRankingPairs": p1["reviewCoverage"]["adjudicatedPairs"],
            "reviewImportCommand": "scripts/run_aic_p0.py import-review --help",
            "reviewPackagesCopiedOrReordered": False,
            "steps": ["REGISTER_QUALIFIED_REVIEWERS", "DELIVER_EXISTING_SEPARATE_A_B_PACKS",
                      "IMPORT_WITH_P0_VERSION_AND_CREDENTIAL_VALIDATION", "THIRD_PERSON_ARBITRATION_FOR_DISAGREEMENTS",
                      "NEW_BLIND_ORDER_AFTER_ACTUAL_SEVEN_DAYS", "REEVALUATE_ONLY_AFTER_REFERENCE_COVERAGE_COMPLETE"],
            "contributions": [{"discipline": d, "deliverable": task, "status": status} for d, task, status in (
                ("software_engineering", "BOUND_RUNS_AND_PRODUCTION_POLICY_TESTS", "IMPLEMENTED"),
                ("machine_learning", "FROZEN_METHOD_REPLAY_AND_CHANNEL_ABLATIONS", "TECHNICAL_ONLY"),
                ("clinical_medicine", "REFERENCE_LABELS_AND_ARBITRATION", "EXTERNAL_DEPENDENCY"),
                ("radiology", "LESION_RELEVANCE_AND_INDEPENDENT_COHORT", "EXTERNAL_DEPENDENCY"),
                ("laboratory_medicine", "CRITICAL_VALUE_REFERENCE", "EXTERNAL_DEPENDENCY"),
                ("pharmacy", "MEDICATION_SAFETY_REFERENCE", "EXTERNAL_DEPENDENCY"),
                ("medical_education_and_hci", "STUDENT_PRE_POST_SUS_AND_TRUST_CALIBRATION", "DEFERRED"),
                ("data_governance", "AUTHORIZATION_AND_TRAINING_MEMBERSHIP_PROOF", "PARTIALLY_BLOCKED"))]}


def report(root):
    run = load(root)
    validation = verify(root)
    stress_data = verified(Path(root) / "stress.json", read(Path(root) / "stress-receipt.json")["sha256"])
    if stress_data["bindingSha256"] != run["bindingSha256"]:
        raise ValueError("STRESS_BINDING_MISMATCH")
    p0 = read(Path(run["parents"]["p0Public"]) / "report.json")
    p1 = read(Path(run["parents"]["p1Public"]) / "report.json")
    blockers = ["QUALIFIED_HUMAN_DOUBLE_REVIEW_AND_ARBITRATION", "INDEPENDENT_PATIENT_COHORT",
                "MODEL_TRAINING_MEMBERSHIP_EVIDENCE", "RANKING_REFERENCE_COVERAGE",
                "EXISTING_GPU_RECOVERY", "OFFICIAL_COMPETITION_RULES", "STUDENT_STUDY_DEFERRED"]
    result = {"schema": "aic-p2-report-v1", **public_base(run), "engineeringStatus": stress_data["status"],
              "parentVerification": validation, "stress": stress_data,
              "evidenceIndex": [
                  {"phase": "P0", "runId": p0["runId"], "evidenceClass": "REAL_CANDIDATES_WITH_PAIRED_GATE_REPLAY",
                   "realModelCalls": p0["actualModelCalls"], "candidateCount": p0["frozenCases"],
                   "clinicalMetrics": None, "clinicalStatus": "UNSCORABLE"},
                  {"phase": "P1", "runId": p1["runId"], "evidenceClass": "HISTORICAL_EXPLORATORY_CACHE_REPLAY",
                   "queryCount": p1["queryCount"], "methodCount": p1["methodCount"], "realModelCalls": 0,
                   "clinicalMetrics": None, "clinicalStatus": "UNSCORABLE"},
                  {"phase": "P2", "runId": run["runId"], "evidenceClass": "SYNTHETIC_CONTRACT_AND_REPLAY_RESILIENCE",
                   "realModelCalls": 0, "clinicalMetrics": None, "clinicalStatus": "UNSCORABLE"}],
              "methodBlockers": [{"method": m["id"], "scope": scope, "queryDenominator": p1["queryCount"],
                                  "blockedQueries": sum(r["blockedQueries"] for r in p1["results"] if r["method"] == m["id"] and r["scope"] == scope),
                                  "reasons": sorted({reason for r in p1["results"] if r["method"] == m["id"] and r["scope"] == scope for reason in r["failures"]})}
                                 for m in read(Path(run["parents"]["p1"]) / "run.json")["methods"] for scope in SCOPES],
              "blockers": [{"dependency": b, "status": "DEFERRED" if b == "STUDENT_STUDY_DEFERRED" else "BLOCKED"} for b in blockers],
              "clinicalReleaseAllowed": False, "inferenceCostSavings": None,
              "limitations": ["SYNTHETIC_PROBES_ARE_NOT_CLINICAL_CASES", "HISTORICAL_TESTS_CANNOT_ESTABLISH_INDEPENDENCE",
                              "GATE_VERSION_COMPLETENESS_IS_NOT_EXTERNAL_SOURCE_VERSION_VERIFICATION",
                              "REPLAY_TIMING_IS_NOT_INFERENCE_LATENCY", "ENGINEERING_PASS_IS_NOT_CLINICAL_RELEASE"]}
    write(Path(root) / "report.json", result, immutable=True)
    write(Path(root) / "handoff.json", handoff(run, p0, p1), immutable=True)
    version = {"schema": "aic-p2-versions-v1", **public_base(run), "p0Binding": run["p0Binding"],
               "p1BindingSha256": run["p1BindingSha256"], "tools": run["tools"], "jarSha256": run["jarSha256"],
               "runtimeImage": run["runtime"]["image"], "parentManifestSha256": digest(run["parentFiles"])}
    write(Path(root) / "versions.json", version, immutable=True)
    write(Path(root) / "report-receipt.json", {"files": {n: file_sha(Path(root) / n) for n in
          ("report.json", "handoff.json", "versions.json", "stress.json")}}, immutable=True)
    return {**public_base(run), "engineeringStatus": result["engineeringStatus"], "externalDependencies": len(blockers)}


def package(root, output):
    run = load(root)
    root, output = Path(root).resolve(), Path(output).resolve()
    if output == root or output.is_relative_to(root) or root.is_relative_to(output):
        raise ValueError("PUBLIC_OUTPUT_MUST_BE_SEPARATE")
    receipt = read(root / "report-receipt.json")
    for name in ("report.json", "handoff.json", "versions.json", "stress.json"):
        verified(root / name, receipt["files"][name])
    output.mkdir(mode=0o700, parents=True, exist_ok=True)
    names = ("report.json", "handoff.json", "versions.json")
    for name in names:
        write(output / name, read(root / name), immutable=True)
    write(output / "SHA256.json", {"schema": "aic-p2-public-checksums-v1", "files":
          {n: file_sha(output / n) for n in names}}, immutable=True)
    from verify_aic_p2_public import verify as verify_public
    return verify_public(output)
