"""Compare MONAI detector boxes with validated IDC mask boxes.

This is a technical geometry check on a public source mask.  It is not a
clinical sensitivity, specificity, or external validation estimate.
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any

import numpy as np


def iou(a: list[float], b: list[int]) -> float:
    left = np.maximum(np.asarray(a[:3], dtype=float), np.asarray(b[:3], dtype=float))
    right = np.minimum(np.asarray(a[3:], dtype=float), np.asarray(b[3:], dtype=float))
    intersection = float(np.prod(np.maximum(right - left, 0)))
    area_a = float(np.prod(np.maximum(np.asarray(a[3:], dtype=float) - np.asarray(a[:3], dtype=float), 0)))
    area_b = float(np.prod(np.asarray(b[3:], dtype=float) - np.asarray(b[:3], dtype=float)))
    return intersection / max(1e-12, area_a + area_b - intersection)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--pattern", default="LungFCP-*")
    args = parser.parse_args()
    outcomes: list[dict[str, Any]] = []
    for case_dir in sorted(args.root.glob(args.pattern)):
        if not case_dir.is_dir() or not (case_dir / "smoke.json").is_file():
            continue
        metadata = json.loads((case_dir / "metadata.json").read_text(encoding="utf-8"))
        mask = np.load(case_dir / "mask.npy", allow_pickle=False)
        coords = np.argwhere(mask > 0)
        source_box = [*coords.min(axis=0).tolist(), *(coords.max(axis=0) + 1).tolist()]
        smoke = json.loads((case_dir / "smoke.json").read_text(encoding="utf-8"))
        detections = smoke["detection"]["lesions"]
        scored = sorted((
            {"lesionId": row["lesionId"], "confidence": row["confidence"], "box": row["box"], "iou": iou(row["box"], source_box)}
            for row in detections
        ), key=lambda row: (-row["iou"], -row["confidence"]))
        outcomes.append({
            "caseId": case_dir.name,
            "sourceBox": source_box,
            "sourceMaskVoxels": int(mask.sum()),
            "detectorCount": len(detections),
            "bestDetection": scored[0] if scored else None,
            "top3ByIoU": scored[:3],
            "technicalOnly": True,
            "encoderRevision": smoke["pipeline"],
            "shape": metadata["shape"],
        })
    result = {
        "schema": "idc-detector-mask-geometry-evaluation-v1",
        "technicalOnly": True,
        "clinicalEvaluation": False,
        "outcomes": outcomes,
        "limitation": "IoU against a majority-vote source mask checks geometry only; it is not a clinical detection benchmark or SOTA claim.",
    }
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"cases": len(outcomes), "bestIoUs": [row["bestDetection"]["iou"] if row["bestDetection"] else None for row in outcomes]}, ensure_ascii=False))


if __name__ == "__main__":
    main()
