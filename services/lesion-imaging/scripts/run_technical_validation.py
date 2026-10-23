"""Run the non-clinical evaluation gates in one reproducible command."""

from __future__ import annotations

import argparse
import json
from pathlib import Path

from scripts.audit_lidc_ranking import audit
from scripts.evaluate_froc import evaluate
from scripts.freeze_evaluation import freeze
from scripts.validate_review_labels import validate


def read(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--ranking-diagnostics", dest="ranking_diagnostics", type=Path)
    parser.add_argument("--ranking-queue", dest="ranking_queue", type=Path)
    parser.add_argument("--ranking-gallery", dest="ranking_gallery", type=Path)
    parser.add_argument("--manifest", type=Path)
    parser.add_argument("--research-index", type=Path)
    parser.add_argument("--froc-input", type=Path)
    parser.add_argument("--review-labels", type=Path)
    parser.add_argument("--training-overlap", default="UNKNOWN")
    parser.add_argument("--training-overlap-evidence", type=Path,
                        help="JSON proof required when --training-overlap=CONFIRMED_ABSENT")
    parser.add_argument("--bootstrap-samples", type=int, default=2000)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    report = {"schema": "lesion-technical-validation-v1", "technicalOnly": True,
              "clinicalEvaluation": False, "gates": {}}
    ranking_paths = (args.ranking_diagnostics, args.ranking_queue, args.ranking_gallery)
    if any(ranking_paths):
        if not all(ranking_paths):
            raise ValueError("ranking diagnostics, queue and gallery must be supplied together")
        report["gates"]["rankingAudit"] = audit(read(args.ranking_diagnostics), read(args.ranking_queue),
                                                   read(args.ranking_gallery))
    freeze_paths = (args.manifest, args.research_index)
    if any(freeze_paths):
        if not all((args.manifest, args.ranking_diagnostics, args.ranking_gallery,
                    args.research_index, args.ranking_queue)):
            raise ValueError("manifest, ranking files and research index must be supplied together")
        files = {"manifest": args.manifest, "diagnostics": args.ranking_diagnostics,
                 "gallery": args.ranking_gallery, "index": args.research_index,
                 "queue": args.ranking_queue}
        evidence = read(args.training_overlap_evidence) if args.training_overlap_evidence else None
        report["gates"]["freeze"] = freeze(read(args.manifest), read(args.ranking_diagnostics),
                                             read(args.ranking_gallery), files,
                                             training_overlap=args.training_overlap,
                                             overlap_evidence=evidence)
    if args.review_labels:
        report["gates"]["reviewLabels"] = validate(read(args.review_labels))
    if args.froc_input:
        if args.bootstrap_samples < 0:
            raise ValueError("bootstrap-samples cannot be negative")
        payload = read(args.froc_input)
        scans = payload["scans"] if isinstance(payload, dict) and "scans" in payload else payload
        report["gates"]["froc"] = evaluate(scans, bootstrap_samples=args.bootstrap_samples)
    if not report["gates"]:
        raise ValueError("at least one validation input is required")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"gates": sorted(report["gates"]), "clinicalEvaluation": False}, ensure_ascii=False))


if __name__ == "__main__":
    main()
