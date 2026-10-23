"""Research-only score fusion of the original encoder and CT-DINO embeddings.

The encoders have different dimensions, so their per-query cosine scores are
standardized independently before a development-only fusion weight is chosen.
No production index or model is changed.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path

import numpy as np

from scripts.evaluate_multiview_embedding_ensemble import (
    METRICS, bootstrap_difference, f_beta, mean, pool_metrics, precision,
    sha256_file, summarize,
)
from scripts.evaluate_sr_proxy_ranking import group, rating
from scripts.compare_crop_pipelines import diameter


GRID = tuple(np.linspace(0.0, 1.0, 11).round(2))


def normalize(rows):
    rows = np.asarray(rows, dtype=np.float32)
    norms = np.linalg.norm(rows, axis=1, keepdims=True)
    if rows.ndim != 2 or not np.isfinite(rows).all() or np.any(norms < 1e-12):
        raise ValueError("embeddings must be finite, two-dimensional, and nonzero")
    return rows / norms


def fixed_rows(manifest, fov_manifest, diagnostics):
    if len(manifest) != len(fov_manifest):
        raise ValueError("manifests differ in length")
    keys = ("caseId", "subjectId", "evidenceId", "partition", "box", "spacing")
    for position, (left, right) in enumerate(zip(manifest, fov_manifest)):
        if any(left.get(key) != right.get(key) for key in keys):
            raise ValueError(f"manifest mismatch at row {position}")
    query_ids = {item["queryCaseId"] for item in diagnostics["outcomes"]}
    selected = [i for i, row in enumerate(fov_manifest)
                if row["partition"] == "gallery" or row["caseId"] in query_ids]
    if len(selected) != sum(row["partition"] == "gallery" for row in fov_manifest) + len(query_ids):
        raise ValueError("fixed gallery/query selection is incomplete")
    return selected, {fov_manifest[i]["caseId"]: n for n, i in enumerate(selected)}


def zscore(scores):
    scores = np.asarray(scores, dtype=np.float64)
    return (scores - scores.mean()) / max(float(scores.std()), 1e-8)


def evaluate(rows, diagnostics, baseline, dino, selected, alpha, tolerance_mm):
    by_id = {row["caseId"]: i for i, row in enumerate(rows)}
    selected_pos = {rows[i]["caseId"]: n for n, i in enumerate(selected)}
    labels = {row["caseId"]: group(rating(row)) for row in rows}
    sizes = {row["caseId"]: diameter(row) for row in rows}
    gallery = [i for i, row in enumerate(rows) if row["partition"] == "gallery"]
    eligible = [i for i in gallery if labels[rows[i]["caseId"]] is not None]
    output = {"development": {}, "test": {}}
    for query in diagnostics["outcomes"]:
        qi = by_id[query["queryCaseId"]]
        partition = query["partition"]
        if partition not in output or rows[qi]["subjectId"] != query["querySubjectId"]:
            raise ValueError("query identity or partition mismatch")
        target = labels[query["queryCaseId"]]
        query_size = sizes[query["queryCaseId"]]
        if target is None or query_size is None:
            continue
        qpos = selected_pos[query["queryCaseId"]]
        gallery_positions = [selected_pos[rows[i]["caseId"]] for i in eligible]
        base_scores = baseline[eligible] @ baseline[qi]
        dino_scores = dino[gallery_positions] @ dino[qpos]
        scores = (1.0 - alpha) * zscore(base_scores) + alpha * zscore(dino_scores)
        order_positions = np.argsort(-scores, kind="stable")
        full_order = [rows[eligible[pos]]["caseId"] for pos in order_positions]
        pool = query["imageOrder"]
        if len(pool) != len(set(pool)) or not all(case_id in by_id for case_id in pool):
            raise ValueError("invalid fixed Top-50 pool")
        pool_set = set(pool)
        pool_order = [case_id for case_id in full_order if case_id in pool_set]
        metrics = pool_metrics(pool_order, labels, target)
        metrics["fullGalleryPrecisionAt5"] = precision(full_order, labels, target)
        size_order = [case_id for case_id in full_order
                      if sizes[case_id] is not None and abs(sizes[case_id] - query_size) <= tolerance_mm]
        metrics["sizeControlledPrecisionAt5"] = precision(size_order, labels, target) if len(size_order) >= 5 else None
        output[partition][query["queryCaseId"]] = metrics
    return output


def run(args):
    rows = json.loads(args.manifest.read_text(encoding="utf-8"))
    fov_rows = json.loads(args.fov_manifest.read_text(encoding="utf-8"))
    diagnostics = json.loads(args.diagnostics.read_text(encoding="utf-8"))
    if not diagnostics.get("patientIsolationVerified") or not 1 <= len(diagnostics["outcomes"]) <= 500:
        raise ValueError("expected a bounded patient-isolated query diagnostics file")
    selected, _ = fixed_rows(rows, fov_rows, diagnostics)
    baseline = normalize(np.load(args.baseline_embeddings, allow_pickle=False))
    dino = normalize(np.load(args.dino_embeddings, allow_pickle=False))
    if len(baseline) != len(rows) or len(dino) != len(selected):
        raise ValueError("embedding rows do not match manifests")
    score_diagnostics = {**diagnostics, "outcomes": [query for query in diagnostics["outcomes"]
                                                   if args.split == "all" or query["partition"] == args.split]}
    weights = (0.0, args.fixed_alpha) if args.split == "test" else GRID
    alternatives = {alpha: evaluate(rows, score_diagnostics, baseline, dino, selected, alpha, args.tolerance_mm)
                    for alpha in weights}

    if args.split == "test":
        selected_alpha = args.fixed_alpha
        development_grid = {}
        feasible = None
    else:
        development_grid = {str(alpha): summarize(alternatives[alpha]["development"]) for alpha in GRID}
        baseline_dev = development_grid["0.0"]
        feasible = [alpha for alpha in GRID if all(
            development_grid[str(alpha)][name]["mean"] is not None
            and baseline_dev[name]["mean"] is not None
            and development_grid[str(alpha)][name]["mean"] >= baseline_dev[name]["mean"] - 1e-12
            for name in METRICS)]
        selected_alpha = max(feasible, key=lambda alpha: (
            development_grid[str(alpha)]["poolF2At5"]["mean"],
            development_grid[str(alpha)]["fullGalleryPrecisionAt5"]["mean"], -alpha))
    baseline_result = alternatives[0.0]
    chosen = alternatives[selected_alpha]
    report = {
        "schema": "lesion-ct-dino-score-fusion-v1", "technicalOnly": True,
        "clinicalEvaluation": False, "clinicalUsePermitted": False,
        "method": "per-query z-score cosine fusion of original MedImageInsight and CT-DINO",
        "selection": {"partition": "development" if args.split != "test" else "fixed prior development choice",
                      "objective": "five development metrics no worse than baseline, then maximize pool F2@5 and full-gallery P@5",
                      "grid": list(GRID), "feasibleDinoWeights": feasible,
                      "selectedDinoWeight": selected_alpha, "testUsedForSelection": False},
        "counts": {"lesions": len(rows), "galleryLesions": sum(row["partition"] == "gallery" for row in rows),
                   "fixedQueries": len(diagnostics["outcomes"])},
        "inputs": {"manifestSHA256": sha256_file(args.manifest), "fovManifestSHA256": sha256_file(args.fov_manifest),
                   "baselineEmbeddingsSHA256": sha256_file(args.baseline_embeddings),
                   "dinoEmbeddingsSHA256": sha256_file(args.dino_embeddings),
                   "diagnosticsSHA256": sha256_file(args.diagnostics)},
        "developmentGrid": development_grid,
        "comparison": {},
        "limitations": ["Source SR label is a technical proxy, not clinical relevance or pathology truth.",
                        "The same original fixed query protocol is used; this is not a new independent holdout.",
                        "Score fusion does not repair a weak full-gallery CT representation automatically.",
                        "No active model or FAISS index was modified."],
    }
    partitions = (args.split,) if args.split != "all" else ("development", "test")
    for partition in partitions:
        report["comparison"][partition] = {
            "baseline": summarize(baseline_result[partition]),
            "fused": summarize(chosen[partition]),
            "fusedMinusBaseline": {name: bootstrap_difference(
                baseline_result[partition], chosen[partition], name, args.bootstrap_samples, args.seed)
                for name in METRICS},
        }
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return report


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--fov-manifest", type=Path, required=True)
    parser.add_argument("--baseline-embeddings", type=Path, required=True)
    parser.add_argument("--dino-embeddings", type=Path, required=True)
    parser.add_argument("--diagnostics", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--tolerance-mm", type=float, default=2.0)
    parser.add_argument("--bootstrap-samples", type=int, default=2000)
    parser.add_argument("--seed", type=int, default=20261006)
    parser.add_argument("--split", choices=("development", "test", "all"), default="all")
    parser.add_argument("--fixed-alpha", type=float)
    args = parser.parse_args()
    if not 0 < args.tolerance_mm <= 10 or args.bootstrap_samples < 100:
        parser.error("invalid tolerance-mm or bootstrap-samples")
    if args.split == "test" and args.fixed_alpha not in GRID:
        parser.error("test split requires a fixed-alpha from the development grid")
    report = run(args)
    print(json.dumps({"selectedDinoWeight": report["selection"]["selectedDinoWeight"],
                      "comparison": report["comparison"]}, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
