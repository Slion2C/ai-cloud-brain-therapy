"""Compare frozen rankers on a non-clinical SR suspicion-score proxy task."""

from __future__ import annotations

import argparse
import json
import re
from pathlib import Path


def rating(row):
    groups = row["selectedAnnotation"]["directSR"]
    if not groups:
        return None
    group = min(groups, key=lambda item: (item["srSOPInstanceUID"], item["groupIndex"]))
    values = group["fields"].get("Malignancy", [])
    if not values:
        return None
    scores = {int(match.group(1)) for value in values
              if (match := re.match(r"^([1-5]) out of 5", str(value["value"]))) is not None}
    return next(iter(scores)) if len(scores) == 1 else None


def group(score):
    if score is None or score == 3:
        return None
    return "high" if score >= 4 else "low"


def counts_at_k(order, labels, positive_group, k):
    eligible = [case_id for case_id in order if labels[case_id] is not None]
    selected = eligible[:k]
    positives = sum(labels[case_id] == positive_group for case_id in selected)
    total_positives = sum(labels[case_id] == positive_group for case_id in eligible)
    return positives, len(selected) - positives, total_positives - positives


def f_beta(tp, fp, fn, beta):
    denominator = (1 + beta * beta) * tp + beta * beta * fn + fp
    return (1 + beta * beta) * tp / denominator if denominator else None


def evaluate(manifest, diagnostics, *, k_values=(5, 10, 20)):
    by_case = {row["caseId"]: group(rating(row)) for row in manifest}
    if len(by_case) != len(manifest):
        raise ValueError("duplicate case ID")
    results = {}
    for split in ("development", "test"):
        selected_queries = [row for row in diagnostics["outcomes"] if row["partition"] == split]
        for scenario in ("shared_query", "source_attribute_query"):
            for k in k_values:
                totals = {method: [0, 0, 0] for method in ("image", "bge", "joint", "v4")}
                v4_available = 0
                eligible_count = 0
                excluded_count = 0
                for row in selected_queries:
                    query_group = by_case[row["queryCaseId"]]
                    if query_group is None:
                        excluded_count += 1
                        continue
                    orders = {"image": row["imageOrder"],
                              "bge": row["scenarios"][scenario]["bgeOrder"],
                              "joint": row["scenarios"][scenario]["jointOrder"]}
                    v4_order = row["scenarios"][scenario].get("v4Order")
                    if v4_order:
                        orders["v4"] = v4_order
                        v4_available += 1
                    pool = set(orders["image"])
                    if any(set(order) != pool for order in orders.values()):
                        raise ValueError("methods must share the same candidate pool")
                    if any(by_case[case_id] is None for case_id in pool):
                        # Neutral source scores are excluded from this binary proxy, not treated as negatives.
                        pass
                    if not any(by_case[case_id] == query_group for case_id in pool):
                        excluded_count += 1
                        continue
                    eligible_count += 1
                    for method, order in orders.items():
                        counts = counts_at_k(order, by_case, query_group, k)
                        for index, value in enumerate(counts):
                            totals[method][index] += value
                metrics = {}
                for method, (tp, fp, fn) in totals.items():
                    metrics[method] = {
                        "tp": tp, "fp": fp, "fn": fn,
                        "precision": tp / (tp + fp) if tp + fp else None,
                        "recallWithinImageTop50": tp / (tp + fn) if tp + fn else None,
                        "f1": f_beta(tp, fp, fn, 1),
                        "f2": f_beta(tp, fp, fn, 2),
                    }
                results[f"{split}:{scenario}:top{k}"] = {
                    "queries": eligible_count, "excludedQueries": excluded_count,
                    "v4QueriesWithExportedRanking": v4_available,
                    "v4Status": "AVAILABLE" if v4_available == eligible_count else "UNAVAILABLE_MISSING_STRUCTURED_RANKS",
                    "metrics": metrics,
                }
    return {"schema": "lesion-sr-suspicion-proxy-ranking-v1", "technicalOnly": True,
            "clinicalEvaluation": False,
            "label": "first deterministic source SR reader's malignancy suspicion score: high=4/5, low=1/2, neutral=3 excluded",
            "labelIsPathology": False,
            "candidatePool": "image-selected Top-50; all methods rerank the same pool",
            "metricDenominator": "eligible high/low candidates and relevant positives within image Top-50 only",
            "limitations": ["SR suspicion is not pathology or clinical relevance.",
                            "The source-attribute query contains other SR attributes, but not the malignancy score.",
                            "Selection by image Top-50 prevents whole-gallery retrieval claims.",
                            "Potential LIDC training overlap prevents independent model validation."],
            "results": results}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--diagnostics", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    manifest = json.loads(args.manifest.read_text(encoding="utf-8"))
    diagnostics = json.loads(args.diagnostics.read_text(encoding="utf-8"))
    report = evaluate(manifest, diagnostics)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({key: value for key, value in report["results"].items() if key.endswith("top5")}, ensure_ascii=False))


if __name__ == "__main__":
    main()
