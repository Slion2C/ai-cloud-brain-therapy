"""Flag SPIE source-mask geometry requiring manual CT/SEG review."""

from __future__ import annotations

import argparse
import json
from pathlib import Path


def audit(geometry: dict, candidates: list[dict]) -> dict:
    by_subject: dict[str, list[dict]] = {}
    for candidate in candidates:
        by_subject.setdefault(candidate["subjectId"], []).append(candidate)
    outcomes = []
    for row in geometry["outcomes"]:
        case_id = row["caseId"]
        source_box = row["sourceBox"]
        shape = row["shape"]
        source_volume = 1
        scan_volume = 1
        for axis in range(3):
            source_volume *= source_box[axis + 3] - source_box[axis]
            scan_volume *= shape[axis]
        case_candidates = by_subject.get(case_id, [])
        flags = []
        if not case_candidates:
            flags.append("NO_ASSOCIATED_CANDIDATE")
        if any(candidate.get("centerSelectionFallback") for candidate in case_candidates):
            flags.append("CENTER_SELECTION_FALLBACK")
        if source_volume / scan_volume >= .01:
            flags.append("SOURCE_MASK_BOX_OCCUPIES_AT_LEAST_1_PERCENT_OF_SCAN")
        if row.get("bestDetection") and row["bestDetection"]["iou"] < .1:
            flags.append("DETECTION_SOURCE_BOX_IOU_BELOW_0_1")
        outcomes.append({"caseId": case_id, "sourceBox": source_box,
                         "sourceMaskVoxels": row["sourceMaskVoxels"],
                         "sourceBoxFractionOfScan": source_volume / scan_volume,
                         "candidateCount": len(case_candidates),
                         "candidateBoxes": [candidate["box"] for candidate in case_candidates],
                         "flags": flags})
    return {"schema": "spie-geometry-audit-v1", "technicalOnly": True,
            "rootCauseConfirmed": False, "caseCount": len(outcomes), "outcomes": outcomes,
            "nextCheck": "Inspect original SEG segment/frame references and clinical centre coordinates against CT physical space."}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--geometry", type=Path, required=True)
    parser.add_argument("--candidates", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    result = audit(json.loads(args.geometry.read_text(encoding="utf-8")),
                   json.loads(args.candidates.read_text(encoding="utf-8")))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"caseCount": result["caseCount"],
                      "flaggedCases": sum(bool(row["flags"]) for row in result["outcomes"])}))


if __name__ == "__main__":
    main()
