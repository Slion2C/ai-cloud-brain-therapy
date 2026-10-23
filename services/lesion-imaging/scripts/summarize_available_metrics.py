"""Summarize metrics that the currently exported public artifacts can support.

This deliberately does not turn source-reader ratings into pathology labels and
does not call technical IoU a clinical sensitivity estimate.
"""

from __future__ import annotations

import argparse
import json
import statistics
from pathlib import Path
from typing import Any


def read_json(path: Path) -> Any:
    return json.loads(path.read_text(encoding="utf-8"))


def geometry_summary(path: Path, thresholds: tuple[float, ...]) -> dict[str, Any]:
    raw = read_json(path)
    rows = raw.get("outcomes", raw) if isinstance(raw, dict) else raw
    best = [row.get("bestDetection") for row in rows if row.get("bestDetection")]
    ious = [float(row["iou"]) for row in best]
    return {
        "cases": len(rows),
        "casesWithDetection": len(best),
        "bestIoU": {
            "mean": statistics.fmean(ious) if ious else None,
            "median": statistics.median(ious) if ious else None,
            "min": min(ious) if ious else None,
            "max": max(ious) if ious else None,
        },
        "technicalCoverageAtIoU": {
            str(threshold): {
                "matchedCases": sum(value >= threshold for value in ious),
                "totalCases": len(rows),
                "fraction": sum(value >= threshold for value in ious) / len(rows) if rows else None,
            }
            for threshold in thresholds
        },
        "confidenceOfBestIoU": [float(row["confidence"]) for row in best],
    }


def ranking_summary(path: Path) -> dict[str, Any]:
    report = read_json(path)
    summary = report.get("summary", report)
    methods = summary.get("methods", {})
    return {
        "schema": report.get("schema"),
        "queryCount": summary.get("queryCount"),
        "patientIsolation": summary.get("patientIsolation"),
        "methods": methods,
        "clinicalEvaluation": False,
        "reason": "当前跨患者相关性标签仍为 PENDING_CLINICAL_ADJUDICATION，不能计算有效 Recall@K/nDCG/MRR。",
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--lung-fused-geometry", type=Path, required=True)
    parser.add_argument("--spie-geometry", type=Path, required=True)
    parser.add_argument("--ranking-report", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    result = {
        "schema": "lesion-available-metrics-v1",
        "technicalOnly": True,
        "clinicalEvaluation": False,
        "datasets": {
            "lungFused": geometry_summary(args.lung_fused_geometry, (.1, .25, .5)),
            "spie": geometry_summary(args.spie_geometry, (.1, .25, .5)),
        },
        "retrieval": ranking_summary(args.ranking_report),
        "sotaComparison": {
            "status": "NOT_COMPARABLE",
            "reason": "当前检测结果是公开病例来源掩膜框的技术几何核对；检索没有合格跨患者相关性标签。公开 SoTA 通常要求固定患者划分、同一标注定义和统一 FROC/Recall@K 口径，当前资产不满足直接横向比较条件。",
            "requiredBeforeClaim": [
                "医生确认的病灶级检测/分割真值",
                "独立患者级 development/test 划分",
                "盲法相关性标注及标签状态",
                "预注册 IoU、FP/scan、Recall@K 和置信区间计算方法",
            ],
        },
    }
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({
        "lungFused": result["datasets"]["lungFused"],
        "spie": result["datasets"]["spie"],
        "retrieval": result["retrieval"]["methods"],
    }, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
