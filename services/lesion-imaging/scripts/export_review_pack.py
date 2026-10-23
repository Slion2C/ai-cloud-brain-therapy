"""Export a small blinded relevance-review pack from the frozen LIDC ranking run.

Pairs are drawn so every method's Top-5 is covered (image, BGE and joint RRF under the source-attribute
query), with the remainder filled from lower pool ranks so labels are not only positives. The pack
omits method names, ranks and scores; ``pack-key.json`` keeps them separately for unblinding.
Labels must come from a qualified reader; null stays UNJUDGED and is never a negative.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import random
from pathlib import Path

METHODS = {"image": lambda q: q["imageOrder"],
           "bge": lambda q: q["scenarios"]["source_attribute_query"]["bgeOrder"],
           "joint": lambda q: q["scenarios"]["source_attribute_query"]["jointOrder"]}


def select(outcomes, size, top, seed):
    rng = random.Random(seed)
    picked, sources = [], {}
    def add(query, case, tag):
        key = query["queryCaseId"]+"::"+case
        if key not in sources:
            picked.append((query, case))
            sources[key] = []
        sources[key].append(tag)
    # Stratum 1: union of each method's Top-K for a random subset of queries, until half the budget.
    queries = list(outcomes)
    rng.shuffle(queries)
    for q in queries:
        if len(picked) >= size//2:
            break
        for name, order in METHODS.items():
            for rank, case in enumerate(order(q)[:top], 1):
                add(q, case, f"{name}@{rank}")
    # Stratum 2: uniform over the remaining pool positions of all queries.
    rest = [(q, c) for q in outcomes for c in q["imageOrder"] if q["queryCaseId"]+"::"+c not in sources]
    for q, c in rng.sample(rest, max(0, min(len(rest), size-len(picked)))):
        add(q, c, "pool-random")
    return picked[:size], sources


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--diagnostics", type=Path, required=True)
    p.add_argument("--manifest", type=Path, required=True)
    p.add_argument("--output", type=Path, required=True)
    p.add_argument("--pairs", type=int, default=300)
    p.add_argument("--top", type=int, default=5)
    p.add_argument("--seed", type=int, default=20260927)
    a = p.parse_args()
    diagnostics = json.loads(a.diagnostics.read_text(encoding="utf-8"))
    by_id = {r["caseId"]: r for r in json.loads(a.manifest.read_text(encoding="utf-8"))}
    picked, sources = select(diagnostics["outcomes"], a.pairs, a.top, a.seed)
    pairs = []
    for q, case in picked:
        pair_id = q["queryCaseId"]+"::"+case
        pairs.append({"pairId": pair_id, "queryPreview": by_id[q["queryCaseId"]]["previewPath"],
                      "candidatePreview": by_id[case]["previewPath"], "relevance": None,
                      "scale": "0=不相似 1=部分相似 2=高度相似（形态/密度/边缘/大小）",
                      "labelStatus": "PENDING_CLINICAL_ADJUDICATION", "reviewer": "", "rationale": ""})
    pairs.sort(key=lambda r: hashlib.sha256(("review-pack-v1/"+r["pairId"]).encode()).hexdigest())
    a.output.mkdir(parents=True, exist_ok=True)
    (a.output/"review-pack.json").write_text(json.dumps(
        {"schema": "lidc-relevance-review-pack-v1", "clinicalEvaluation": False, "blinded": True,
         "pairs": pairs}, ensure_ascii=False, indent=2)+"\n", encoding="utf-8")
    (a.output/"pack-key.json").write_text(json.dumps(
        {"schema": "lidc-relevance-review-pack-key-v1", "seed": a.seed, "top": a.top,
         "sources": {r["pairId"]: sources[r["pairId"]] for r in pairs}}, indent=2)+"\n", encoding="utf-8")
    covered = {tag.split("@")[0] for tags in sources.values() for tag in tags}
    print(json.dumps({"pairs": len(pairs), "queries": len({r["pairId"].split("::")[0] for r in pairs}),
                      "strata": sorted(covered)}, ensure_ascii=False))


if __name__ == "__main__":
    main()
