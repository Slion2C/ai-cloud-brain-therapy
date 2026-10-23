"""Compare image rankings of two crop pipelines on the SR suspicion proxy, against size-only baselines.

The proxy label is the same as ``evaluate_sr_proxy_ranking`` (high=4-5/5, low=1-2/5, 3 excluded).
Because high-suspicion nodules are much larger, every image ranking is also compared with:
  * size baseline: whole labelled gallery sorted by |diameter difference|;
  * random baseline: same-group share of the labelled gallery;
  * diameter-controlled P@K: only candidates within ``--tolerance-mm`` of the query diameter, so the
    ranking cannot score by size alone; its baseline is the same-group share of that size band.
All numbers are technicalOnly and not clinical relevance.
"""
from __future__ import annotations

import argparse
import json
import random
from pathlib import Path

import numpy as np

from scripts.evaluate_sr_proxy_ranking import group, rating


def diameter(row):
    groups = row["selectedAnnotation"]["directSR"]
    if not groups:
        return None
    first = min(groups, key=lambda g: (g["srSOPInstanceUID"], g["groupIndex"]))
    values = [float(v["value"]) for v in first["fields"].get("Diameter", []) if v.get("unit") == "mm"]
    return values[0] if values else None


def precision(order, labels, target, k):
    picked = [c for c in order if labels.get(c) is not None][:k]
    return sum(labels[c] == target for c in picked)/len(picked) if picked else None


def size_rrf(image, by_size, weight=.5, k=60):
    # Same fusion as corpus.search with a confirmed sizeMm (image weight 1, diameter list weight .5).
    scores = {}
    for w, order in ((1, image), (weight, by_size)):
        for rank, c in enumerate(order, 1):
            scores[c] = scores.get(c, 0)+w/(k+rank)
    return sorted(scores, key=lambda c: (-scores[c], c))


def per_query(diagnostics, labels, sizes, gallery, k, tolerance):
    rows = {}
    for q in diagnostics["outcomes"]:
        qid = q["queryCaseId"]
        target, size = labels.get(qid), sizes.get(qid)
        if target is None or size is None:
            continue
        band = {c for c in gallery if sizes.get(c) is not None and abs(sizes[c]-size) <= tolerance}
        band_labelled = [c for c in band if labels.get(c) is not None]
        by_size = sorted((c for c in gallery if labels.get(c) is not None and sizes.get(c) is not None),
                         key=lambda c: (abs(sizes[c]-size), c))
        rows[qid] = {"partition": q["partition"],
                     "image": precision(q["imageOrder"], labels, target, k),
                     "imageSizeControlled": precision([c for c in q["imageOrder"] if c in band], labels, target, k),
                     "size": precision(by_size, labels, target, k),
                     "imageSizeRrf": precision(size_rrf(q["imageOrder"], by_size[:50]), labels, target, k),
                     "sizeBandBaseRate": (sum(labels[c] == target for c in band_labelled)/len(band_labelled)
                                          if band_labelled else None),
                     "randomBaseRate": float(np.mean([labels[c] == target for c in gallery if labels.get(c) is not None]))}
    return rows


def mean_ci(values, samples, seed):
    values = [v for v in values if v is not None]
    if not values:
        return None
    rng = random.Random(seed)
    means = sorted(float(np.mean([values[rng.randrange(len(values))] for _ in values])) for _ in range(samples))
    return {"mean": round(float(np.mean(values)), 4), "n": len(values),
            "ci95": [round(means[int(.025*(samples-1))], 4), round(means[int(.975*(samples-1))], 4)]}


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--manifest", type=Path, required=True)
    p.add_argument("--baseline", type=Path, required=True, help="v2 ranking-diagnostics.json")
    p.add_argument("--candidate", type=Path, required=True, help="fixed-FOV ranking-diagnostics.json")
    p.add_argument("--output", type=Path, required=True)
    p.add_argument("--k", type=int, default=5)
    p.add_argument("--tolerance-mm", type=float, default=2.0)
    p.add_argument("--bootstrap-samples", type=int, default=2000)
    p.add_argument("--seed", type=int, default=20260927)
    a = p.parse_args()
    manifest = json.loads(a.manifest.read_text(encoding="utf-8"))
    labels = {r["caseId"]: group(rating(r)) for r in manifest}
    sizes = {r["caseId"]: diameter(r) for r in manifest}
    gallery = [r["caseId"] for r in manifest if r["partition"] == "gallery"]
    runs = {name: json.loads(path.read_text(encoding="utf-8")) for name, path in
            (("v2", a.baseline), ("fov", a.candidate))}
    if [q["queryCaseId"] for q in runs["v2"]["outcomes"]] != [q["queryCaseId"] for q in runs["fov"]["outcomes"]]:
        raise ValueError("both runs must use the same queries")
    scored = {name: per_query(run, labels, sizes, gallery, a.k, a.tolerance_mm) for name, run in runs.items()}
    report = {"schema": "lesion-crop-pipeline-proxy-comparison-v1", "technicalOnly": True, "clinicalEvaluation": False,
              "k": a.k, "toleranceMm": a.tolerance_mm, "label": "SR malignancy suspicion high/low proxy",
              "pipelines": {name: run["pipeline"] for name, run in runs.items()}, "splits": {}}
    for split in ("development", "test", "combined"):
        keep = [q for q, r in scored["v2"].items() if split == "combined" or r["partition"] == split]
        s = a.seed
        out = {"queries": len(keep)}
        for field in ("size", "sizeBandBaseRate", "randomBaseRate"):
            out[field] = mean_ci([scored["v2"][q][field] for q in keep], a.bootstrap_samples, s)
        for name in ("v2", "fov"):
            out[name] = {field: mean_ci([scored[name][q][field] for q in keep], a.bootstrap_samples, s)
                         for field in ("image", "imageSizeControlled", "imageSizeRrf")}
        for field in ("image", "imageSizeControlled"):
            pairs = [scored["fov"][q][field]-scored["v2"][q][field] for q in keep
                     if scored["fov"][q][field] is not None and scored["v2"][q][field] is not None]
            out["fovMinusV2:"+field] = mean_ci(pairs, a.bootstrap_samples, s)
        pairs = [scored["fov"][q]["image"]-scored["v2"][q]["size"] for q in keep]
        out["fovMinusSize:image"] = mean_ci(pairs, a.bootstrap_samples, s)
        for name in ("v2", "fov"):
            out[name+"SizeRrfMinusSize"] = mean_ci([scored[name][q]["imageSizeRrf"]-scored[name][q]["size"] for q in keep],
                                                   a.bootstrap_samples, s)
        report["splits"][split] = out
    report["limitations"] = ["SR suspicion is not pathology; high/low is strongly size-confounded",
                             "LIDC may overlap the encoder/detector training data",
                             "Diameter is the source pylidc estimate, not a doctor-confirmed measurement"]
    a.output.parent.mkdir(parents=True, exist_ok=True)
    a.output.write_text(json.dumps(report, ensure_ascii=False, indent=2)+"\n", encoding="utf-8")
    print(json.dumps(report["splits"], ensure_ascii=False, indent=1))


if __name__ == "__main__":
    main()
