"""Select residual strength on development and evaluate it once on test.

The test partition is never used for selecting the strength. The selected
adapter is a new immutable artifact, so its version cannot be confused with
the full-strength adapter used during the search.
"""
import argparse
import hashlib
import json
from pathlib import Path

import numpy as np

from evaluate_encoder_adapter import evaluate, normalize
from train_encoder_adapter import _annotation, load_records


def load_payload(path):
    with np.load(path, allow_pickle=False) as payload:
        return {name: payload[name] for name in payload.files}


def vectors_for(matrix, payload, strength):
    left = np.asarray(payload["left"], dtype=np.float32)
    right = np.asarray(payload["right"], dtype=np.float32)
    scale = float(np.asarray(payload["scale"]).reshape(())) * strength
    return normalize(matrix + scale * ((matrix @ right.T) @ left.T))


def objective(metrics):
    return (0.5 * metrics["1"]["proxyHitRate"] +
            0.3 * metrics["5"]["proxyHitRate"] +
            0.2 * metrics["10"]["proxyHitRate"])


def evaluate_partition(vectors, records, partition, gallery, attrs):
    queries = [i for i, row in enumerate(records) if row.get("partition") == partition]
    return evaluate(vectors[queries], vectors[gallery], queries, gallery, records, (1, 5, 10))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--embeddings", required=True)
    parser.add_argument("--metadata", required=True)
    parser.add_argument("--adapter", required=True)
    parser.add_argument("--output-adapter", required=True)
    parser.add_argument("--output-report", required=True)
    parser.add_argument("--steps", type=int, default=20)
    args = parser.parse_args()
    if args.steps < 2 or args.steps > 100:
        raise SystemExit("steps 必须在 2 到 100 之间")
    records = load_records(args.metadata)
    matrix = np.load(args.embeddings, allow_pickle=False)
    payload = load_payload(args.adapter)
    if matrix.ndim != 2 or len(matrix) != len(records):
        raise SystemExit("向量和元数据数量不一致")
    gallery = [i for i, row in enumerate(records) if row.get("partition") == "gallery"]
    attrs = [_annotation(row) for row in records]
    baseline = normalize(matrix)
    dev_rows = []
    for step in range(args.steps + 1):
        strength = step / args.steps
        vectors = baseline if strength == 0 else vectors_for(matrix, payload, strength)
        metrics = evaluate_partition(vectors, records, "development", gallery, attrs)
        dev_rows.append({"strength": strength, "objective": objective(metrics), "metrics": metrics})
    selected = max(dev_rows, key=lambda row: (row["objective"], -row["strength"]))
    strength = selected["strength"]
    selected_vectors = baseline if strength == 0 else vectors_for(matrix, payload, strength)
    test_metrics = evaluate_partition(selected_vectors, records, "test", gallery, attrs)

    output_adapter = Path(args.output_adapter)
    output_adapter.parent.mkdir(parents=True, exist_ok=True)
    revision_source = f"{payload['adapterRevision'].item()}|strength={strength:.6f}".encode()
    revision = hashlib.sha256(revision_source).hexdigest()[:16]
    np.savez_compressed(output_adapter, left=payload["left"], right=payload["right"],
                        scale=np.float32(float(payload["scale"]) * strength),
                        baseRevision=payload["baseRevision"], adapterRevision=np.asarray(revision))
    report = {
        "schema": "lesion-encoder-adapter-strength-selection-v1",
        "technicalOnly": True,
        "selectionPartition": "development",
        "testUsedForSelection": False,
        "objective": "0.5*proxyHit@1 + 0.3*proxyHit@5 + 0.2*proxyHit@10",
        "selectedStrength": strength,
        "sourceAdapterRevision": str(payload["adapterRevision"].item()),
        "adapterRevision": revision,
        "developmentCandidates": dev_rows,
        "selectedTest": test_metrics,
        "clinicalRelevanceLabelsUsed": False,
    }
    Path(args.output_report).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps({"selectedStrength": strength, "adapterRevision": revision,
                      "selectedTest": test_metrics}, ensure_ascii=False))


if __name__ == "__main__":
    main()
