"""Recompute production gates on immutable candidates without model/database access."""
from __future__ import annotations

import math
import os
import subprocess
from collections import Counter
from pathlib import Path

from .core import METHODS, binding, digest, file_sha, load_run, now, public_base, read, write
from .workflow import _candidate, distribution


def replay(root, jar, runtime):
    root, jar = Path(root).resolve(), Path(jar).resolve()
    run, cohort = load_run(root)
    rows = []
    for case in cohort["cases"]:
        candidate = _candidate(root, run, case)
        if not candidate:
            raise ValueError("REPLAY_REQUIRES_ALL_CANDIDATES")
        rows.append({"caseId": case["caseId"], "domain": case["domain"],
                     "candidateSha256": candidate["payloadSha256"],
                     "summary": candidate["payload"]["productionEvidenceSummary"],
                     "expected": candidate["payload"]["gates"]})
    candidate_set = digest(sorted([r["caseId"], r["candidateSha256"]] for r in rows))
    directory = root / "gate-replay"
    receipt_path = directory / "aggregate.json"
    if receipt_path.exists():
        receipt = read(receipt_path)
        if (receipt.get("binding") != binding(run) or receipt.get("candidateSetSha256") != candidate_set
                or receipt.get("runnerJarSha256") != file_sha(jar)):
            raise ValueError("REPLAY_CACHE_BINDING_MISMATCH")
        return receipt
    request = {"schema": "aic-p0-gate-replay-request-v1", "binding": binding(run), "rows": rows}
    request_path, output_path = directory / "request.json", directory / "output.json"
    write(request_path, request, immutable=True)
    image = read(runtime)["image"]
    if not output_path.exists():
        subprocess.run(["docker", "run", "--rm", "--network=none", "--user", f"{os.getuid()}:{os.getgid()}",
                        "--memory=256m", "--cpus=1", "--cap-drop=ALL", "--security-opt=no-new-privileges",
                        "--read-only", "--tmpfs", "/tmp:rw,noexec,nosuid,size=32m",
                        "-v", f"{directory}:{directory}:rw", "-v", f"{jar}:/runner.jar:ro",
                        "--entrypoint", "java", image, "-Xmx128m", "-XX:TieredStopAtLevel=1",
                        "-Dloader.main=com.cloudbrain.evaluation.GateReplayRunner", "-cp", "/runner.jar",
                        "org.springframework.boot.loader.launch.PropertiesLauncher", str(request_path), str(output_path)],
                       check=True, timeout=120, stdin=subprocess.DEVNULL,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    output = read(output_path)
    if output.get("binding") != binding(run) or output.get("actualModelCalls") != 0:
        raise ValueError("REPLAY_OUTPUT_INVALID")
    actual = {r["caseId"]: r for r in output["rows"]}
    if len(actual) != len(rows) or len(output["rows"]) != len(rows):
        raise ValueError("REPLAY_DENOMINATOR_MISMATCH")
    durations, counts = {m: [] for m in METHODS}, {m: Counter() for m in METHODS}
    for row in rows:
        result = actual.get(row["caseId"], {})
        if result.get("candidateSha256") != row["candidateSha256"] or set(result.get("gates", {})) != set(METHODS):
            raise ValueError("REPLAY_CANDIDATE_MISMATCH")
        for method in METHODS:
            gate, expected = result["gates"][method], row["expected"][method]
            if gate["gate"] != expected["gate"] or set(gate["reasonCodes"]) != set(expected["reasonCodes"]):
                raise ValueError("REPLAY_PRODUCTION_PARITY_FAILED")
            duration = gate["durationMillis"]
            if not isinstance(duration, (float, int)) or not math.isfinite(duration) or duration < 0:
                raise ValueError("REPLAY_TIMING_INVALID")
            durations[method].append(duration)
            counts[method][gate["gate"]] += 1
    receipt = {**public_base("aic-p0-gate-replay-v1", run), "binding": binding(run), "createdAt": now(),
               "toolSha256": file_sha(Path(__file__)), "runnerJarSha256": file_sha(jar),
               "requestSha256": file_sha(request_path), "outputSha256": file_sha(output_path),
               "candidateSetSha256": candidate_set, "cases": len(rows), "actualModelCalls": 0,
               "databaseAccess": False, "networkAccess": False, "productionParityPassed": True,
               "gateCounts": {m: dict(c) for m, c in counts.items()},
               "gateMillis": {m: distribution(v) for m, v in durations.items()},
               "timingScope": "ISOLATED_COLD_REPLAY_INCLUDING_PRODUCTION_POLICY_COMPUTATION",
               "clinicalStatus": "UNSCORABLE"}
    write(receipt_path, receipt, immutable=True)
    return receipt
