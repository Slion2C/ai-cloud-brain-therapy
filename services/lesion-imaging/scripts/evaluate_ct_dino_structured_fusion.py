"""Evaluate development-selected CT-DINO plus structured lesion fusion.

This is a research-only proxy experiment. Structured fields are used only when
present; missing fields are excluded from that query/candidate channel rather
than treated as mismatches. The original image score remains active for every
query and the production index is never touched.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np

from scripts.compare_crop_pipelines import diameter
from scripts.evaluate_ct_dino_fusion import fixed_rows, normalize, zscore
from scripts.evaluate_multiview_embedding_ensemble import (
    METRICS, bootstrap_difference, pool_metrics, precision, sha256_file, summarize,
)
from scripts.evaluate_sr_proxy_ranking import group, rating
from scripts.train_encoder_adapter import _annotation


GRID = tuple((dino, attribute, size)
             for dino in (0.0, 0.25, 0.5, 0.75, 1.0)
             for attribute in (0.0, 0.25, 0.5, 0.75, 1.0)
             for size in (0.0, 0.25, 0.5, 0.75, 1.0))
FIELDS = ("texture", "sphericity", "calcification", "margin", "spiculation")


def attribute_scores(query, candidates):
    values = []
    available = []
    for candidate in candidates:
        known = [field for field in FIELDS if query[field] and candidate[field]]
        values.append(sum(query[field] == candidate[field] for field in known) / len(known)
                      if known else 0.0)
        available.append(bool(known))
    return np.asarray(values, dtype=np.float64), np.asarray(available, dtype=bool)


def masked_zscore(values, available):
    result = np.zeros(len(values), dtype=np.float64)
    if np.any(available):
        result[available] = zscore(np.asarray(values)[available])
    return result


def evaluate(rows, fov_rows, diagnostics, baseline, dino, selected_pos, weights):
    labels = {row["caseId"]: group(rating(row)) for row in rows}
    sizes = {row["caseId"]: diameter(row) for row in rows}
    annotations = {row["caseId"]: _annotation(row) for row in rows}
    by_id = {row["caseId"]: index for index, row in enumerate(rows)}
    gallery = [index for index, row in enumerate(rows) if row["partition"] == "gallery"]
    output = {"development": {}, "test": {}}
    dino_weight, attribute_weight, size_weight = weights
    for query in diagnostics["outcomes"]:
        partition = query["partition"]
        if partition not in output:
            raise ValueError("unknown query partition")
        query_id = query["queryCaseId"]
        target = labels.get(query_id)
        query_size = sizes.get(query_id)
        if target is None or query_size is None:
            continue
        qi = by_id[query_id]
        eligible = [index for index in gallery if labels[rows[index]["caseId"]] is not None]
        base_scores = baseline[eligible] @ baseline[qi]
        dino_scores = dino[[selected_pos[rows[index]["caseId"]] for index in eligible]] @ dino[selected_pos[query_id]]
        query_attributes = annotations[query_id]
        candidate_attributes = [annotations[rows[index]["caseId"]] for index in eligible]
        attr_values, attr_available = attribute_scores(query_attributes, candidate_attributes)
        size_values = np.asarray([
            -abs(sizes[rows[index]["caseId"]] - query_size)
            if sizes[rows[index]["caseId"]] is not None else 0.0 for index in eligible
        ], dtype=np.float64)
        size_available = np.asarray([sizes[rows[index]["caseId"]] is not None for index in eligible], dtype=bool)

        numerator = zscore(base_scores)
        denominator = np.ones(len(eligible), dtype=np.float64)
        if dino_weight:
            numerator += dino_weight * zscore(dino_scores)
            denominator += dino_weight
        if attribute_weight:
            numerator += attribute_weight * masked_zscore(attr_values, attr_available)
            denominator += attribute_weight * attr_available
        if size_weight:
            numerator += size_weight * masked_zscore(size_values, size_available)
            denominator += size_weight * size_available
        scores = numerator / np.maximum(denominator, 1e-8)
        order = np.argsort(-scores, kind="stable")
        full_order = [rows[eligible[position]]["caseId"] for position in order]
        pool = query["imageOrder"]
        if len(pool) != len(set(pool)) or not all(case_id in by_id for case_id in pool):
            raise ValueError("invalid fixed Top-50 pool")
        pool_set = set(pool)
        pool_order = [case_id for case_id in full_order if case_id in pool_set]
        metrics = pool_metrics(pool_order, labels, target)
        metrics["fullGalleryPrecisionAt5"] = precision(full_order, labels, target)
        size_order = [case_id for case_id in full_order
                      if sizes[case_id] is not None and abs(sizes[case_id] - query_size) <= 2.0]
        metrics["sizeControlledPrecisionAt5"] = precision(size_order, labels, target) if len(size_order) >= 5 else None
        output[partition][query_id] = metrics
    return output


def key(weights):
    return ",".join(f"{value:g}" for value in weights)


def run(args):
    rows = json.loads(args.manifest.read_text(encoding="utf-8"))
    fov_rows = json.loads(args.fov_manifest.read_text(encoding="utf-8"))
    diagnostics = json.loads(args.diagnostics.read_text(encoding="utf-8"))
    if not diagnostics.get("patientIsolationVerified") or len(diagnostics.get("outcomes", [])) != 145:
        raise ValueError("expected the frozen 145-query patient-isolated protocol")
    selected, selected_pos = fixed_rows(rows, fov_rows, diagnostics)
    baseline = normalize(np.load(args.baseline_embeddings, allow_pickle=False))
    dino = normalize(np.load(args.dino_embeddings, allow_pickle=False))
    if len(baseline) != len(rows) or len(dino) != len(selected):
        raise ValueError("embedding rows do not match frozen manifests")
    if args.split == "development":
        dev = {**diagnostics, "outcomes": [q for q in diagnostics["outcomes"]
                                             if q["partition"] == "development"]}
        grid = {key(weights): evaluate(rows, fov_rows, dev, baseline, dino, selected_pos, weights)["development"]
                for weights in GRID}
        baseline_result = grid[key((0.0, 0.0, 0.0))]
        feasible = [weights for weights in GRID if all(
            summarize(grid[key(weights)])[name]["mean"] is not None
            and summarize(baseline_result)[name]["mean"] is not None
            and summarize(grid[key(weights)])[name]["mean"] >= summarize(baseline_result)[name]["mean"] - 1e-12
            for name in METRICS)]
        selected_weights = max(feasible, key=lambda weights: (
            summarize(grid[key(weights)])["poolF2At5"]["mean"],
            summarize(grid[key(weights)])["fullGalleryPrecisionAt5"]["mean"],
            -sum(weights))) if feasible else (0.0, 0.0, 0.0)
        report = {"schema": "lesion-ct-dino-structured-fusion-v1", "technicalOnly": True,
                  "clinicalEvaluation": False, "clinicalUsePermitted": False,
                  "method": "dynamic-channel structured fusion of original image, CT-DINO, attributes, and diameter",
                  "selection": {"partition": "development", "grid": [list(weights) for weights in GRID],
                                "feasibleWeights": [list(weights) for weights in feasible],
                                "selectedWeights": list(selected_weights), "testUsedForSelection": False},
                  "developmentGrid": {key(weights): summarize(grid[key(weights)]) for weights in GRID},
                  "inputs": {"manifestSHA256": sha256_file(args.manifest),
                             "fovManifestSHA256": sha256_file(args.fov_manifest),
                             "baselineEmbeddingsSHA256": sha256_file(args.baseline_embeddings),
                             "dinoEmbeddingsSHA256": sha256_file(args.dino_embeddings),
                             "diagnosticsSHA256": sha256_file(args.diagnostics)},
                  "comparison": {"baseline": summarize(baseline_result),
                                 "selected": summarize(grid[key(selected_weights)]),
                                 "selectedMinusBaseline": {name: bootstrap_difference(
                                     baseline_result, grid[key(selected_weights)], name,
                                     args.bootstrap_samples, args.seed) for name in METRICS}},
                  "limitations": ["Source SR labels are a technical proxy, not pathology or clinical relevance.",
                                  "The structured channels use dataset annotations as a research proxy and are not a substitute for physician-confirmed attributes.",
                                  "No production model, index, gateway, or doctor-facing result was modified."]}
        args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print(json.dumps({"selectedWeights": list(selected_weights), "feasibleCount": len(feasible),
                          "comparison": report["comparison"]}, ensure_ascii=False, indent=2))
        return report

    selection = json.loads(args.selection.read_text(encoding="utf-8"))
    selected_weights = tuple(float(value) for value in selection["selection"]["selectedWeights"])
    if not selection["selection"]["feasibleWeights"]:
        raise ValueError("development found no no-regression structured fusion")
    if list(selected_weights) not in selection["selection"]["feasibleWeights"]:
        raise ValueError("selected test weights are not in the frozen development feasible set")
    test = {**diagnostics, "outcomes": [q for q in diagnostics["outcomes"] if q["partition"] == "test"]}
    candidate = evaluate(rows, fov_rows, test, baseline, dino, selected_pos, selected_weights)["test"]
    baseline_result = evaluate(rows, fov_rows, test, baseline, dino, selected_pos, (0.0, 0.0, 0.0))["test"]
    report = {"schema": "lesion-ct-dino-structured-fusion-v1", "technicalOnly": True,
              "clinicalEvaluation": False, "clinicalUsePermitted": False,
              "method": "frozen development-selected dynamic-channel structured fusion",
              "selection": {"partition": "development", "selectedWeights": list(selected_weights),
                            "testUsedForSelection": False},
              "comparison": {"baseline": summarize(baseline_result), "selected": summarize(candidate),
                             "selectedMinusBaseline": {name: bootstrap_difference(
                                 baseline_result, candidate, name, args.bootstrap_samples, args.seed)
                                 for name in METRICS}},
              "limitations": ["Source SR labels are a technical proxy, not pathology or clinical relevance.",
                              "This is one locked test execution after development selection.",
                              "No production model, index, gateway, or doctor-facing result was modified."]}
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"selectedWeights": list(selected_weights), "comparison": report["comparison"]},
                     ensure_ascii=False, indent=2))
    return report


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--fov-manifest", type=Path, required=True)
    parser.add_argument("--baseline-embeddings", type=Path, required=True)
    parser.add_argument("--dino-embeddings", type=Path, required=True)
    parser.add_argument("--diagnostics", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--split", choices=("development", "test"), required=True)
    parser.add_argument("--selection", type=Path)
    parser.add_argument("--bootstrap-samples", type=int, default=2000)
    parser.add_argument("--seed", type=int, default=20261006)
    args = parser.parse_args()
    if args.bootstrap_samples < 100:
        parser.error("bootstrap-samples must be at least 100")
    if args.split == "test" and not args.selection:
        parser.error("test requires frozen development selection")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    run(args)


if __name__ == "__main__":
    main()
