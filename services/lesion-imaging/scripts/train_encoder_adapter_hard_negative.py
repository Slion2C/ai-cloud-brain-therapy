"""Train a research-only adapter with all-gallery multi-positive negatives.

Unlike the in-batch objective, this loss sees the complete gallery for each
anchor and treats every compatible cross-patient lesion as a positive. It is
still a source-attribute proxy objective, not clinical relevance supervision.
"""
import argparse
import hashlib
import json
from pathlib import Path

import numpy as np

from train_encoder_adapter import BASE_ENCODER_REVISION, _annotation, _compatible, load_records


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--embeddings", required=True)
    parser.add_argument("--metadata", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--report", required=True)
    parser.add_argument("--epochs", type=int, default=10)
    parser.add_argument("--rank", type=int, default=16)
    parser.add_argument("--batch-size", type=int, default=128)
    parser.add_argument("--seed", type=int, default=202609)
    args = parser.parse_args()
    if not 8 <= args.rank <= 128 or args.epochs < 1 or args.batch_size < 16:
        raise SystemExit("rank/epochs/batch-size 参数无效")
    records = load_records(args.metadata)
    embeddings = np.load(args.embeddings, mmap_mode="r", allow_pickle=False)
    if embeddings.ndim != 2 or len(records) != len(embeddings):
        raise SystemExit("向量数量与元数据记录数不一致")
    gallery = [i for i, row in enumerate(records) if row.get("partition") == "gallery"]
    patients = {records[i].get("subjectId") for i in gallery}
    if len(patients) < 100 or len(gallery) < 100:
        raise SystemExit("gallery 数据不足，拒绝微调")
    attrs = [_annotation(row) for row in records]
    positive = np.asarray([
        [i != j and records[i].get("subjectId") != records[j].get("subjectId")
         and _compatible(attrs[i], attrs[j]) for j in gallery]
        for i in gallery
    ], dtype=bool)
    usable = positive.any(axis=1)
    if int(usable.sum()) < 100:
        raise SystemExit("gallery 中有 hard-negative 训练所需的正例不足")

    import torch
    generator = np.random.default_rng(args.seed)
    torch.manual_seed(args.seed)
    device = "cuda" if torch.cuda.is_available() else "cpu"
    base = torch.tensor(np.asarray(embeddings[gallery], dtype=np.float32), device=device)
    positives = torch.tensor(positive, device=device)
    dim = base.shape[1]
    left = torch.nn.Parameter(torch.randn(dim, args.rank, device=device) * 0.01)
    right = torch.nn.Parameter(torch.randn(args.rank, dim, device=device) * 0.01)
    scale = torch.nn.Parameter(torch.tensor(0.1, device=device))
    optimizer = torch.optim.AdamW([left, right, scale], lr=5e-4, weight_decay=1e-4)
    losses = []
    for _ in range(args.epochs):
        order = generator.permutation(len(gallery))
        epoch = []
        for start in range(0, len(order), args.batch_size):
            indices = order[start:start + args.batch_size]
            ai = torch.tensor(indices, device=device)
            transformed = base + scale.clamp(-2, 2) * ((base @ right.T) @ left.T)
            transformed = torch.nn.functional.normalize(transformed, dim=1)
            logits = transformed[ai] @ transformed.T / 0.07
            mask = positives[ai]
            positive_logits = logits.masked_fill(~mask, float("-inf"))
            loss = (torch.logsumexp(logits, dim=1) - torch.logsumexp(positive_logits, dim=1)).mean()
            delta = transformed - torch.nn.functional.normalize(base, dim=1)
            loss = loss + .02 * delta.square().mean() + 1e-3 * (left.square().mean() + right.square().mean())
            optimizer.zero_grad()
            loss.backward()
            optimizer.step()
            epoch.append(float(loss.detach().cpu()))
        losses.append(float(np.mean(epoch)))

    left_np = left.detach().cpu().numpy().astype(np.float32)
    right_np = right.detach().cpu().numpy().astype(np.float32)
    digest = hashlib.sha256(left_np.tobytes() + right_np.tobytes() + np.float32(scale.detach().cpu()).tobytes()).hexdigest()[:16]
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    np.savez_compressed(output, left=left_np, right=right_np,
                        scale=np.float32(scale.detach().cpu()),
                        baseRevision=np.asarray(BASE_ENCODER_REVISION),
                        adapterRevision=np.asarray(digest))
    report = {
        "schema": "lesion-encoder-adapter-hard-negative-training-v1",
        "technicalOnly": True,
        "objective": "all-gallery multi-positive contrastive hard-negative loss",
        "baseEncoderRevision": BASE_ENCODER_REVISION,
        "adapterRevision": digest,
        "embeddingDimension": int(dim),
        "rank": args.rank,
        "device": device,
        "trainPatients": len(patients),
        "trainLesions": len(gallery),
        "positiveAnchorCount": int(usable.sum()),
        "batchSize": args.batch_size,
        "epochLoss": losses,
        "clinicalRelevanceLabelsUsed": False,
        "promotion": "COMPARE_ON_DEVELOPMENT_BEFORE_LOCKED_TEST",
    }
    Path(args.report).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False))


if __name__ == "__main__":
    main()
