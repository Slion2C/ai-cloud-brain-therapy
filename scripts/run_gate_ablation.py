#!/usr/bin/env python3
"""Run the four evidence-gate methods on one deterministic technical cohort.

This runner is intentionally separate from the clinical evaluator.  It makes a
reproducible, aggregate-safe technical receipt for the paired methods
``none``, ``source_validity``, ``source_version`` and ``claim_level``.  The
default cases contain only synthetic IDs and boolean evidence states.  They are
useful for exercising the gate implementation and CI, but they are not expert
labels, clinical validation data, or evidence of diagnostic performance.

An input file may provide a de-identified technical cohort as either
``[{...}]`` or ``{"cases": [{...}]}``.  Every case must have a unique
``subjectId``/``caseId`` pair and the three evidence booleans.  No patient
prose, media paths, order numbers, or credentials are accepted in this
technical input.

Example::

    python scripts/run_gate_ablation.py \
      --output artifacts/aic-evaluation/gate-ablation-technical-report.json

The optional ``--run-output`` writes the paired rows consumed by
``scripts/evaluate-aic-platform.mjs``.  The report keeps clinical metrics at
``UNSCORABLE`` until human labels, patient-level freezing, and training
overlap audits are complete.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
from typing import Any


METHODS = ("none", "source_validity", "source_version", "claim_level")
SCHEMA = "aic-gate-ablation-technical-v1"

# Synthetic, de-identified technical states.  These rows deliberately model
# source failures and unsupported claims; they do not contain medical text or
# clinical ground truth.
DEFAULT_CASES: tuple[dict[str, Any], ...] = (
    {"subjectId": "demo-subject-001", "caseId": "demo-case-001", "sourceValid": True, "sourceVersionValid": True, "claimSupported": True},
    {"subjectId": "demo-subject-002", "caseId": "demo-case-002", "sourceValid": False, "sourceVersionValid": True, "claimSupported": True},
    {"subjectId": "demo-subject-003", "caseId": "demo-case-003", "sourceValid": True, "sourceVersionValid": False, "claimSupported": True},
    {"subjectId": "demo-subject-004", "caseId": "demo-case-004", "sourceValid": True, "sourceVersionValid": True, "claimSupported": False},
    {"subjectId": "demo-subject-005", "caseId": "demo-case-005", "sourceValid": False, "sourceVersionValid": False, "claimSupported": True},
    {"subjectId": "demo-subject-006", "caseId": "demo-case-006", "sourceValid": False, "sourceVersionValid": True, "claimSupported": False},
    {"subjectId": "demo-subject-007", "caseId": "demo-case-007", "sourceValid": True, "sourceVersionValid": False, "claimSupported": False},
    {"subjectId": "demo-subject-008", "caseId": "demo-case-008", "sourceValid": True, "sourceVersionValid": True, "claimSupported": True},
)

# Reject fields that could accidentally make a technical receipt a patient
# export.  This is a guardrail, not a substitute for server-side de-identification.
FORBIDDEN_FIELD_PARTS = (
    "name", "phone", "mobile", "address", "email", "username", "patient", "orderid",
    "patientid", "media", "filepath", "file_path", "prompt", "response",
    "accesskey", "secret", "token", "password",
)


def canonical_json(value: Any) -> str:
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":"))


def sha256_json(value: Any) -> str:
    return hashlib.sha256(canonical_json(value).encode("utf-8")).hexdigest()


def _field_is_forbidden(field: str) -> bool:
    normalized = "".join(ch for ch in field.lower() if ch.isalnum())
    return any(part in normalized for part in FORBIDDEN_FIELD_PARTS)


def load_cases(path: Path | None) -> list[dict[str, Any]]:
    if path is None:
        raw: Any = list(DEFAULT_CASES)
    else:
        raw = json.loads(path.read_text(encoding="utf-8"))
        if isinstance(raw, dict):
            raw = raw.get("cases")
        if not isinstance(raw, list):
            raise ValueError("technical input must be a JSON array or an object with a cases array")
    if not raw:
        raise ValueError("technical cohort must contain at least one case")

    cases: list[dict[str, Any]] = []
    seen: set[tuple[str, str]] = set()
    for index, item in enumerate(raw):
        if not isinstance(item, dict):
            raise ValueError(f"cases[{index}] must be an object")
        forbidden = sorted(field for field in item if _field_is_forbidden(str(field)))
        if forbidden:
            raise ValueError(f"cases[{index}] contains patient/prompt/secret field(s): {', '.join(forbidden)}")
        allowed = {"subjectId", "caseId", "split", "sourceValid", "sourceVersionValid", "claimSupported"}
        unknown = sorted(str(field) for field in item if field not in allowed)
        if unknown:
            raise ValueError(f"cases[{index}] contains unsupported technical field(s): {', '.join(unknown)}")
        subject = item.get("subjectId")
        case = item.get("caseId")
        if not isinstance(subject, str) or not subject.strip() or not isinstance(case, str) or not case.strip():
            raise ValueError(f"cases[{index}] requires non-empty subjectId and caseId")
        if item.get("split", "test") != "test":
            raise ValueError(f"cases[{index}].split must be test for a paired technical cohort")
        pair = (subject, case)
        if pair in seen:
            raise ValueError(f"duplicate subjectId/caseId pair: {subject}/{case}")
        seen.add(pair)
        values: dict[str, Any] = {"subjectId": subject, "caseId": case, "split": "test"}
        for field in ("sourceValid", "sourceVersionValid", "claimSupported"):
            value = item.get(field)
            if not isinstance(value, bool):
                raise ValueError(f"cases[{index}].{field} must be boolean")
            values[field] = value
        cases.append(values)
    return cases


def decision(method: str, case: dict[str, Any]) -> tuple[bool, bool, list[str]]:
    """Return (blocked, model_called, technical reasons) for one method."""
    source_valid = case["sourceValid"]
    version_valid = case["sourceVersionValid"]
    claim_supported = case["claimSupported"]
    if method == "none":
        return False, True, []
    reasons: list[str] = []
    if not source_valid:
        reasons.append("SOURCE_INVALID")
    if method in ("source_version", "claim_level") and not version_valid:
        reasons.append("SOURCE_VERSION_INVALID")
    if method == "claim_level" and not claim_supported:
        reasons.append("CLAIM_UNSUPPORTED")
    blocked = bool(reasons)
    return blocked, not blocked, reasons


def run_methods(cases: list[dict[str, Any]]) -> dict[str, list[dict[str, Any]]]:
    result: dict[str, list[dict[str, Any]]] = {}
    for method in METHODS:
        rows: list[dict[str, Any]] = []
        for ordinal, case in enumerate(cases):
            blocked, model_called, reasons = decision(method, case)
            # This is a deterministic cost proxy for comparing methods.  It is
            # explicitly named simulatedLatencyMs below and must not be read as
            # production service latency.
            simulated_latency = 2 + len(method) + (len(reasons) * 2) + (ordinal % 3)
            rows.append({
                "subjectId": case["subjectId"],
                "caseId": case["caseId"],
                "split": "test",
                # This is a technical gate expectation derived solely from the
                # synthetic evidence booleans; it is not a clinical label.
                "expectedRequiresReview": not (case["sourceValid"] and case["sourceVersionValid"] and case["claimSupported"]),
                "blocked": blocked,
                "modelCalled": model_called,
                "modelCallCount": 1 if model_called else 0,
                "gateStatus": "BLOCKED" if blocked else "READY_FOR_REVIEW",
                "blockReasons": reasons,
                "simulatedLatencyMs": simulated_latency,
                "technicalOnly": True,
            })
        result[method] = rows
    return result


def summarize(method: str, rows: list[dict[str, Any]]) -> dict[str, Any]:
    count = len(rows)
    blocked = sum(1 for row in rows if row["blocked"])
    review_required = sum(1 for row in rows if row["expectedRequiresReview"])
    calls = sum(int(row["modelCallCount"]) for row in rows)
    costs = [int(row["simulatedLatencyMs"]) for row in rows]
    return {
        "status": "TECHNICAL_SCORED",
        "method": method,
        "inputRows": count,
        "usableRows": count,
        "blockedCount": blocked,
        "reviewRequiredCount": review_required,
        "modelCallCount": calls,
        "modelCallRatio": calls / count if count else None,
        "simulatedLatencyMs": {
            "mean": sum(costs) / count if count else None,
            "min": min(costs) if costs else None,
            "max": max(costs) if costs else None,
            "unit": "deterministic gate-cost proxy; not production latency",
        },
        "notes": [
            "仅技术门控演示；输入为合成证据状态，不是临床标签",
            "modelCallCount 表示门控后的模拟调用计数，不表示真实模型质量",
        ],
    }


def build_report(cases: list[dict[str, Any]], runs: dict[str, list[dict[str, Any]]], seed: int) -> tuple[dict[str, Any], dict[str, Any]]:
    cohort = [{key: case[key] for key in ("subjectId", "caseId", "split", "sourceValid", "sourceVersionValid", "claimSupported")} for case in cases]
    run_payload = {
        "schema": "aic-gate-ablation-run-v1",
        "technicalOnly": True,
        "seed": seed,
        "cohort": cohort,
        "gateAblations": runs,
        "limitations": ["合成证据状态仅用于技术门控回归；不能推导临床敏感度、准确率或专家一致性"],
    }
    run_hash = sha256_json(run_payload)
    report = {
        "schema": SCHEMA,
        "clinicalUse": False,
        "technicalOnly": True,
        "artifact": {
            "kind": "aggregate-only-technical-gate-ablation",
            "containsRawPatientData": False,
            "containsRawMedia": False,
            "containsPrompts": False,
            "containsCredentials": False,
            "fixedDenominators": True,
        },
        "execution": {
            "mode": "deterministic-technical-simulator",
            "seed": seed,
            "caseCount": len(cases),
            "paired": True,
            "sameSubjectCasePairs": True,
            "runSha256": run_hash,
        },
        "requiredMethods": list(METHODS),
        "methods": {method: summarize(method, rows) for method, rows in runs.items()},
        "clinicalMetrics": {
            name: {"status": "UNSCORABLE", "value": None, "reason": reason}
            for name, reason in {
                "falseReleaseRate": "没有真人临床标签；技术门控期望值不能作为临床真值",
                "falseBlockRate": "没有真人临床标签；技术门控期望值不能作为临床真值",
                "clinicalSensitivity": "没有双人临床标注和仲裁",
                "clinicalAccuracy": "没有双人临床标注和仲裁",
            }.items()
        },
        "limitations": [
            "本报告只证明四组门控在相同合成病例上的确定性执行，不证明临床效果",
            "falseReleaseRate、falseBlockRate、临床敏感度和临床准确率保持 UNSCORABLE",
            "获得真人双人标签、患者级冻结测试集和训练重叠证明后，必须用独立临床评测器重算指标",
        ],
    }
    return report, run_payload


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Run deterministic technical gate ablation")
    parser.add_argument("--input", type=Path, help="de-identified technical cases JSON")
    parser.add_argument("--output", type=Path, default=Path("artifacts/aic-evaluation/gate-ablation-technical-report.json"))
    parser.add_argument("--run-output", type=Path, default=Path("artifacts/aic-evaluation/gate-ablation-run.json"))
    parser.add_argument("--seed", type=int, default=42)
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    cases = load_cases(args.input)
    runs = run_methods(cases)
    report, run_payload = build_report(cases, runs, args.seed)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.run_output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    args.run_output.write_text(json.dumps(run_payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"output": str(args.output), "runOutput": str(args.run_output), "caseCount": len(cases), "methods": list(METHODS), "technicalOnly": True}, ensure_ascii=False))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
