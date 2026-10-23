"""Compare frozen and adapted lesion embeddings on locked technical partitions.

The labels here are source annotation attributes only. The output is a
technical proxy report and must not be described as clinical retrieval recall.
"""
import argparse
import json
from pathlib import Path

import numpy as np

from train_encoder_adapter import _annotation, _compatible, load_records


def normalize(rows):
    rows = np.asarray(rows, dtype=np.float32)
    return rows / np.maximum(np.linalg.norm(rows, axis=1, keepdims=True), 1e-12)


def transform(rows, adapter_path):
    with np.load(adapter_path, allow_pickle=False) as payload:
        left, right = payload["left"], payload["right"]
        scale = float(np.asarray(payload["scale"]).reshape(()))
    return normalize(rows + scale * ((rows @ right.T) @ left.T))


def evaluate(query_vectors, gallery_vectors, query_indices, gallery_indices, records, k_values):
    attrs = [_annotation(row) for row in records]
    result = {str(k): {"proxyHit": [], "attributeAgreement": []} for k in k_values}
    positive_queries = 0
    for start in range(0, len(query_indices), 64):
        q_indices = query_indices[start:start + 64]
        scores = query_vectors[start:start + 64] @ gallery_vectors.T
        for row_no, query_index in enumerate(q_indices):
            compatible = np.asarray([_compatible(attrs[query_index], attrs[i]) for i in gallery_indices])
            positive_queries += int(compatible.any())
            order = np.argsort(-scores[row_no], kind="stable")
            for k in k_values:
                selected = order[:k]
                hit = bool(compatible[selected].any()) if compatible.any() else None
                agreements = [sum(bool(attrs[query_index][key]) and attrs[query_index][key] == attrs[gallery_indices[i]][key]
                                   for key in ("texture", "sphericity", "calcification", "margin", "spiculation")) / 5
                              for i in selected]
                result[str(k)]["proxyHit"].append(hit)
                result[str(k)]["attributeAgreement"].append(float(np.mean(agreements)))
    for k in k_values:
        bucket = result[str(k)]
        known = [v for v in bucket["proxyHit"] if v is not None]
        bucket["proxyHitRate"] = float(np.mean(known)) if known else None
        bucket["meanAttributeAgreement"] = float(np.mean(bucket["attributeAgreement"])) if bucket["attributeAgreement"] else None
        del bucket["proxyHit"], bucket["attributeAgreement"]
    result["queryCount"] = len(query_indices)
    result["queriesWithTechnicalPositive"] = positive_queries
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--embeddings", required=True)
    parser.add_argument("--metadata", required=True)
    parser.add_argument("--adapter", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    records = load_records(args.metadata)
    embeddings = np.load(args.embeddings, allow_pickle=False)
    if embeddings.ndim != 2 or len(records) != len(embeddings):
        raise SystemExit("向量和元数据数量不一致")
    gallery = [i for i, row in enumerate(records) if row.get("partition") == "gallery"]
    gallery_subjects = {records[i].get("subjectId") for i in gallery}
    with np.load(args.adapter, allow_pickle=False) as payload:
        base_revision = str(np.asarray(payload["baseRevision"]).reshape(()))
        adapter_revision = str(np.asarray(payload["adapterRevision"]).reshape(()))
    report = {
        "schema": "lesion-encoder-adapter-technical-evaluation-v1",
        "technicalOnly": True,
        "clinicalRelevanceLabelsUsed": False,
        "metricNote": "proxyHitRate uses source attribute compatibility, not clinical relevance or pathology truth",
        "baseEncoderRevision": base_revision,
        "adapterRevision": adapter_revision,
        "galleryLesions": len(gallery),
        "galleryPatients": len(gallery_subjects),
        "systems": {},
    }
    base_vectors = normalize(embeddings)
    adapted_vectors = transform(embeddings, args.adapter)
    for name, vectors in (("baseline", base_vectors), ("adapter", adapted_vectors)):
        report["systems"][name] = {}
        for partition in ("development", "test"):
            queries = [i for i, row in enumerate(records) if row.get("partition") == partition]
            report["systems"][name][partition] = evaluate(
                vectors[queries], vectors[gallery], queries, gallery, records, (1, 5, 10))
    Path(args.output).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False))


if __name__ == "__main__":
    main()
