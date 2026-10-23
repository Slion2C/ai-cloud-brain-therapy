"""Train a research-only low-rank adapter for lesion retrieval embeddings.

This is attribute-guided representation adaptation, not clinical relevance
supervision. It trains only on the fixed gallery partition and never changes
the active index or production model weights. The source attributes come from
the public LIDC annotation records and must not be reported as pathology truth.
"""
import argparse
import hashlib
import json
import math
from pathlib import Path

import numpy as np


BASE_ENCODER_REVISION = "8b332dbcc542ca6b84b955269e547533960ab197"


def _number(value):
    try:
        value = float(value)
    except (TypeError, ValueError):
        return None
    return value if math.isfinite(value) else None


def _annotation(record):
    selected = record.get("selectedAnnotation") or {}
    direct = selected.get("directSR") or []
    fields = (direct[0].get("fields") if direct and isinstance(direct[0], dict) else {}) or {}

    def first(name):
        values = fields.get(name) or []
        value = values[0].get("value") if values and isinstance(values[0], dict) else None
        return str(value).strip().lower() if value is not None else ""

    diameter = None
    values = fields.get("Diameter") or []
    if values and isinstance(values[0], dict):
        diameter = _number(values[0].get("value"))
    return {
        "texture": first("Texture"),
        "sphericity": first("Sphericity"),
        "calcification": first("Calcification"),
        "margin": first("Margin"),
        "spiculation": first("Spiculation"),
        "diameterMm": diameter,
    }


def _compatible(a, b):
    shared = sum(bool(a[key]) and a[key] == b[key]
                 for key in ("texture", "sphericity", "calcification", "margin", "spiculation"))
    da, db = a["diameterMm"], b["diameterMm"]
    size_ok = da is not None and db is not None and max(da, db) / max(min(da, db), 1e-6) <= 1.75
    return shared >= 3 and size_ok


def load_records(path):
    data = json.loads(Path(path).read_text(encoding="utf-8"))
    records = data if isinstance(data, list) else data.get("records")
    if not isinstance(records, list) or not records:
        raise ValueError("元数据必须是非空记录列表")
    return records


def pairs(records):
    attrs = [_annotation(record) for record in records]
    result = []
    for i, anchor in enumerate(records):
        for j in range(i + 1, len(records)):
            candidate = records[j]
            if anchor.get("subjectId") == candidate.get("subjectId"):
                continue
            if _compatible(attrs[i], attrs[j]):
                result.append((i, j))
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--embeddings", required=True)
    parser.add_argument("--metadata", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--report", required=True)
    parser.add_argument("--epochs", type=int, default=10)
    parser.add_argument("--rank", type=int, default=16)
    parser.add_argument("--max-pairs", type=int, default=50000)
    parser.add_argument("--batch-size", type=int, default=512)
    parser.add_argument("--base-revision", default=BASE_ENCODER_REVISION)
    parser.add_argument("--seed", type=int, default=202609)
    args = parser.parse_args()
    if not 8 <= args.rank <= 128 or args.epochs < 1 or args.max_pairs < 100 or args.batch_size < 16:
        raise SystemExit("rank/epochs/max-pairs/batch-size 参数无效")

    records = load_records(args.metadata)
    embeddings = np.load(args.embeddings, mmap_mode="r", allow_pickle=False)
    if embeddings.ndim != 2 or len(records) != embeddings.shape[0]:
        raise SystemExit("向量数量与元数据记录数不一致")
    if not np.isfinite(embeddings).all():
        raise SystemExit("输入向量包含非有限值")
    partitions = {str(row.get("partition")) for row in records}
    required = {"gallery", "development", "test"}
    if not required.issubset(partitions):
        raise SystemExit("缺少固定 gallery/development/test 患者分区")
    train = [i for i, row in enumerate(records) if row.get("partition") == "gallery"]
    patients = {records[i].get("subjectId") for i in train}
    if len(patients) < 100:
        raise SystemExit("gallery 患者数不足，拒绝微调")
    train_set = set(train)
    all_pairs = [(i, j) for i, j in pairs(records) if i in train_set and j in train_set]
    if len(all_pairs) < 100:
        raise SystemExit("gallery 中可用的跨患者属性正对不足，拒绝微调")
    generator = np.random.default_rng(args.seed)
    generator.shuffle(all_pairs)
    all_pairs = all_pairs[:args.max_pairs]

    import torch
    torch.manual_seed(args.seed)
    device = "cuda" if torch.cuda.is_available() else "cpu"
    base = torch.tensor(np.asarray(embeddings, dtype=np.float32), device=device)
    dim = base.shape[1]
    left = torch.nn.Parameter(torch.randn(dim, args.rank, device=device) * 0.01)
    right = torch.nn.Parameter(torch.randn(args.rank, dim, device=device) * 0.01)
    scale = torch.nn.Parameter(torch.tensor(0.1, device=device))
    optimizer = torch.optim.AdamW([left, right, scale], lr=1e-3, weight_decay=1e-4)
    losses = []
    for _ in range(args.epochs):
        order = generator.permutation(len(all_pairs))
        epoch = []
        for start in range(0, len(order), args.batch_size):
            selected = [all_pairs[k] for k in order[start:start + args.batch_size]]
            ai = torch.tensor([p[0] for p in selected], device=device)
            pi = torch.tensor([p[1] for p in selected], device=device)
            x = base[ai]
            y = base[pi]
            zx = torch.nn.functional.normalize(x + scale.clamp(-2, 2) * ((x @ right.T) @ left.T), dim=1)
            zy = torch.nn.functional.normalize(y + scale.clamp(-2, 2) * ((y @ right.T) @ left.T), dim=1)
            logits = zx @ zy.T / 0.07
            target = torch.arange(len(selected), device=device)
            loss = torch.nn.functional.cross_entropy(logits, target)
            loss = loss + 1e-3 * (left.square().mean() + right.square().mean())
            optimizer.zero_grad()
            loss.backward()
            optimizer.step()
            epoch.append(float(loss.detach().cpu()))
        losses.append(float(np.mean(epoch)))

    left_np, right_np = left.detach().cpu().numpy().astype(np.float32), right.detach().cpu().numpy().astype(np.float32)
    digest = hashlib.sha256(left_np.tobytes() + right_np.tobytes()).hexdigest()[:16]
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    np.savez_compressed(output, left=left_np, right=right_np, scale=np.float32(scale.detach().cpu()),
                        baseRevision=np.asarray(args.base_revision),
                        adapterRevision=np.asarray(digest))
    report = {
        "schema": "lesion-encoder-adapter-training-v1",
        "technicalOnly": True,
        "objective": "cross-patient source-attribute similarity adaptation",
        "baseEncoderRevision": args.base_revision,
        "adapterRevision": digest,
        "embeddingDimension": int(dim),
        "rank": args.rank,
        "device": device,
        "trainPatients": len(patients),
        "trainLesions": len(train),
        "positivePairs": len(all_pairs),
        "maxPairs": args.max_pairs,
        "batchSize": args.batch_size,
        "partitionCounts": {part: sum(row.get("partition") == part for row in records) for part in sorted(partitions)},
        "epochLoss": losses,
        "clinicalRelevanceLabelsUsed": False,
        "promotion": "RESEARCH_ONLY_REBUILD_INDEX_AND_COMPARE_ON_LOCKED_DEV_TEST",
    }
    Path(args.report).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False))


if __name__ == "__main__":
    main()
