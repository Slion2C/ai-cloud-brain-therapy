"""Train and evaluate a development-only logistic lesion fusion model."""
import argparse
import json
from pathlib import Path

import numpy as np

from lesion.learned_fusion import (FEATURE_SETS, LearnedFusion,
                                   feature_matrix, revision_for)
from train_encoder_adapter import _compatible, _annotation, load_records
from evaluate_encoder_adapter import normalize, transform, evaluate


CANDIDATE_POOL_SIZE = 50


def build_features(records, matrix_base, matrix_adapter, query_indices, gallery_indices,
                   feature_names):
    features, labels = [], []
    attrs = [_annotation(row) for row in records]
    gallery_attrs = [attrs[i] for i in gallery_indices]
    gallery_rows = [records[i] for i in gallery_indices]
    for query_index in query_indices:
        base_scores = matrix_base[query_index] @ matrix_base[gallery_indices].T
        adapter_scores = matrix_adapter[query_index] @ matrix_adapter[gallery_indices].T
        order = np.argsort(-adapter_scores, kind="stable")
        pool = order[:CANDIDATE_POOL_SIZE]
        gap = float(adapter_scores[order[0]] - adapter_scores[order[1]]) if len(order) > 1 else 0.0
        query_attrs = attrs[query_index]
        query_row = {**records[query_index], "morphology": {
            "margin": query_attrs["margin"], "density": query_attrs["texture"],
            "shape": query_attrs["sphericity"]}, "sizeMm": query_attrs["diameterMm"]}
        rows = feature_matrix(query_row, [gallery_rows[i] for i in pool],
                              base_scores[pool], adapter_scores[pool], gap, feature_names)
        features.append(rows)
        labels.append(np.asarray([_compatible(query_attrs, gallery_attrs[i]) for i in pool], dtype=np.float32))
    return np.concatenate(features), np.concatenate(labels)


def fit_logistic(features, labels, epochs=400, learning_rate=.08):
    mean = features.mean(axis=0)
    scale = features.std(axis=0)
    scale[scale < 1e-6] = 1.0
    x = (features - mean) / scale
    positive = max(float(labels.sum()), 1.0)
    negative = max(float(len(labels) - labels.sum()), 1.0)
    positive_weight = min(30.0, negative / positive)
    sample_weight = np.where(labels > .5, positive_weight, 1.0).astype(np.float32)
    weights = np.zeros(x.shape[1], dtype=np.float32)
    bias = 0.0
    for _ in range(epochs):
        logits = np.clip(x @ weights + bias, -30, 30)
        probability = 1.0 / (1.0 + np.exp(-logits))
        gradient = sample_weight * (probability - labels)
        weights -= learning_rate * (x.T @ gradient / len(labels) + 1e-3 * weights)
        bias -= learning_rate * float(gradient.mean())
    return mean, scale, weights, bias


def rank_metrics(model, records, base, adapted, queries, gallery):
    attrs = [_annotation(row) for row in records]
    output = {"1": [], "5": [], "10": []}
    agreements = {"1": [], "5": [], "10": []}
    for query_index in queries:
        base_scores = base[query_index] @ base[gallery].T
        adapter_scores = adapted[query_index] @ adapted[gallery].T
        order = np.argsort(-adapter_scores, kind="stable")
        pool = order[:CANDIDATE_POOL_SIZE]
        gap = float(adapter_scores[order[0]] - adapter_scores[order[1]]) if len(order) > 1 else 0.0
        query_attrs = attrs[query_index]
        query_row = {**records[query_index], "morphology": {
            "margin": query_attrs["margin"], "density": query_attrs["texture"],
            "shape": query_attrs["sphericity"]}, "sizeMm": query_attrs["diameterMm"]}
        rows = [records[gallery[i]] for i in pool]
        features = feature_matrix(query_row, rows, base_scores[pool], adapter_scores[pool], gap,
                                  model.feature_names)
        ranking = np.argsort(-model.predict(features), kind="stable")
        compatible = np.asarray([_compatible(query_attrs, attrs[gallery[i]]) for i in pool])
        for k in (1, 5, 10):
            selected = ranking[:k]
            output[str(k)].append(float(compatible[selected].any()))
            agreements[str(k)].append(float(np.mean([
                sum(bool(query_attrs[field]) and query_attrs[field] == attrs[gallery[i]][field]
                    for field in ("texture", "sphericity", "calcification", "margin", "spiculation")) / 5
                for i in selected])))
    return {str(k): {"proxyHitRate": float(np.mean(output[str(k)])),
                     "meanAttributeAgreement": float(np.mean(agreements[str(k)]))}
            for k in (1, 5, 10)}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--embeddings", required=True)
    parser.add_argument("--metadata", required=True)
    parser.add_argument("--adapter", required=True)
    parser.add_argument("--output-model", required=True)
    parser.add_argument("--output-report", required=True)
    parser.add_argument("--feature-set", choices=sorted(FEATURE_SETS), default="strict-image",
                        help="strict-image excludes source-attribute features from proxy evaluation")
    parser.add_argument("--allow-circular-proxy", action="store_true",
                        help="explicitly allow the original attribute-derived proxy feature set")
    args = parser.parse_args()
    records = load_records(args.metadata)
    raw = np.load(args.embeddings, allow_pickle=False)
    base = normalize(raw)
    adapted = transform(raw, args.adapter)
    gallery = [i for i, row in enumerate(records) if row.get("partition") == "gallery"]
    development = [i for i, row in enumerate(records) if row.get("partition") == "development"]
    test = [i for i, row in enumerate(records) if row.get("partition") == "test"]
    feature_names = tuple(FEATURE_SETS[args.feature_set])
    if args.feature_set == "full-proxy" and not args.allow_circular_proxy:
        raise SystemExit("full-proxy uses source attributes to construct its proxy label; pass --allow-circular-proxy only for an explicitly invalid circular baseline")
    features, labels = build_features(records, base, adapted, development, gallery, feature_names)
    mean, scale, weights, bias = fit_logistic(features, labels)
    with np.load(args.adapter, allow_pickle=False) as payload:
        base_revision = str(np.asarray(payload["baseRevision"]).reshape(()))
        adapter_revision = str(np.asarray(payload["adapterRevision"]).reshape(()))
    revision = revision_for(weights, bias, base_revision, adapter_revision, feature_names)
    model = LearnedFusion(mean, scale, weights, bias, revision, base_revision, adapter_revision,
                          feature_names)
    output = Path(args.output_model)
    output.parent.mkdir(parents=True, exist_ok=True)
    np.savez_compressed(output, mean=mean, scale=scale, weights=weights, bias=np.float32(bias),
                        revision=np.asarray(revision), baseEncoderRevision=np.asarray(base_revision),
                        adapterRevision=np.asarray(adapter_revision),
                        featureNames=np.asarray(feature_names))
    report = {
        "schema": "lesion-learned-fusion-v1",
        "technicalOnly": True,
        "features": feature_names,
        "featureSet": args.feature_set,
        "proxyLabelFeatureLeakage": args.feature_set == "full-proxy",
        "evaluationValidity": "CIRCULAR_PROXY_INVALID" if args.feature_set == "full-proxy" else "STRICT_IMAGE_FEATURES",
        "trainingPartition": "development",
        "testUsedForTraining": False,
        "trainQueries": len(development),
        "trainPairs": int(len(labels)),
        "positivePairs": int(labels.sum()),
        "candidatePoolSize": CANDIDATE_POOL_SIZE,
        "fusionRevision": revision,
        "baseEncoderRevision": base_revision,
        "adapterRevision": adapter_revision,
        "systems": {
            "learnedFusion": {
                "development": rank_metrics(model, records, base, adapted, development, gallery),
                "test": rank_metrics(model, records, base, adapted, test, gallery),
            },
            "adapter": {
                "development": evaluate(adapted[development], adapted[gallery], development, gallery, records, (1, 5, 10)),
                "test": evaluate(adapted[test], adapted[gallery], test, gallery, records, (1, 5, 10)),
            },
        },
        "clinicalRelevanceLabelsUsed": False,
    }
    Path(args.output_report).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False))


if __name__ == "__main__":
    main()
