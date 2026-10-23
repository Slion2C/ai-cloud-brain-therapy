"""Train or apply a development-only image-score learned reranker.

The reranker uses only frozen image similarities and ranks. It is trained on
the development split from the fixed original image Top-50 pool, then can be
applied once to the untouched test split. It never reads source attributes as
features and never changes a production encoder or index.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path

import numpy as np

from scripts.evaluate_ct_dino_fusion import fixed_rows, normalize
from scripts.evaluate_multiview_embedding_ensemble import (
    METRICS, bootstrap_difference, f_beta, pool_metrics, precision, sha256_file,
    summarize,
)
from scripts.evaluate_sr_proxy_ranking import group, rating
from scripts.compare_crop_pipelines import diameter


FEATURE_NAMES = (
    "baselineZ",
    "dinoZ",
    "baselineRankScore",
    "dinoRankScore",
    "rankAgreement",
    "scoreAgreement",
    "baselineTopGap",
    "dinoTopGap",
)


def zscore(values):
    values = np.asarray(values, dtype=np.float64)
    return (values - values.mean()) / max(float(values.std()), 1e-8)


def rank_score(values):
    order = np.argsort(-values, kind="stable")
    ranks = np.empty(len(values), dtype=np.float64)
    ranks[order] = np.arange(len(values), dtype=np.float64)
    return 1.0 - ranks / max(1, len(values) - 1)


def query_gap(values):
    ordered = np.sort(np.asarray(values, dtype=np.float64))[::-1]
    return float(ordered[0] - ordered[1]) if len(ordered) > 1 else 0.0


def feature_matrix(base_scores, dino_scores, positions):
    base_scores = np.asarray(base_scores, dtype=np.float64)
    dino_scores = np.asarray(dino_scores, dtype=np.float64)
    if base_scores.shape != dino_scores.shape:
        raise ValueError("baseline and DINO score shapes differ")
    base_z, dino_z = zscore(base_scores), zscore(dino_scores)
    base_rank, dino_rank = rank_score(base_scores), rank_score(dino_scores)
    all_features = np.column_stack((
        base_z, dino_z, base_rank, dino_rank,
        1.0 - np.abs(base_rank - dino_rank),
        1.0 - np.abs(base_z - dino_z) / max(float(np.max(np.abs(base_z - dino_z))), 1.0),
        np.full(len(base_scores), query_gap(base_scores)),
        np.full(len(dino_scores), query_gap(dino_scores)),
    ))
    return all_features[np.asarray(positions, dtype=np.int64)]


def fit_logistic(features, labels, epochs=600, learning_rate=0.05):
    features = np.asarray(features, dtype=np.float64)
    labels = np.asarray(labels, dtype=np.float64)
    if features.ndim != 2 or features.shape[1] != len(FEATURE_NAMES) or len(features) != len(labels):
        raise ValueError("invalid learned-reranker training matrix")
    if len(labels) < 100 or not np.any(labels > 0.5) or not np.any(labels <= 0.5):
        raise ValueError("development pairs do not contain both classes")
    mean = features.mean(axis=0)
    scale = features.std(axis=0)
    scale[scale < 1e-6] = 1.0
    x = (features - mean) / scale
    positive = max(float(labels.sum()), 1.0)
    negative = max(float(len(labels) - labels.sum()), 1.0)
    positive_weight = min(20.0, negative / positive)
    sample_weight = np.where(labels > 0.5, positive_weight, 1.0)
    weights = np.zeros(x.shape[1], dtype=np.float64)
    bias = 0.0
    for _ in range(epochs):
        logits = np.clip(x @ weights + bias, -30, 30)
        probability = 1.0 / (1.0 + np.exp(-logits))
        gradient = sample_weight * (probability - labels)
        weights -= learning_rate * (x.T @ gradient / len(labels) + 1e-3 * weights)
        bias -= learning_rate * float(gradient.mean())
    return mean.astype(np.float32), scale.astype(np.float32), weights.astype(np.float32), float(bias)


def predict(features, model):
    mean, scale, weights, bias = model
    logits = ((np.asarray(features, dtype=np.float32) - mean) / scale) @ weights + bias
    logits = np.clip(logits, -60, 60)
    return 1.0 / (1.0 + np.exp(-logits))


def load_model(path):
    with np.load(path, allow_pickle=False) as payload:
        names = tuple(str(value) for value in payload["featureNames"])
        if names != FEATURE_NAMES:
            raise ValueError("learned reranker feature revision differs")
        return (payload["mean"], payload["scale"], payload["weights"],
                float(np.asarray(payload["bias"]).reshape(())))


def state(rows, query, labels, baseline, dino, selected_pos):
    by_id = {row["caseId"]: index for index, row in enumerate(rows)}
    gallery = [index for index, row in enumerate(rows)
               if row["partition"] == "gallery" and labels[row["caseId"]] is not None]
    qi = by_id[query["queryCaseId"]]
    qpos = selected_pos[query["queryCaseId"]]
    base_scores = baseline[gallery] @ baseline[qi]
    dino_scores = dino[[selected_pos[rows[index]["caseId"]] for index in gallery]] @ dino[qpos]
    pool = query["imageOrder"]
    if len(pool) != len(set(pool)) or not all(case_id in by_id for case_id in pool):
        raise ValueError("invalid fixed Top-50 pool")
    pool_set = set(pool)
    positions = [position for position, index in enumerate(gallery)
                 if rows[index]["caseId"] in pool_set]
    return by_id, gallery, base_scores, dino_scores, positions


def baseline_order(rows, gallery, scores):
    order = np.argsort(-scores, kind="stable")
    return [rows[gallery[position]]["caseId"] for position in order]


def rerank_order(rows, gallery, base_scores, dino_scores, positions, model):
    features = feature_matrix(base_scores, dino_scores, positions)
    predicted = predict(features, model)
    ranked_pool = [positions[position] for position in np.argsort(-predicted, kind="stable")]
    base = baseline_order(rows, gallery, base_scores)
    pool_ids = {rows[gallery[position]]["caseId"] for position in positions}
    pool_order = [rows[gallery[position]]["caseId"] for position in ranked_pool]
    return pool_order + [case_id for case_id in base if case_id not in pool_ids]


def evaluate(rows, diagnostics, baseline, dino, selected_pos, model):
    labels = {row["caseId"]: group(rating(row)) for row in rows}
    sizes = {row["caseId"]: diameter(row) for row in rows}
    output = {"development": {}, "test": {}}
    for query in diagnostics["outcomes"]:
        if query["partition"] not in output:
            raise ValueError("unknown query partition")
        target = labels.get(query["queryCaseId"])
        query_size = sizes.get(query["queryCaseId"])
        if target is None or query_size is None:
            continue
        _, gallery, base_scores, dino_scores, positions = state(
            rows, query, labels, baseline, dino, selected_pos)
        full_order = rerank_order(rows, gallery, base_scores, dino_scores, positions, model)
        pool_ids = {case_id for case_id in query["imageOrder"]}
        pool_order = [case_id for case_id in full_order if case_id in pool_ids]
        metrics = pool_metrics(pool_order, labels, target)
        metrics["fullGalleryPrecisionAt5"] = precision(full_order, labels, target)
        size_order = [case_id for case_id in full_order
                      if sizes[case_id] is not None and abs(sizes[case_id] - query_size) <= 2.0]
        metrics["sizeControlledPrecisionAt5"] = precision(size_order, labels, target) if len(size_order) >= 5 else None
        output[query["partition"]][query["queryCaseId"]] = metrics
    return output


def build_training_data(rows, diagnostics, baseline, dino, selected_pos):
    labels = {row["caseId"]: group(rating(row)) for row in rows}
    features, targets = [], []
    for query in diagnostics["outcomes"]:
        if query["partition"] != "development" or labels.get(query["queryCaseId"]) is None:
            continue
        _, gallery, base_scores, dino_scores, positions = state(
            rows, query, labels, baseline, dino, selected_pos)
        candidate_ids = [rows[gallery[position]]["caseId"] for position in positions]
        known = [position for position, case_id in zip(positions, candidate_ids)
                 if labels[case_id] is not None]
        features.append(feature_matrix(base_scores, dino_scores, known))
        targets.extend(float(labels[rows[gallery[position]]["caseId"]] == labels[query["queryCaseId"]])
                       for position in known)
    if not features:
        raise ValueError("no development candidates available for learned reranker")
    return np.concatenate(features), np.asarray(targets, dtype=np.float32)


def baseline_evaluate(rows, diagnostics, baseline, selected_pos):
    labels = {row["caseId"]: group(rating(row)) for row in rows}
    sizes = {row["caseId"]: diameter(row) for row in rows}
    output = {"development": {}, "test": {}}
    by_id = {row["caseId"]: index for index, row in enumerate(rows)}
    gallery = [index for index, row in enumerate(rows)
               if row["partition"] == "gallery" and labels[row["caseId"]] is not None]
    for query in diagnostics["outcomes"]:
        target = labels.get(query["queryCaseId"])
        query_size = sizes.get(query["queryCaseId"])
        if target is None or query_size is None:
            continue
        qi = by_id[query["queryCaseId"]]
        scores = baseline[gallery] @ baseline[qi]
        full_order = baseline_order(rows, gallery, scores)
        pool_ids = set(query["imageOrder"])
        pool_order = [case_id for case_id in full_order if case_id in pool_ids]
        metrics = pool_metrics(pool_order, labels, target)
        metrics["fullGalleryPrecisionAt5"] = precision(full_order, labels, target)
        size_order = [case_id for case_id in full_order
                      if sizes[case_id] is not None and abs(sizes[case_id] - query_size) <= 2.0]
        metrics["sizeControlledPrecisionAt5"] = precision(size_order, labels, target) if len(size_order) >= 5 else None
        output[query["partition"]][query["queryCaseId"]] = metrics
    return output


def run(args):
    manifest_rows = json.loads(args.manifest.read_text(encoding="utf-8"))
    fov_rows = json.loads(args.fov_manifest.read_text(encoding="utf-8"))
    diagnostics = json.loads(args.diagnostics.read_text(encoding="utf-8"))
    if not diagnostics.get("patientIsolationVerified") or len(diagnostics.get("outcomes", [])) != 145:
        raise ValueError("expected the frozen 145-query patient-isolated protocol")
    selected, selected_pos = fixed_rows(manifest_rows, fov_rows, diagnostics)
    # Keep proxy labels and diameters from the original manifest; the FOV
    # manifest is used only to validate identity and index positions.
    rows = manifest_rows
    baseline = normalize(np.load(args.baseline_embeddings, allow_pickle=False))
    dino = normalize(np.load(args.dino_embeddings, allow_pickle=False))
    if len(baseline) != len(manifest_rows) or len(dino) != len(selected):
        raise ValueError("embedding rows do not match frozen manifests")

    if args.model:
        if args.split != "test":
            raise ValueError("--model is only for the locked test application")
        model = load_model(args.model)
        model_meta = json.loads(args.model_meta.read_text(encoding="utf-8")) if args.model_meta else {}
        if not model_meta.get("developmentEligible"):
            raise ValueError("development did not establish a no-regression learned model")
    else:
        if args.split != "development" or not args.output_model:
            raise ValueError("development fitting requires --output-model")
        features, targets = build_training_data(rows, diagnostics, baseline, dino, selected_pos)
        model = fit_logistic(features, targets)
        dev_all = {**diagnostics, "outcomes": [q for q in diagnostics["outcomes"] if q["partition"] == "development"]}
        provisional = evaluate(rows, dev_all, baseline, dino, selected_pos, model)
        base_dev = baseline_evaluate(rows, dev_all, baseline, selected_pos)["development"]
        learned_dev = provisional["development"]
        feasible = all(
            summarize(learned_dev)[name]["mean"] is not None
            and summarize(base_dev)[name]["mean"] is not None
            and summarize(learned_dev)[name]["mean"] >= summarize(base_dev)[name]["mean"] - 1e-12
            for name in METRICS
        )
        revision = hashlib.sha256(b"".join(np.asarray(value).tobytes() for value in model[:3]) +
                                  np.float32(model[3]).tobytes()).hexdigest()[:16]
        np.savez_compressed(args.output_model, mean=model[0], scale=model[1], weights=model[2],
                            bias=np.float32(model[3]), featureNames=np.asarray(FEATURE_NAMES),
                            revision=np.asarray(revision), developmentEligible=np.asarray(feasible))
        model_meta = {"schema": "lesion-ct-dino-learned-reranker-v1", "revision": revision,
                      "features": FEATURE_NAMES, "developmentEligible": feasible,
                      "trainPairs": len(targets), "positivePairs": int(targets.sum()),
                      "trainingPartition": "development", "testUsedForTraining": False,
                      "baselineMean": summarize(base_dev), "learnedMean": summarize(learned_dev)}
        args.model_meta.write_text(json.dumps(model_meta, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    selected_diagnostics = {**diagnostics, "outcomes": [q for q in diagnostics["outcomes"]
                                                         if q["partition"] == args.split]}
    candidate = evaluate(rows, selected_diagnostics, baseline, dino, selected_pos, model)[args.split]
    baseline_result = baseline_evaluate(rows, selected_diagnostics, baseline, selected_pos)[args.split]
    report = {"schema": "lesion-ct-dino-learned-reranker-v1", "technicalOnly": True,
              "clinicalEvaluation": False, "clinicalUsePermitted": False,
              "method": "development-trained logistic reranker over frozen baseline/DINO image scores and rank agreement",
              "selection": {"partition": "development", "testUsedForSelection": False,
                            "candidatePool": "fixed original image Top-50; reranking only",
                            "model": model_meta},
              "counts": {"lesions": len(rows), "galleryLesions": sum(row["partition"] == "gallery" for row in rows),
                         "queries": len(selected_diagnostics["outcomes"])},
              "inputs": {"manifestSHA256": sha256_file(args.manifest),
                         "fovManifestSHA256": sha256_file(args.fov_manifest),
                         "baselineEmbeddingsSHA256": sha256_file(args.baseline_embeddings),
                         "dinoEmbeddingsSHA256": sha256_file(args.dino_embeddings),
                         "diagnosticsSHA256": sha256_file(args.diagnostics)},
              "comparison": {"baseline": summarize(baseline_result), "learned": summarize(candidate),
                             "learnedMinusBaseline": {name: bootstrap_difference(
                                 baseline_result, candidate, name, args.bootstrap_samples, args.seed)
                                 for name in METRICS}},
              "limitations": ["Source SR suspicion is a technical proxy, not clinical relevance or pathology truth.",
                              "The reranker cannot claim whole-gallery recall because it only reranks the fixed image Top-50.",
                              "No production model, active index, gateway, or doctor-facing result was modified."]}
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"split": args.split, "comparison": report["comparison"]}, ensure_ascii=False, indent=2))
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
    parser.add_argument("--output-model", type=Path)
    parser.add_argument("--model", type=Path)
    parser.add_argument("--model-meta", type=Path)
    parser.add_argument("--bootstrap-samples", type=int, default=2000)
    parser.add_argument("--seed", type=int, default=20261006)
    args = parser.parse_args()
    if args.bootstrap_samples < 100:
        parser.error("bootstrap-samples must be at least 100")
    if args.split == "test" and (not args.model or not args.model_meta):
        parser.error("test requires a frozen model and model metadata")
    if args.split == "development" and (not args.output_model or not args.model_meta):
        parser.error("development requires --output-model and --model-meta")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    if args.output_model:
        args.output_model.parent.mkdir(parents=True, exist_ok=True)
    if args.model_meta:
        args.model_meta.parent.mkdir(parents=True, exist_ok=True)
    run(args)


if __name__ == "__main__":
    main()
