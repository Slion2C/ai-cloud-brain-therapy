"""Compute explicit F1/F2 technical scores from source-mask box geometry."""

from __future__ import annotations

import argparse
import json
from pathlib import Path


def iou(left, right):
    lo = [max(left[i], right[i]) for i in range(3)]
    hi = [min(left[i + 3], right[i + 3]) for i in range(3)]
    intersection = 1
    for i in range(3):
        intersection *= max(0.0, hi[i] - lo[i])
    area_left = 1
    area_right = 1
    for i in range(3):
        area_left *= max(0.0, left[i + 3] - left[i])
        area_right *= max(0.0, right[i + 3] - right[i])
    return intersection / max(1e-12, area_left + area_right - intersection)


def score(outcomes, threshold, mode):
    tp = fp = fn = 0
    for outcome in outcomes:
        smoke = json.loads((outcome["smokePath"]).read_text(encoding="utf-8"))
        detections = smoke["detection"]["lesions"]
        if mode == "top1-confidence":
            detections = sorted(detections, key=lambda row: -float(row["confidence"]))[:1]
        detections = sorted(detections, key=lambda row: -float(row["confidence"]))
        matched = False
        for detection in detections:
            hit = iou(detection["box"], outcome["sourceBox"]) >= threshold
            if hit and not matched:
                tp += 1
                matched = True
            else:
                fp += 1
        if not matched:
            fn += 1
    precision = tp / (tp + fp) if tp + fp else 0.0
    recall = tp / (tp + fn) if tp + fn else 0.0
    def f_beta(beta):
        return ((1 + beta * beta) * precision * recall /
                (beta * beta * precision + recall)) if precision + recall else 0.0
    return {"tp": tp, "fp": fp, "fn": fn, "precision": precision, "recall": recall,
            "f1": f_beta(1), "f2": f_beta(2)}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--geometry", type=Path, required=True)
    parser.add_argument("--smoke-root", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    geometry = json.loads(args.geometry.read_text(encoding="utf-8"))
    outcomes = []
    for row in geometry["outcomes"]:
        smoke_path = args.smoke_root / row["caseId"] / "smoke.json"
        if not smoke_path.is_file():
            raise ValueError(f"missing smoke output: {smoke_path}")
        outcomes.append({"caseId": row["caseId"], "sourceBox": row["sourceBox"], "smokePath": smoke_path})
    result = {
        "schema": "lesion-technical-f1-f2-geometry-v1",
        "technicalOnly": True,
        "clinicalEvaluation": False,
        "caseCount": len(outcomes),
        "positiveDefinition": "one source-mask bounding box per scan; IoU hit threshold",
        "warning": "指定病灶掩膜不是完整全肺真值；F1/F2 不等于临床敏感度，也不能用于 LUNA16 CPM 排名。",
        "thresholds": {},
    }
    for threshold in (0.1, 0.25, 0.5):
        result["thresholds"][str(threshold)] = {
            "allCandidates": score(outcomes, threshold, "all-candidates"),
            "top1ConfidenceBaseline": score(outcomes, threshold, "top1-confidence"),
        }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result["thresholds"], ensure_ascii=False))


if __name__ == "__main__":
    main()
