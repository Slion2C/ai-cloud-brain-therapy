"""Evaluate scan-level nodule candidates with the LUNA16 distance rule.

Input coordinates must use the same physical coordinate system as the reference
centres. A candidate matches at most one reference nodule and a reference can
be matched at most once. This evaluator is deliberately independent from the
IoU geometry smoke reports.
"""

from __future__ import annotations

import argparse
import json
import math
import random
from pathlib import Path
from typing import Any


TARGET_FPS = (0.125, 0.25, 0.5, 1.0, 2.0, 4.0, 8.0)


def _number(value: Any, field: str) -> float:
    try:
        result = float(value)
    except (TypeError, ValueError) as exc:
        raise ValueError(f"{field} must be finite") from exc
    if not math.isfinite(result):
        raise ValueError(f"{field} must be finite")
    return result


def _distance(a: list[float], b: list[float]) -> float:
    return math.sqrt(sum((a[index] - b[index]) ** 2 for index in range(3)))


def _validate(scans: list[dict[str, Any]]) -> None:
    ids = set()
    for scan_index, scan in enumerate(scans):
        scan_id = scan.get("scanId")
        if not isinstance(scan_id, str) or not scan_id or scan_id in ids:
            raise ValueError(f"scans[{scan_index}].scanId must be unique")
        ids.add(scan_id)
        refs = scan.get("references", [])
        candidates = scan.get("candidates", [])
        if not isinstance(refs, list) or not isinstance(candidates, list):
            raise ValueError("references and candidates must be arrays")
        ref_ids = set()
        for ref_index, ref in enumerate(refs):
            ref_id = ref.get("referenceId", str(ref_index))
            if ref_id in ref_ids:
                raise ValueError("duplicate referenceId")
            ref_ids.add(ref_id)
            center = ref.get("center")
            if not isinstance(center, list) or len(center) != 3:
                raise ValueError("reference center must have 3 coordinates")
            diameter = _number(ref.get("diameterMm"), "reference diameterMm")
            if diameter <= 0:
                raise ValueError("reference diameterMm must be positive")
            if ref.get("ignored", False) not in (True, False):
                raise ValueError("reference ignored must be boolean")
            [_number(value, "reference center") for value in center]
        for candidate in candidates:
            center = candidate.get("center")
            if not isinstance(center, list) or len(center) != 3:
                raise ValueError("candidate center must have 3 coordinates")
            [_number(value, "candidate center") for value in center]
            _number(candidate.get("probability"), "candidate probability")


def _score(scans: list[dict[str, Any]], threshold: float) -> dict[str, float]:
    true_positives = 0
    false_positives = 0
    total_references = 0
    for scan in scans:
        all_refs = scan.get("references", [])
        refs = [ref for ref in all_refs if not ref.get("ignored", False)]
        ignored_refs = [ref for ref in all_refs if ref.get("ignored", False)]
        total_references += len(refs)
        candidates = [candidate for candidate in scan.get("candidates", [])
                      if float(candidate["probability"]) >= threshold]
        unmatched = set(range(len(refs)))
        # Highest-confidence candidates are assigned first, with the closest
        # eligible reference breaking ties. This makes matching deterministic.
        candidates.sort(key=lambda row: -float(row["probability"]))
        for candidate in candidates:
            matches = [(index, _distance([float(v) for v in candidate["center"]],
                                         [float(v) for v in ref["center"]]), ref)
                       for index, ref in enumerate(refs) if index in unmatched]
            eligible = [(index, distance, ref) for index, distance, ref in matches
                        if distance <= float(ref["diameterMm"]) / 2]
            if eligible:
                index, _, _ = min(eligible, key=lambda row: (row[1], row[0]))
                unmatched.remove(index)
                true_positives += 1
            elif any(_distance([float(v) for v in candidate["center"]],
                               [float(v) for v in ref["center"]]) <= float(ref["diameterMm"]) / 2
                     for ref in ignored_refs):
                # LUNA16 irrelevant findings do not count as either TP or FP.
                continue
            else:
                false_positives += 1
    scan_count = len(scans)
    return {"threshold": threshold, "truePositives": true_positives,
            "falsePositives": false_positives, "references": total_references,
            "sensitivity": true_positives / total_references if total_references else 0.0,
            "falsePositivesPerScan": false_positives / scan_count if scan_count else 0.0}


def _interpolate(points: list[dict[str, float]], target: float) -> float:
    ordered = sorted(points, key=lambda point: point["falsePositivesPerScan"])
    if not ordered:
        return 0.0
    if target <= ordered[0]["falsePositivesPerScan"]:
        return ordered[0]["sensitivity"] if target == ordered[0]["falsePositivesPerScan"] else 0.0
    for left, right in zip(ordered, ordered[1:]):
        if left["falsePositivesPerScan"] <= target <= right["falsePositivesPerScan"]:
            if right["falsePositivesPerScan"] == left["falsePositivesPerScan"]:
                return max(left["sensitivity"], right["sensitivity"])
            ratio = ((target - left["falsePositivesPerScan"]) /
                     (right["falsePositivesPerScan"] - left["falsePositivesPerScan"]))
            return left["sensitivity"] + ratio * (right["sensitivity"] - left["sensitivity"])
    return ordered[-1]["sensitivity"]


def _labels(scan: dict[str, Any]) -> list[tuple[float, str | None]]:
    """Label every candidate once with the same greedy matching as ``_score``.

    Matching runs in descending probability, so the set matched at any threshold is a prefix of
    this order; per-threshold results are therefore cumulative sums of these labels.
    """
    all_refs = scan.get("references", [])
    refs = [ref for ref in all_refs if not ref.get("ignored", False)]
    ignored_refs = [ref for ref in all_refs if ref.get("ignored", False)]
    unmatched = set(range(len(refs)))
    rows = []
    for candidate in sorted(scan.get("candidates", []), key=lambda row: -float(row["probability"])):
        point = [float(v) for v in candidate["center"]]
        eligible = [(_distance(point, [float(v) for v in ref["center"]]), index)
                    for index, ref in enumerate(refs) if index in unmatched]
        eligible = [row for row in eligible if row[0] <= float(refs[row[1]]["diameterMm"]) / 2]
        if eligible:
            unmatched.remove(min(eligible)[1])
            label = "TP"
        elif any(_distance(point, [float(v) for v in ref["center"]]) <= float(ref["diameterMm"]) / 2
                 for ref in ignored_refs):
            label = None
        else:
            label = "FP"
        rows.append((float(candidate["probability"]), label))
    return rows


def _points(labelled: list[list[tuple[float, str | None]]], references: int) -> list[dict[str, float]]:
    rows = sorted((row for scan in labelled for row in scan), key=lambda row: -row[0])
    scan_count = len(labelled)
    points = [{"threshold": float("inf"), "truePositives": 0, "falsePositives": 0, "references": references,
               "sensitivity": 0.0, "falsePositivesPerScan": 0.0}]
    tp = fp = 0
    for index, (probability, label) in enumerate(rows):
        tp += label == "TP"
        fp += label == "FP"
        if index + 1 == len(rows) or rows[index + 1][0] != probability:
            points.append({"threshold": probability, "truePositives": tp, "falsePositives": fp,
                           "references": references,
                           "sensitivity": tp / references if references else 0.0,
                           "falsePositivesPerScan": fp / scan_count if scan_count else 0.0})
    return points


def _cpm(points: list[dict[str, float]]) -> tuple[dict[str, float], float]:
    sensitivity_at_fps = {str(target): _interpolate(points, target) for target in TARGET_FPS}
    return sensitivity_at_fps, sum(sensitivity_at_fps.values()) / len(TARGET_FPS)


def evaluate(scans: list[dict[str, Any]], *, bootstrap_samples: int = 0, seed: int = 20260926) -> dict[str, Any]:
    _validate(scans)
    labelled = [_labels(scan) for scan in scans]
    counts = [sum(not ref.get("ignored", False) for ref in scan.get("references", [])) for scan in scans]
    points = _points(labelled, sum(counts))
    sensitivity_at_fps, cpm = _cpm(points)
    result = {"schema": "luna16-froc-evaluation-v1", "technicalOnly": True,
              "clinicalEvaluation": False, "hitRule": "distance <= reference diameter / 2",
              "scanCount": len(scans), "referenceCount": points[-1]["references"],
              "candidateCount": sum(len(scan.get("candidates", [])) for scan in scans),
              "points": points, "sensitivityAtFalsePositivesPerScan": sensitivity_at_fps,
              "cpm": cpm, "confidenceInterval": None}
    if bootstrap_samples > 0 and scans:
        rng = random.Random(seed)
        values = []
        # Per-scan labels do not depend on the resample, so each replicate only re-sums them.
        for _ in range(bootstrap_samples):
            picks = [rng.randrange(len(scans)) for _ in range(len(scans))]
            values.append(_cpm(_points([labelled[i] for i in picks], sum(counts[i] for i in picks)))[1])
        values.sort()
        result["confidenceInterval"] = {"lower": values[int(.025 * (len(values) - 1))],
                                         "upper": values[int(.975 * (len(values) - 1))],
                                         "method": "scan bootstrap percentile", "samples": bootstrap_samples,
                                         "seed": seed}
    return result


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--bootstrap-samples", type=int, default=0)
    parser.add_argument("--seed", type=int, default=20260926)
    args = parser.parse_args()
    if args.bootstrap_samples < 0:
        raise ValueError("bootstrap-samples cannot be negative")
    payload = json.loads(args.input.read_text(encoding="utf-8"))
    scans = payload["scans"] if isinstance(payload, dict) and "scans" in payload else payload
    result = evaluate(scans, bootstrap_samples=args.bootstrap_samples, seed=args.seed)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({key: result[key] for key in ("scanCount", "referenceCount", "cpm", "confidenceInterval")}))


if __name__ == "__main__":
    main()
