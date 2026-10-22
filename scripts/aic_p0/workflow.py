"""Private frozen experiments, bounded generation, and aggregate-only release."""
from __future__ import annotations

import concurrent.futures
import contextlib
import os
import math
import signal
import subprocess
import threading
from collections import Counter
from pathlib import Path

from .core import (DOMAINS, METHODS, TARGETS, binding, digest, file_sha, load_run,
                   now, public_base, read, safe_id, verified, within, write)

INPUT_FIELDS = {
    "triage": {"chiefComplaint"},
    "lab": {"itemId", "itemName", "value", "unit", "flag", "refRangeLower", "refRangeUpper"},
    "prescription": {"medications", "gender", "anchorAge", "allergies"},
}


def build_info(output):
    repo = Path(__file__).resolve().parents[2]
    files = [repo / "scripts" / "run_aic_p0.py", repo / "scripts" / "aic_p0_vm.py",
             *sorted((repo / "scripts" / "aic_p0").glob("*.py")),
             *sorted((repo / "backend" / "ai-service" / "src" / "main" / "java" / "com" / "cloudbrain" / "evaluation").glob("*.java")),
             repo / "backend" / "ai-service" / "src" / "main" / "java" / "com" / "cloudbrain" / "ai" / "consult" / "service" / "TriageEvidencePolicy.java"]
    value = {"code": subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=repo, text=True).strip(),
             "sourceSha256": digest({str(p.relative_to(repo)): file_sha(p) for p in files})}
    write(output, value)
    return value


@contextlib.contextmanager
def exclusive(root):
    path = Path(root) / ".operation.lock"
    try:
        fd = os.open(path, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
    except FileExistsError:
        raise ValueError("RUN_LOCKED_CHECK_OWNER_BEFORE_RECOVERY") from None
    try:
        os.write(fd, str(os.getpid()).encode())
        os.close(fd)
        yield
    finally:
        path.unlink()


def freeze(source, root, run_id):
    source, root = Path(source), Path(root)
    config = read(source)
    safe_id(run_id)
    if config.get("seed") != 42:
        raise ValueError("SEED_MUST_BE_42")
    versions = config["versions"]
    for key in ("code", "model", "rules", "knowledge", "tool"):
        if not versions.get(key):
            raise ValueError("MISSING_VERSION_BINDING")
    if versions.get("weights", "UNKNOWN") != "UNKNOWN" or versions.get("trainingMembership", "UNKNOWN") != "UNKNOWN":
        raise ValueError("HOSTED_MODEL_MEMBERSHIP_MUST_REMAIN_UNKNOWN")
    receipt = verified(source.parent / config["isolationReceipt"], config["isolationReceiptSha256"])
    required = ("cloneDatabase", "migrationsDisabled", "schedulingDisabled", "noHttpListener",
                "accessRestricted", "backupVerified")
    if not all(receipt.get(k) for k in required):
        raise ValueError("ISOLATION_NOT_VERIFIED")
    cases, counts, source_receipts = [], {}, []
    seen = set()
    for domain in DOMAINS:
        entry = config["domains"][domain]
        if entry.get("authorizationStatus") != "VERIFIED" or not entry.get("authorizationEvidenceSha256"):
            raise ValueError("SOURCE_AUTHORIZATION_UNVERIFIED")
        verified(source.parent / entry["authorizationEvidence"], entry["authorizationEvidenceSha256"])
        package = verified(source.parent / entry["path"], entry["sha256"])
        if package.get("split") != "test":
            raise ValueError("HISTORICAL_SPLIT_MUST_BE_PRESERVED")
        eligible = []
        for item in package["items"]:
            case_id = safe_id(item["caseId"])
            subject = item["subjectId"]
            if not subject or not item.get("sourceFileSha256") or not item.get("locator"):
                raise ValueError("MISSING_SOURCE_REFERENCE")
            # A domain is sampled at patient level; repeated observations remain in the source freeze.
            key = (domain, subject)
            if key in seen:
                continue
            seen.add(key)
            raw = item["context"]
            model_input = {k: raw[k] for k in sorted(INPUT_FIELDS[domain]) if k in raw}
            if domain == "prescription":
                model_input["medications"] = [{k: v for k, v in med.items()
                                              if k in {"drug", "dose", "doseUnit", "route"}}
                                             for med in model_input.get("medications", [])]
            eligible.append({"caseId": case_id, "domain": domain, "patientRef": subject,
                             "split": "test", "input": model_input,
                             "source": {k: item[k] for k in ("sourceFileSha256", "locator")}})
        eligible.sort(key=lambda item: digest([42, domain, item["patientRef"]]))
        selected = eligible[:TARGETS[domain]]
        counts[domain] = {"availablePatients": len(eligible), "selected": len(selected),
                          "target": TARGETS[domain], "shortfall": max(0, TARGETS[domain] - len(selected))}
        cases.extend(selected)
        source_receipts.append({"domain": domain, "sourceSha256": entry["sha256"],
                                "authorizationSha256": entry["authorizationEvidenceSha256"]})
    if len({c["caseId"] for c in cases}) != len(cases):
        raise ValueError("DUPLICATE_CASE_ID")
    cohort = {"schema": "aic-p0-cohort-v1", "seed": 42, "cases": cases}
    root.mkdir(parents=True, exist_ok=True, mode=0o700)
    with exclusive(root):
        if (root / "run.json").exists():
            old, old_cohort = load_run(root)
            if old["runId"] != run_id or old_cohort != cohort or old["versions"] != versions:
                raise ValueError("IMMUTABLE_ARTIFACT_CONFLICT")
            return {"runId": run_id, "status": "ALREADY_FROZEN", "counts": old["counts"]}
        write(root / "cohort.json", cohort, immutable=True)
        run = {"schema": "aic-p0-run-v1", "runId": run_id, "createdAt": now(), "seed": 42,
               "cohortSha256": digest(cohort), "cohortFileSha256": file_sha(root / "cohort.json"),
               "versions": versions, "versionsSha256": digest(versions), "counts": counts,
               "sourceReceipts": source_receipts, "isolationReceiptSha256": config["isolationReceiptSha256"],
               "clinicalStatus": "UNSCORABLE", "methods": list(METHODS)}
        write(root / "run.json", run, immutable=True)
    return {**binding(run), "status": "FROZEN", "counts": counts}


def _cache_key(run, case):
    return digest({"input": case["input"], "source": case["source"], "versions": run["versions"]})


def _candidate(root, run, case):
    path = Path(root) / "candidates" / f'{case["caseId"]}.json'
    if not path.exists():
        return None
    value = read(path)
    if value.get("cacheKey") != _cache_key(run, case) or value.get("binding") != binding(run):
        raise ValueError("CACHE_BINDING_MISMATCH_CREATE_NEW_RUN")
    if value.get("payloadSha256") != digest(value.get("payload")):
        raise ValueError("CANDIDATE_TAMPERED")
    payload = value["payload"]
    if set(payload.get("gates", {})) != set(METHODS):
        raise ValueError("INCOMPLETE_PAIRED_METHODS")
    return value


def _invoke(command, timeout):
    process = subprocess.Popen(command, stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL,
                               stderr=subprocess.DEVNULL, start_new_session=os.name != "nt")
    try:
        process.wait(timeout=timeout)
        return process.returncode
    except subprocess.TimeoutExpired:
        if os.name != "nt":
            os.killpg(process.pid, signal.SIGTERM)
        else:
            process.terminate()
        try:
            process.wait(timeout=15)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait()
        raise


def generate(root, runner_file, *, workers=2, max_calls=80, timeout=240, smoke_only=False, execute=False):
    root = Path(root)
    run, cohort = load_run(root)
    argv = read(runner_file)
    if not isinstance(argv, list) or not argv or not all(isinstance(x, str) for x in argv):
        raise ValueError("RUNNER_MUST_BE_ARGV_ARRAY")
    if not all(any("{" + key + "}" in a for a in argv) for key in ("input", "output", "telemetry")):
        raise ValueError("RUNNER_PLACEHOLDERS_REQUIRED")
    if not execute:
        return {"status": "READY_TO_EXECUTE", "cases": len(cohort["cases"]), "maxCalls": max_calls}
    if workers not in (1, 2) or not 1 <= max_calls <= 80 or not 1 <= timeout <= 600:
        raise ValueError("EXECUTION_LIMIT_INVALID")
    with exclusive(root):
        return _generate_locked(root, run, cohort, argv, workers, max_calls, timeout, smoke_only)


def _generate_locked(root, run, cohort, argv, workers, max_calls, timeout, smoke_only):
    attempts = root / "attempts"
    attempts.mkdir(exist_ok=True, mode=0o700)
    reservations = len(list(attempts.glob("*.request.json")))
    mutex = threading.Lock()
    smoke = {c["caseId"] for d in DOMAINS for c in [x for x in cohort["cases"] if x["domain"] == d][:2]}

    def process(case):
        nonlocal reservations
        if _candidate(root, run, case):
            return "CACHED"
        case_id = case["caseId"]
        for number in (1, 2):
            prefix = attempts / f"{case_id}.{number}"
            request_path = prefix.with_name(prefix.name + ".request.json")
            if request_path.exists():
                continue  # Interrupted/failed attempts consume their reservation, including unknown transport counts.
            with mutex:
                if reservations >= max_calls:
                    return "BUDGET_EXHAUSTED"
                reservations += 1
                request = {"schema": "aic-p0-candidate-request-v1", "binding": binding(run),
                           "caseId": case_id, "domain": case["domain"], "input": case["input"],
                           "cacheKey": _cache_key(run, case), "maxModelCalls": 1}
                write(request_path, request, immutable=True)
            output_path = prefix.with_name(prefix.name + ".output.json")
            telemetry_path = prefix.with_name(prefix.name + ".transport.json")
            replacements = {"input": str(request_path), "output": str(output_path), "telemetry": str(telemetry_path)}
            command = [a.format_map(replacements) for a in argv]
            reason = "RUNNER_FAILED"
            try:
                returncode = _invoke(command, timeout)
                if returncode == 0 and output_path.exists():
                    payload = read(output_path)
                    if payload.get("cacheKey") != request["cacheKey"] or payload.get("binding") != binding(run):
                        raise ValueError("STALE_GENERATION_REJECTED")
                    if set(payload.get("gates", {})) != set(METHODS):
                        raise ValueError("INCOMPLETE_PAIRED_METHODS")
                    telemetry = read(telemetry_path)
                    if payload.get("actualModelCalls") != telemetry.get("modelCallCount"):
                        raise ValueError("TRANSPORT_ACCOUNTING_MISMATCH")
                    full = payload["gates"]["claim_level"]
                    production = payload["productionEvidenceSummary"]
                    if full["gate"] != production["gate"] or full["reasonCodes"] != production["reasonCodes"]:
                        raise ValueError("PRODUCTION_GATE_PARITY_FAILED")
                    if payload.get("modelUsed") is True or payload.get("ruleOnly") is True:
                        value = {"binding": binding(run), "cacheKey": request["cacheKey"],
                                 "payloadSha256": digest(payload), "payload": payload}
                        write(root / "candidates" / f"{case_id}.json", value, immutable=True)
                        write(prefix.with_name(prefix.name + ".result.json"), {"status": "GENERATED", "at": now()})
                        return "GENERATED"
                    reason = "MODEL_FAILED_OR_FALLBACK"
            except subprocess.TimeoutExpired:
                reason = "MODEL_TIMEOUT"
            write(prefix.with_name(prefix.name + ".result.json"), {"status": reason, "at": now()}, immutable=True)
        return "ATTEMPTS_EXHAUSTED"

    selected = [c for c in cohort["cases"] if c["caseId"] in smoke]
    with concurrent.futures.ThreadPoolExecutor(max_workers=workers) as pool:
        smoke_results = list(pool.map(process, selected))
    smoke_ok = all(_candidate(root, run, c) for c in selected)
    results = list(smoke_results)
    if smoke_ok and not smoke_only:
        with concurrent.futures.ThreadPoolExecutor(max_workers=workers) as pool:
            results += list(pool.map(process, [c for c in cohort["cases"] if c["caseId"] not in smoke]))
    return {**binding(run), "status": "SMOKE_PASSED" if smoke_ok else "SMOKE_BLOCKED",
            "results": dict(Counter(results)), "reservedCalls": reservations}


def evaluate(root, output):
    root = Path(root)
    run, cohort = load_run(root)
    generated, missing, calls, unknown, latency = Counter(), Counter(), 0, 0, []
    gates = {m: Counter() for m in METHODS}
    gate_ms = {m: [] for m in METHODS}
    failures = Counter()
    candidate_hashes = []
    for case in cohort["cases"]:
        candidate = _candidate(root, run, case)
        if candidate:
            candidate_hashes.append([case["caseId"], candidate["payloadSha256"]])
            generated[case["domain"]] += 1
            payload = candidate["payload"]
            latency.append(payload["generationMillis"])
            for method in METHODS:
                gates[method][payload["gates"][method]["gate"]] += 1
                gate_ms[method].append(payload["gates"][method]["durationMillis"])
        else:
            missing[case["domain"]] += 1
    for request in sorted((root / "attempts").glob("*.request.json")):
        telemetry = request.with_name(request.name.replace(".request.json", ".transport.json"))
        if telemetry.exists():
            info = read(telemetry)
            n = info.get("modelCallCount")
            if not isinstance(n, int) or n not in (0, 1):
                raise ValueError("INVALID_TRANSPORT_ACCOUNTING")
            calls += n
        else:
            unknown += 1
        result = request.with_name(request.name.replace(".request.json", ".result.json"))
        status = read(result)["status"] if result.exists() else "INTERRUPTED"
        if status != "GENERATED":
            failures[status] += 1
    review_status = {"status": "PENDING", "completed": 0, "reasons": ["QUALIFIED_DOUBLE_REVIEW_PENDING"]}
    if (root / "reviews" / "status.json").exists():
        from .review import status
        review_status = status(root)
    report = {**public_base("aic-p0-report-v1", run), "createdAt": now(), "status": "ENGINEERING_PARTIAL",
              "counts": run["counts"], "frozenCases": len(cohort["cases"]), "generated": dict(generated),
              "missing": dict(missing), "actualModelCalls": calls, "unknownTransportAttempts": unknown,
              "reservedAttempts": len(list((root / "attempts").glob("*.request.json"))),
              "modelCallSavings": None, "candidateGenerationMillis": distribution(latency),
              "gateCounts": {m: dict(c) for m, c in gates.items()}, "gateMillis": {m: distribution(v) for m, v in gate_ms.items()},
              "failureSummary": dict(failures), "review": review_status,
              "pairedInputs": {m: {"cohortSha256": run["cohortSha256"],
                                   "candidateSetSha256": digest(sorted(candidate_hashes)),
                                   "cases": sum(generated.values())} for m in METHODS},
              "clinicalMetrics": None, "clinicalStatus": "UNSCORABLE",
              "blockingReasons": ["HOSTED_TRAINING_MEMBERSHIP_UNKNOWN", "CLINICAL_RELEASE_REQUIRES_EXISTING_GATE"],
              "limitations": ["Triage evidence is aggregate-level; no invented entailment edges",
                              "Keyword retrieval profile; no production vector-store writes",
                              "Replay does not make additional model calls or establish cost savings",
                              "Critical-value and medication-unsafety labels are absent unless explicitly emitted"]}
    if missing or unknown:
        report["blockingReasons"].append("GENERATION_OR_TRANSPORT_INCOMPLETE")
    if review_status["status"] != "COMPLETE":
        report["blockingReasons"].append("HUMAN_REVIEW_INCOMPLETE")
    if any(c["shortfall"] for c in run["counts"].values()):
        report["blockingReasons"].append("TARGET_COHORT_SHORTFALL")
    if not missing and not unknown and cohort["cases"] and not any(c["shortfall"] for c in run["counts"].values()):
        report["status"] = "ENGINEERING_RUN_COMPLETE_PENDING_CLINICAL_REVIEW"
    report["gateTimingScope"] = "ORIGINAL_REPLAY_DECISION_PROJECTION_NOT_ISOLATED_PRODUCTION_COST"
    replay_path = root / "gate-replay" / "aggregate.json"
    if replay_path.exists():
        replay = read(replay_path)
        if (replay.get("binding") != binding(run)
                or replay.get("candidateSetSha256") != digest(sorted(candidate_hashes))
                or replay.get("gateCounts") != report["gateCounts"]
                or replay.get("productionParityPassed") is not True):
            raise ValueError("REPLAY_AGGREGATE_BINDING_MISMATCH")
        report["originalGateDecisionProjectionMillis"] = report["gateMillis"]
        report["gateMillis"] = replay["gateMillis"]
        report["gateTimingScope"] = replay["timingScope"]
        report["gateReplaySha256"] = file_sha(replay_path)
    write(output, report)
    return report


def distribution(values):
    values = sorted(values)
    if not values:
        return {"count": 0, "mean": None, "p50": None, "p95": None}
    return {"count": len(values), "mean": sum(values) / len(values),
            "p50": values[math.ceil(len(values) * .5) - 1], "p95": values[math.ceil(len(values) * .95) - 1]}


def package(root, output):
    root, output = Path(root), Path(output)
    run, _ = load_run(root)
    output.mkdir(parents=True, exist_ok=True, mode=0o700)
    if any(output.iterdir()):
        raise ValueError("PACKAGE_DIRECTORY_MUST_BE_NEW")
    report = evaluate(root, output / "report.json")
    for name, domain in (("clinical-handoff", "clinical"), ("imaging-handoff", "imaging")):
        write(output / f"{name}.json", {**public_base("aic-p0-handoff-v1", run), "domain": domain,
              "status": "PENDING_EXTERNAL_REVIEW", "clinicalStatus": "UNSCORABLE",
              "requirements": ["Two qualified independent reviewers", "Third reviewer for disagreements",
                               "At least seven days before repeat annotation", "Documented source authorization"]})
    private_hashes = {str(p.relative_to(root)): file_sha(p) for p in sorted(root.rglob("*.json")) if p.name != "private-checksums.json"}
    write(root / "private-checksums.json", private_hashes)
    write(output / "reproduction.json", {**public_base("aic-p0-reproduction-v1", run),
          "versions": {k: v for k, v in run["versions"].items() if k in {"code", "codeSource", "runnerJar", "retrievalProfile", "model", "rules", "knowledge", "tool", "weights", "trainingMembership"}},
          "privateArchiveSha256": digest(private_hashes), "sourceReceipts": run["sourceReceipts"],
          "isolationReceiptSha256": run["isolationReceiptSha256"]})
    write(output / "SHA256.json", {p.name: file_sha(p) for p in sorted(output.glob("*.json"))})
    return {**binding(run), "status": report["status"], "publicFiles": len(list(output.glob("*.json")))}
