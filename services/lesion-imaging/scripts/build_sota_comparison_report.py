"""Build a conservative comparison report from the frozen technical artifacts."""

from __future__ import annotations

import argparse
import json
from pathlib import Path


def read(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--diagnostics", type=Path, required=True)
    parser.add_argument("--validation", type=Path, required=True)
    parser.add_argument("--geometry", type=Path, required=True)
    parser.add_argument("--ranking-report", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    diagnostics = read(args.diagnostics)
    validation = read(args.validation)
    geometry = read(args.geometry)
    ranking = read(args.ranking_report)
    summary = ranking.get("summary", ranking)
    report = {
        "schema": "lesion-sota-comparison-technical-v1",
        "technicalOnly": True,
        "clinicalEvaluation": False,
        "frozenInputs": {
            "pipeline": diagnostics["pipeline"],
            "modelRevisions": diagnostics["modelRevisions"],
            "galleryPatients": diagnostics["galleryPatients"],
            "galleryLesions": diagnostics["galleryLesions"],
            "queries": diagnostics["queryCount"],
            "candidatePairs": validation["gates"]["rankingAudit"]["candidatePairs"],
            "adjudicatedPairs": validation["gates"]["rankingAudit"]["adjudicatedPairs"],
            "trainingOverlap": validation["gates"]["freeze"]["trainingOverlap"],
            "patientIsolationVerified": validation["gates"]["rankingAudit"]["patientIsolationVerified"],
        },
        "retrieval": {
            "methods": summary.get("methods", {}),
            "validMetricStatus": "UNAVAILABLE_PENDING_BLINDED_RELEVANCE_LABELS",
            "technicalObservation": {
                "jointVsImage": diagnostics["summary"]["combined"]["shared_query"]["jointVsImage"],
                "bgeVsImage": diagnostics["summary"]["combined"]["shared_query"]["bgeVsImage"],
            },
        },
        "detection": {
            "dataset": geometry.get("schema"),
            "cases": len(geometry.get("outcomes", [])),
            "bestIoU": [row["bestDetection"]["iou"] for row in geometry.get("outcomes", []) if row.get("bestDetection")],
            "validMetricStatus": "GEOMETRY_SMOKE_ONLY_NOT_FROC",
            "reason": "仅有每例指定病灶掩膜，未证明全扫描标注完整，不能计算可信 FP/scan、Sensitivity 或 CPM。",
        },
        "sotaComparison": {
            "status": "NOT_COMPARABLE",
            "retrieval": "5,000 个跨患者候选对均未完成合格盲法相关性审核。",
            "detection": "缺少与 LUNA16 相同的患者划分、完整参考结节、扫描级候选和训练重叠核查。",
            "reportGeneration": "未进行独立医生评分、关键遗漏和无依据结论评价。",
            "cannotClaim": ["优于传统 SoTA", "临床敏感度", "Recall@K", "LUNA16 CPM 排名"],
            "requiredNext": [
                "在 development 集完成并冻结病灶相关性盲评与仲裁",
                "在独立 test 集只运行一次 image/BGE/RRF 比较并计算 bootstrap CI",
                "使用完整扫描真值按 LUNA16 官方脚本计算 FROC/CPM",
                "完成 detector/encoder 训练重叠的外部溯源核查",
            ],
        },
    }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"status": report["sotaComparison"]["status"], "adjudicatedPairs": report["frozenInputs"]["adjudicatedPairs"], "queryCount": report["frozenInputs"]["queries"]}, ensure_ascii=False))


if __name__ == "__main__":
    main()
