#!/usr/bin/env python3
"""Five training seeds for Residual NCA versus Fit-512 hard-negative NCA.

The patient split is the locked v3c split. Only the training seed changes.
Seed 42 is the finished v3e run and is loaded, not retrained. New bases are
2024, 2025, 2026, and 3407. The training seed is base * 10 + fold, so the
four new streams do not share a torch seed with each other or with 42+fold.

Confirmatory analysis, fixed before the run, protocol A only:
  hard-negative minus Residual NCA, averaged across the five seeds,
  on Cancer P@5 and on kNN PR-AUC. Patient-cluster bootstrap, 5000 draws.
  Holm is applied to these two tests only.
The metric is the mean of the five seed-level metrics. Scores are not
ensembled before the metric. The mining temperature stays 0.05.

Per-seed intervals, protocol B, and the proxy <=15 mm stratum are
descriptive. R&D targets are not selection rules.
Does not write into v2, v3a, v3b, v3c, v3d, or v3e.
"""
from __future__ import annotations

import json
import time
from collections import defaultdict
from pathlib import Path

import numpy as np
import torch
from sklearn.metrics import average_precision_score

from experiments.run_luna25_v3c_protocol import class_summary, holm, paired_boot
from experiments.run_luna25_v3d_loss_ablation import cfg_for, embed_all, l2_rows, rank_from_scores, train_custom, used_mib
from experiments.run_luna25_v3e_nca_extensions import train_variant

V3E = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-nca-extensions/oof_scores.npz")
CACHE = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25/cache")
OUT = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-multiseed-hard-morph")
NEW_BASES = (2024, 2025, 2026, 3407)
ALL_BASES = (42, 2024, 2025, 2026, 3407)
ARMS = ("residual_nca", "nca_hard_morph")
LOCKED_CANCER = {"residual_nca": 0.3949549549549549, "nca_hard_morph": 0.42990990990990996}


def training_seed(base: int, fold: int) -> int:
    if base == 42:
        return 42 + fold
    return base * 10 + fold


def pack_rank(z: np.ndarray, queries: np.ndarray, gallery: np.ndarray, labels: np.ndarray, pcode: np.ndarray, n: int):
    zn = l2_rows(z)
    ranked = rank_from_scores(
        zn[queries] @ zn[gallery].T,
        labels[gallery],
        labels[queries],
        pcode[gallery],
        False,
    )
    p5 = np.full(n, np.nan, dtype=np.float64)
    knn = np.full(n, np.nan, dtype=np.float64)
    p5[queries] = ranked["p5"]
    knn[queries] = ranked["knnCancerScore"]
    return p5, knn


def point_row(p5: np.ndarray, knn: np.ndarray, labels: np.ndarray, mask: np.ndarray) -> dict:
    use = mask & np.isfinite(p5) & np.isfinite(knn)
    y = labels[use]
    pos, neg = y == 1, y == 0
    cp5 = float(np.mean(p5[use][pos]))
    bp5 = float(np.mean(p5[use][neg]))
    cls = class_summary(knn, labels, use)
    return {
        "n": int(use.sum()),
        "nCancer": int(pos.sum()),
        "cancerP5": cp5,
        "benignP5": bp5,
        "macroP5": 0.5 * (cp5 + bp5),
        "p5": float(np.mean(p5[use])),
        "rocAuc": float(cls["rocAuc"]),
        "prAuc": float(cls["prAuc"]),
        "sensAt90Spec": None if cls.get("sensAt90Spec") is None else float(cls["sensAt90Spec"]),
    }


def groups_from(mask: np.ndarray, subjects: list[str]) -> tuple[list[str], dict[str, list[int]]]:
    groups: dict[str, list[int]] = defaultdict(list)
    for i, s in enumerate(subjects):
        if mask[i]:
            groups[s].append(i)
    return sorted(groups), groups


def mean_seed_diff(kind: str, idx: np.ndarray, left: dict[int, np.ndarray], right: dict[int, np.ndarray], labels: np.ndarray) -> float:
    y = labels[idx]
    diffs = []
    for base in ALL_BASES:
        if kind == "cancerP5":
            diffs.append(float(np.mean(left[base][idx][y == 1]) - np.mean(right[base][idx][y == 1])))
        elif kind == "prAuc":
            diffs.append(float(average_precision_score(y, left[base][idx]) - average_precision_score(y, right[base][idx])))
        else:
            raise ValueError(kind)
    return float(np.mean(diffs))


def confirmatory(kind: str, left: dict[int, np.ndarray], right: dict[int, np.ndarray], labels: np.ndarray, subjects: list[str], mask: np.ndarray) -> dict:
    valid = mask.copy()
    for base in ALL_BASES:
        valid &= np.isfinite(left[base]) & np.isfinite(right[base])
    pats, groups = groups_from(valid, subjects)
    obs_idx = np.asarray([i for s in pats for i in groups[s]], dtype=np.int64)
    obs = mean_seed_diff(kind, obs_idx, left, right, labels)
    rng = np.random.default_rng(42)
    boots = []
    for _ in range(5000):
        pick = rng.integers(0, len(pats), size=len(pats))
        idx = np.asarray([i for j in pick for i in groups[pats[j]]], dtype=np.int64)
        y = labels[idx]
        if kind == "cancerP5" and ((y == 1).sum() == 0 or (y == 0).sum() == 0):
            continue
        if kind == "prAuc" and len(np.unique(y)) < 2:
            continue
        boots.append(mean_seed_diff(kind, idx, left, right, labels))
    arr = np.asarray(boots, dtype=np.float64)
    lo, hi = [float(x) for x in np.percentile(arr, [2.5, 97.5])]
    p = float(min(1.0, 2.0 * min(float(np.mean(arr <= 0.0)), float(np.mean(arr >= 0.0)))))
    return {"diff": obs, "ci95": [lo, hi], "pValue": p, "nEffective": int(arr.size), "nPatients": int(len(pats))}


def small_diff(left: dict[int, np.ndarray], right: dict[int, np.ndarray], mask: np.ndarray, subjects: list[str]) -> dict:
    valid = mask.copy()
    for base in ALL_BASES:
        valid &= np.isfinite(left[base]) & np.isfinite(right[base])
    pats, groups = groups_from(valid, subjects)
    obs_idx = [i for s in pats for i in groups[s]]
    obs = float(np.mean([np.mean(left[b][obs_idx] - right[b][obs_idx]) for b in ALL_BASES]))
    rng = np.random.default_rng(42)
    boots = []
    for _ in range(5000):
        pick = rng.integers(0, len(pats), size=len(pats))
        idx = [i for j in pick for i in groups[pats[j]]]
        boots.append(float(np.mean([np.mean(left[b][idx] - right[b][idx]) for b in ALL_BASES])))
    arr = np.asarray(boots)
    lo, hi = [float(x) for x in np.percentile(arr, [2.5, 97.5])]
    p = float(min(1.0, 2.0 * min(float(np.mean(arr <= 0.0)), float(np.mean(arr >= 0.0)))))
    return {
        "diff": obs,
        "ci95": [lo, hi],
        "pValue": p,
        "n": int(len(obs_idx)),
        "nPatients": int(len(pats)),
        "hardMean": float(np.mean([np.mean(left[b][obs_idx]) for b in ALL_BASES])),
        "ncaMean": float(np.mean([np.mean(right[b][obs_idx]) for b in ALL_BASES])),
    }


def main() -> None:
    if not torch.cuda.is_available():
        raise RuntimeError("CUDA is not available")
    if used_mib() > 2048:
        raise RuntimeError(f"GPU 0 occupied: {used_mib()} MiB")
    torch.backends.cudnn.benchmark = False
    t0 = time.time()
    locked = np.load(V3E)
    labels = locked["labels"].astype(np.int64)
    folds = locked["folds"].astype(np.int64)
    pcode = locked["anon_patient"].astype(np.int64)
    first = locked["first_nodule"].astype(bool)
    diams = locked["proxy_diameter_mm"].astype(np.float64)
    for arm, value in LOCKED_CANCER.items():
        got = float(np.mean(locked[f"A__{arm}__p5"][labels == 1]))
        if abs(got - value) > 1e-12:
            raise RuntimeError(f"seed 42 {arm} cancer P@5 changed: {got}")
    e_fit = np.load(CACHE / "luna25_fit512.npy").astype(np.float32)
    e_fov = np.load(CACHE / "luna25_fov32_64.npy").astype(np.float32)
    if e_fit.shape != (6163, 1024):
        raise RuntimeError(f"unexpected fit shape {e_fit.shape}")
    subjects = [str(int(s)) for s in pcode]
    n = len(labels)
    scores: dict[int, dict[str, dict[str, dict[str, np.ndarray]]]] = {}
    scores[42] = {}
    for arm in ARMS:
        scores[42][arm] = {}
        for proto, prefix in (("A", "A"), ("B", "B")):
            scores[42][arm][proto] = {
                "p5": locked[f"{prefix}__{arm}__p5"].astype(np.float64),
                "knn": locked[f"{prefix}__{arm}__knn"].astype(np.float64),
            }
    print("loaded seed 42 from v3e", flush=True)

    for base in NEW_BASES:
        scores[base] = {
            arm: {proto: {"p5": np.full(n, np.nan), "knn": np.full(n, np.nan)} for proto in ("A", "B")}
            for arm in ARMS
        }
        for fold in range(5):
            val_f = (fold + 1) % 5
            te = np.where(folds == fold)[0]
            tr = np.where((folds != fold) & (folds != val_f))[0]
            cfg = cfg_for(fold)
            cfg.seed = training_seed(base, fold)
            y_tr = torch.from_numpy(labels[tr]).to("cuda:0")
            counts = torch.bincount(y_tr, minlength=2).float().clamp(min=1.0)
            class_weights = (counts.sum() / (counts.numel() * counts)).to("cuda:0")
            x_fit = torch.from_numpy(e_fit[tr]).to("cuda:0")
            x_aux = torch.from_numpy(e_fov[tr]).to("cuda:0")
            splits = {"A": (te, tr), "B": (te[first[te]], tr[first[tr]])}

            trunk, _, info = train_custom("residual", "nca", x_fit, x_aux, y_tr, cfg, class_weights)
            if info.get("failed"):
                raise RuntimeError(f"residual NCA failed seed {base} fold {fold}: {info}")
            z = embed_all(trunk, e_fit, e_fov)
            for proto, (queries, gallery) in splits.items():
                p5, knn = pack_rank(z, queries, gallery, labels, pcode, n)
                scores[base]["residual_nca"][proto]["p5"][queries] = p5[queries]
                scores[base]["residual_nca"][proto]["knn"][queries] = knn[queries]
            cancer = labels[te] == 1
            local = scores[base]["residual_nca"]["A"]["p5"][te]
            print(
                f"seed {base} fold {fold} residual_nca cancerP5={float(np.mean(local[cancer])):.4f} torchSeed={cfg.seed}",
                flush=True,
            )
            del trunk
            torch.cuda.empty_cache()

            trunk, _, info = train_variant("hard_morph", x_fit, x_aux, y_tr, cfg, class_weights)
            if info.get("failed"):
                raise RuntimeError(f"hard morph failed seed {base} fold {fold}: {info}")
            z = embed_all(trunk, e_fit, e_fov)
            for proto, (queries, gallery) in splits.items():
                p5, knn = pack_rank(z, queries, gallery, labels, pcode, n)
                scores[base]["nca_hard_morph"][proto]["p5"][queries] = p5[queries]
                scores[base]["nca_hard_morph"][proto]["knn"][queries] = knn[queries]
            local = scores[base]["nca_hard_morph"]["A"]["p5"][te]
            print(
                f"seed {base} fold {fold} nca_hard_morph cancerP5={float(np.mean(local[cancer])):.4f} loss={info['finalEpochLoss']:.4f}",
                flush=True,
            )
            del trunk, x_fit, x_aux, y_tr, class_weights
            torch.cuda.empty_cache()

    summaries = {}
    per_seed = {}
    for proto, mask in (
        ("A", np.ones(n, dtype=bool)),
        ("B", np.isfinite(scores[42]["residual_nca"]["B"]["p5"])),
    ):
        summaries[proto] = {}
        per_seed[proto] = {}
        for base in ALL_BASES:
            per_seed[proto][str(base)] = {}
            for arm in ARMS:
                per_seed[proto][str(base)][arm] = point_row(
                    scores[base][arm][proto]["p5"], scores[base][arm][proto]["knn"], labels, mask
                )
            per_seed[proto][str(base)]["hardMinusNca"] = {
                "cancerP5": paired_boot(
                    scores[base]["nca_hard_morph"][proto]["p5"],
                    scores[base]["residual_nca"][proto]["p5"],
                    labels,
                    subjects,
                    "cancerP5",
                ),
                "prAuc": paired_boot(
                    scores[base]["nca_hard_morph"][proto]["knn"],
                    scores[base]["residual_nca"][proto]["knn"],
                    labels,
                    subjects,
                    "prAuc",
                ),
            }
        for arm in ARMS:
            rows = [per_seed[proto][str(b)][arm] for b in ALL_BASES]
            summaries[proto][arm] = {
                key: float(np.mean([row[key] for row in rows]))
                for key in ("cancerP5", "macroP5", "benignP5", "p5", "rocAuc", "prAuc")
            }
            summaries[proto][arm]["seedMinCancerP5"] = float(min(row["cancerP5"] for row in rows))
            summaries[proto][arm]["seedMaxCancerP5"] = float(max(row["cancerP5"] for row in rows))
            summaries[proto][arm]["seedMinPrAuc"] = float(min(row["prAuc"] for row in rows))
            summaries[proto][arm]["seedMaxPrAuc"] = float(max(row["prAuc"] for row in rows))

    family = {
        "hard_minus_nca_cancerP5": confirmatory(
            "cancerP5",
            {b: scores[b]["nca_hard_morph"]["A"]["p5"] for b in ALL_BASES},
            {b: scores[b]["residual_nca"]["A"]["p5"] for b in ALL_BASES},
            labels,
            subjects,
            np.ones(n, dtype=bool),
        ),
        "hard_minus_nca_prAuc": confirmatory(
            "prAuc",
            {b: scores[b]["nca_hard_morph"]["A"]["knn"] for b in ALL_BASES},
            {b: scores[b]["residual_nca"]["A"]["knn"] for b in ALL_BASES},
            labels,
            subjects,
            np.ones(n, dtype=bool),
        ),
    }
    adj = holm({k: v["pValue"] for k, v in family.items()})
    for k in family:
        family[k]["pHolm"] = adj[k]
    secondary_b = {
        "hard_minus_nca_cancerP5": confirmatory(
            "cancerP5",
            {b: scores[b]["nca_hard_morph"]["B"]["p5"] for b in ALL_BASES},
            {b: scores[b]["residual_nca"]["B"]["p5"] for b in ALL_BASES},
            labels,
            subjects,
            np.isfinite(scores[42]["residual_nca"]["B"]["p5"]),
        ),
        "hard_minus_nca_prAuc": confirmatory(
            "prAuc",
            {b: scores[b]["nca_hard_morph"]["B"]["knn"] for b in ALL_BASES},
            {b: scores[b]["residual_nca"]["B"]["knn"] for b in ALL_BASES},
            labels,
            subjects,
            np.isfinite(scores[42]["residual_nca"]["B"]["knn"]),
        ),
    }
    small_mask = (labels == 1) & (diams <= 15.0)
    small = small_diff(
        {b: scores[b]["nca_hard_morph"]["A"]["p5"] for b in ALL_BASES},
        {b: scores[b]["residual_nca"]["A"]["p5"] for b in ALL_BASES},
        small_mask,
        subjects,
    )
    report = {
        "schema": "v3e-multiseed-hard-morph",
        "elapsedSeconds": round(time.time() - t0, 1),
        "gpu": torch.cuda.get_device_name(0),
        "bases": list(ALL_BASES),
        "seed42Source": "v3e locked scores",
        "newTrainingSeed": "base * 10 + fold",
        "seed42TrainingSeed": "42 + fold",
        "hardMorphTemperature": 0.05,
        "split": "v3c patient folds, unchanged",
        "confirmatory": "mean of five seed-level metrics, protocol A, patient-cluster bootstrap",
        "rdTargetsAreNotThresholds": True,
        "holmFamily": family,
        "protocolBUnadjusted": secondary_b,
        "proxyLe15": small,
        "meanOverSeeds": summaries,
        "perSeed": per_seed,
    }
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    arrays = {}
    for base in ALL_BASES:
        for arm in ARMS:
            for proto in ("A", "B"):
                arrays[f"{proto}__{base}__{arm}__p5"] = scores[base][arm][proto]["p5"]
                arrays[f"{proto}__{base}__{arm}__knn"] = scores[base][arm][proto]["knn"]
    np.savez_compressed(
        OUT / "oof_scores.npz",
        labels=labels,
        folds=folds,
        anon_patient=pcode,
        first_nodule=first,
        proxy_diameter_mm=diams.astype(np.float32),
        **arrays,
    )
    print(json.dumps({
        "elapsed": report["elapsedSeconds"],
        "meanA": summaries["A"],
        "family": {k: {"diff": family[k]["diff"], "ci95": family[k]["ci95"], "p": family[k]["pValue"], "pHolm": family[k]["pHolm"]} for k in family},
        "protocolB": {k: {"diff": secondary_b[k]["diff"], "ci95": secondary_b[k]["ci95"], "p": secondary_b[k]["pValue"]} for k in secondary_b},
        "small": small,
    }, indent=2), flush=True)


if __name__ == "__main__":
    main()
