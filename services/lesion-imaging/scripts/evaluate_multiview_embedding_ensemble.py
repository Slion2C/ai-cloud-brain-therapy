"""Evaluate two frozen CT crop embeddings without touching a production index.

The only supervision is the public source-SR suspicion score. It is a technical
proxy, not pathology, clinical relevance, or a basis for production promotion.
Select the mixing coefficient on development queries, then evaluate test once.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path

import numpy as np

from scripts.compare_crop_pipelines import diameter
from scripts.evaluate_sr_proxy_ranking import group, rating


GRID = (0.0, 0.25, 0.5, 0.75, 1.0)
METRICS = ("poolF1At5", "poolF2At5", "poolPrecisionAt5", "fullGalleryPrecisionAt5",
           "sizeControlledPrecisionAt5")


def sha256_file(path):
    digest = hashlib.sha256()
    with Path(path).open("rb") as stream:
        while block := stream.read(8 * 1024 * 1024):
            digest.update(block)
    return digest.hexdigest()


def normalize(matrix):
    matrix = np.asarray(matrix, dtype=np.float32)
    if matrix.ndim != 2 or not np.isfinite(matrix).all():
        raise ValueError("embedding matrix must be finite and two-dimensional")
    norms = np.linalg.norm(matrix, axis=1, keepdims=True)
    if np.any(norms < 1e-12):
        raise ValueError("embedding matrix contains zero vectors")
    return matrix / norms


def blend(old, fov, alpha):
    if old.shape != fov.shape or not 0 <= alpha <= 1:
        raise ValueError("embedding shape or alpha invalid")
    return normalize((1.0 - alpha) * old + alpha * fov)


def f_beta(tp, fp, fn, beta):
    denominator = (1 + beta * beta) * tp + fp + beta * beta * fn
    return (1 + beta * beta) * tp / denominator if denominator else None


def pool_metrics(order, labels, target, k=5):
    judged = [case_id for case_id in order if labels.get(case_id) is not None]
    positives = sum(labels[case_id] == target for case_id in judged)
    if not positives:
        return {"poolF1At5": None, "poolF2At5": None, "poolPrecisionAt5": None}
    picked = judged[:k]
    tp = sum(labels[case_id] == target for case_id in picked)
    fp = len(picked) - tp
    fn = positives - tp
    return {"poolF1At5": f_beta(tp, fp, fn, 1),
            "poolF2At5": f_beta(tp, fp, fn, 2),
            "poolPrecisionAt5": tp / len(picked) if picked else None}


def precision(order, labels, target, k=5):
    picked = [case_id for case_id in order if labels.get(case_id) is not None][:k]
    return sum(labels[case_id] == target for case_id in picked) / len(picked) if picked else None


def mean(values):
    known = [value for value in values if value is not None]
    return float(np.mean(known)) if known else None


def bootstrap_difference(baseline, candidate, metric, samples, seed):
    paired = [(baseline[q][metric], candidate[q][metric]) for q in baseline
              if q in candidate and baseline[q][metric] is not None and candidate[q][metric] is not None]
    if not paired:
        return {"mean": None, "ci95": None, "queries": 0}
    differences = np.asarray([new - old for old, new in paired], dtype=np.float64)
    rng = np.random.default_rng(seed)
    draws = np.mean(differences[rng.integers(0, len(differences), size=(samples, len(differences)))], axis=1)
    return {"mean": float(np.mean(differences)),
            "ci95": [float(v) for v in np.quantile(draws, (.025, .975))],
            "queries": len(paired)}


def validate_manifest(old, fov):
    if len(old) != len(fov) or not old:
        raise ValueError("two manifests have different lesion counts")
    identities = ("caseId", "subjectId", "evidenceId", "partition", "box", "spacing")
    for position, (left, right) in enumerate(zip(old, fov)):
        if any(left.get(key) != right.get(key) for key in identities):
            raise ValueError(f"manifests differ at row {position}")
    ids = [row["caseId"] for row in old]
    if len(ids) != len(set(ids)):
        raise ValueError("duplicate case IDs")
    partitions = {}
    for row in old:
        subject, partition = row["subjectId"], row["partition"]
        if partition not in {"gallery", "development", "test"}:
            raise ValueError("unknown partition")
        if subject in partitions and partitions[subject] != partition:
            raise ValueError("patient crosses partitions")
        partitions[subject] = partition


def evaluate_queries(rows, diagnostics, old_vectors, fov_vectors, alpha, tolerance_mm, mode):
    if mode not in {"vector", "score"}:
        raise ValueError("mode must be vector or score")
    vectors = blend(old_vectors, fov_vectors, alpha) if mode == "vector" else None
    by_id = {row["caseId"]: i for i, row in enumerate(rows)}
    labels = {row["caseId"]: group(rating(row)) for row in rows}
    sizes = {row["caseId"]: diameter(row) for row in rows}
    gallery = [i for i, row in enumerate(rows) if row["partition"] == "gallery"]
    gallery_subjects = {rows[i]["subjectId"] for i in gallery}
    output = {"development": {}, "test": {}}
    for query in diagnostics["outcomes"]:
        qid = query["queryCaseId"]
        qi = by_id[qid]
        partition = query["partition"]
        if partition not in output or rows[qi]["partition"] != partition:
            raise ValueError("query partition differs from manifest")
        if rows[qi]["subjectId"] in gallery_subjects:
            raise ValueError("query patient appears in gallery")
        if query["querySubjectId"] != rows[qi]["subjectId"]:
            raise ValueError("query patient identity mismatch")
        target, query_size = labels[qid], sizes[qid]
        if target is None or query_size is None:
            continue
        eligible = [i for i in gallery if labels[rows[i]["caseId"]] is not None]
        if mode == "vector":
            scores = vectors[eligible] @ vectors[qi]
        else:
            scores = ((1.0 - alpha) * (old_vectors[eligible] @ old_vectors[qi])
                      + alpha * (fov_vectors[eligible] @ fov_vectors[qi]))
        ordered = sorted(range(len(eligible)), key=lambda pos: (-float(scores[pos]), rows[eligible[pos]]["caseId"]))
        full_order = [rows[eligible[pos]]["caseId"] for pos in ordered]
        pool = query["imageOrder"]
        if len(pool) != len(set(pool)) or not all(case_id in by_id and rows[by_id[case_id]]["partition"] == "gallery"
                                                 for case_id in pool):
            raise ValueError("fixed image Top-50 pool is invalid")
        if any(rows[by_id[case_id]]["subjectId"] == rows[qi]["subjectId"] for case_id in pool):
            raise ValueError("query patient appears in fixed pool")
        pool_set = set(pool)
        pool_order = [case_id for case_id in full_order if case_id in pool_set]
        # Unjudged SR score 3/missing is never silently assigned a negative label.
        if len(pool_order) != sum(labels[case_id] is not None for case_id in pool):
            raise ValueError("fixed pool is not a subset of the labelled gallery")
        size_order = [case_id for case_id in full_order
                      if sizes[case_id] is not None and abs(sizes[case_id] - query_size) <= tolerance_mm]
        metrics = pool_metrics(pool_order, labels, target)
        metrics["fullGalleryPrecisionAt5"] = precision(full_order, labels, target)
        metrics["sizeControlledPrecisionAt5"] = precision(size_order, labels, target) if len(size_order) >= 5 else None
        output[partition][qid] = metrics
    return output


def summarize(metrics):
    return {name: {"mean": mean([item[name] for item in metrics.values()]),
                   "queries": sum(item[name] is not None for item in metrics.values())}
            for name in METRICS}


def run(args):
    old_rows = json.loads(args.manifest.read_text(encoding="utf-8"))
    fov_rows = json.loads(args.fov_manifest.read_text(encoding="utf-8"))
    diagnostics = json.loads(args.diagnostics.read_text(encoding="utf-8"))
    validate_manifest(old_rows, fov_rows)
    old = normalize(np.load(args.baseline_embeddings, allow_pickle=False))
    fov = normalize(np.load(args.fov_embeddings, allow_pickle=False))
    if old.shape != fov.shape or old.shape[0] != len(old_rows):
        raise ValueError("embedding rows do not match manifests")
    if len({q["queryCaseId"] for q in diagnostics["outcomes"]}) != len(diagnostics["outcomes"]):
        raise ValueError("duplicate queries")
    if not diagnostics.get("patientIsolationVerified") or diagnostics.get("pipeline") != old_rows[0]["pipeline"]:
        raise ValueError("baseline diagnostics lack matching isolated query protocol")
    modes = ("vector", "score")
    by_method = {(mode, alpha): evaluate_queries(old_rows, diagnostics, old, fov, alpha,
                                                 args.tolerance_mm, mode)
                 for mode in modes for alpha in GRID}
    def objective(method):
        dev = summarize(by_method[method]["development"])
        return (dev["poolF2At5"]["mean"] or -1,
                dev["sizeControlledPrecisionAt5"]["mean"] or -1,
                -method[1],
                1 if method[0] == "score" else 0)
    selected_mode, selected_alpha = max(by_method, key=objective)
    baseline = by_method[("vector", 0.0)]
    chosen = by_method[(selected_mode, selected_alpha)]
    report = {
        "schema": "lesion-frozen-crop-embedding-ensemble-v1",
        "technicalOnly": True,
        "clinicalEvaluation": False,
        "label": "public LIDC source-SR reader suspicion: 1-2 low, 4-5 high; 3/missing unjudged",
        "method": "L2-normalized linear blend of frozen MedImageInsight lesion vectors from v2 ROI and 32/64 mm fixed-FOV crops",
        "selection": {"partition": "development", "objective": "macro F2@5 within fixed v2 image Top-50 pool",
            "tieBreak": "diameter-controlled P@5, then lower FOV weight, then score fusion",
                      "grid": list(GRID), "selectedMode": selected_mode,
                      "selectedFovWeight": selected_alpha, "testUsedForSelection": False},
        "fixedPool": "v2 image-selected Top-50; neutral SR labels excluded, never negatives",
        "fullGallery": "same labelled gallery for all methods; results remain a source-SR technical proxy",
        "diameterControlMm": args.tolerance_mm,
        "counts": {"lesions": len(old_rows), "galleryLesions": sum(r["partition"] == "gallery" for r in old_rows),
                   "galleryPatients": len({r["subjectId"] for r in old_rows if r["partition"] == "gallery"}),
                   "queries": len(diagnostics["outcomes"])},
        "inputSHA256": {name: sha256_file(path) for name, path in
                        (("manifest", args.manifest), ("fovManifest", args.fov_manifest),
                         ("baselineEmbeddings", args.baseline_embeddings), ("fovEmbeddings", args.fov_embeddings),
                         ("diagnostics", args.diagnostics))},
        "developmentGrid": {f"{mode}:{alpha:g}": summarize(by_method[(mode, alpha)]["development"])
                            for mode in modes for alpha in GRID},
        "comparison": {},
        "limitations": ["Source-SR suspicion is not pathology or lesion relevance.",
                        "Malignancy suspicion is strongly confounded by lesion diameter.",
                        "LIDC may overlap encoder pretraining, so test is not independent model validation.",
                        "Only 100 preselected queries, of which some lack non-neutral proxy labels.",
                        "No online index, patient record, or physician result was modified."],
    }
    for partition in ("development", "test"):
        report["comparison"][partition] = {
            "baseline": summarize(baseline[partition]),
            "selected": summarize(chosen[partition]),
            "selectedMinusBaseline": {name: bootstrap_difference(baseline[partition], chosen[partition], name,
                                                                 args.bootstrap_samples, args.seed)
                                      for name in METRICS},
        }
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return report


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--fov-manifest", type=Path, required=True)
    parser.add_argument("--baseline-embeddings", type=Path, required=True)
    parser.add_argument("--fov-embeddings", type=Path, required=True)
    parser.add_argument("--diagnostics", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--tolerance-mm", type=float, default=2.0)
    parser.add_argument("--bootstrap-samples", type=int, default=2000)
    parser.add_argument("--seed", type=int, default=20261006)
    args = parser.parse_args()
    if not 0 < args.tolerance_mm <= 10 or args.bootstrap_samples < 100:
        parser.error("tolerance-mm or bootstrap-samples invalid")
    report = run(args)
    print(json.dumps({"selectedMode": report["selection"]["selectedMode"],
                      "selectedFovWeight": report["selection"]["selectedFovWeight"],
                      "comparison": report["comparison"]}, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
