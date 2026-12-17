#!/usr/bin/env python3
"""Frozen unweighted linear head on the seed-42 Hard Morph embedding.

v3e did not save embeddings. The trunk is retrained with the v3e
train_variant(..., "hard_morph") path, seed 42+fold, same patient folds.
The head is not fit unless the reproduced protocol-A Cancer P@5 matches
0.42990990990990996 within 1e-6 and the reproduced kNN PR-AUC matches the
locked v3e value within 1e-6. Protocol B Cancer P@5 and kNN PR-AUC must
match within the same tolerance. A failed check writes report.json and raises.

The head is the v3e frozen-head recipe: unweighted cross-entropy, 35 epochs,
AdamW at the trunk learning rate and weight decay, seed+1000, batch 256,
gradient clip 2.0. No class weights. The trunk is already in eval mode and
is not updated. Ranking score is the class-1 logit.

Holm family, protocol A only, two tests, patient-cluster bootstrap 5000,
RNG seed 42:
  head PR-AUC minus locked Hard Morph kNN PR-AUC
  head PR-AUC minus locked Residual NCA kNN PR-AUC
Protocol B uses those two contrasts without Holm. ROC-AUC contrasts on A and
B are descriptive and are not in the family. R&D targets are not thresholds.
No calibration module, no second hard-negative term, no external cohort.
"""
from __future__ import annotations

import json
import time
from pathlib import Path

import numpy as np
import torch

from experiments.run_luna25_v3c_protocol import class_summary, holm, paired_boot
from experiments.run_luna25_v3d_loss_ablation import (
    cfg_for,
    embed_all,
    l2_rows,
    rank_from_scores,
    used_mib,
)
from experiments.run_luna25_v3e_nca_extensions import (
    apply_head_to_embeddings,
    train_frozen_head,
    train_variant,
)

CACHE = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25/cache")
V3C = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3c-protocol-evaluation/oof_scores.npz")
V3E = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-nca-extensions")
OUT = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-hardmorph-frozen-head")
LOCKED_A_CANCER = 0.42990990990990996
TOL = 1e-6


def cancer_mean(p5: np.ndarray, labels: np.ndarray) -> float:
    return float(np.mean(p5[np.isfinite(p5) & (labels == 1)]))


def ranking_summary(score: np.ndarray, labels: np.ndarray, mask: np.ndarray | None = None) -> dict:
    use = np.isfinite(score) if mask is None else (mask & np.isfinite(score))
    row = class_summary(score, labels, use)
    return {
        "n": row["n"],
        "nCancer": row["nCancer"],
        "rocAuc": row["rocAuc"],
        "prAuc": row["prAuc"],
        "sensAt90Spec": row["sensAt90Spec"],
    }


def pack(result: dict) -> dict:
    out = {
        "diff": float(result["diff"]),
        "ci95": [float(x) for x in result["ci95"]],
        "pValue": float(result["pValue"]),
        "nEffective": int(result["nEffective"]),
    }
    return out


def main() -> None:
    if not torch.cuda.is_available():
        raise RuntimeError("CUDA is not available")
    if used_mib() > 2048:
        raise RuntimeError(f"GPU 0 occupied: {used_mib()} MiB")
    torch.backends.cudnn.benchmark = False
    t0 = time.time()
    OUT.mkdir(parents=True, exist_ok=True)

    held = np.load(V3C)
    labels = held["labels"].astype(np.int64)
    folds = held["folds"].astype(np.int64)
    pcode = held["anon_patient"].astype(np.int64)
    first = held["first_nodule"].astype(bool)
    diams = held["proxy_diameter_mm"].astype(np.float64)
    e_fit = np.load(CACHE / "luna25_fit512.npy").astype(np.float32)
    e_fov = np.load(CACHE / "luna25_fov32_64.npy").astype(np.float32)
    if e_fit.shape != (6163, 1024) or e_fov.shape != (6163, 1024):
        raise RuntimeError(f"unexpected feature shapes {e_fit.shape} {e_fov.shape}")
    locked = np.load(V3E / "oof_scores.npz")
    locked_report = json.loads((V3E / "report.json").read_text(encoding="utf-8"))
    report_cancer = float(locked_report["summaries"]["A_all_records"]["nca_hard_morph"]["cancerP5"])
    report_pr = float(locked_report["summaries"]["A_all_records"]["nca_hard_morph"]["prAuc"])
    if abs(report_cancer - LOCKED_A_CANCER) > 1e-12:
        raise RuntimeError(f"v3e report Cancer P@5 moved: {report_cancer}")
    subjects = [str(int(s)) for s in pcode]
    n = len(labels)
    rep = {
        "A": {"p5": np.full(n, np.nan), "knn": np.full(n, np.nan)},
        "B": {"p5": np.full(n, np.nan), "knn": np.full(n, np.nan)},
    }
    embeddings: list[np.ndarray | None] = [None] * 5
    trunk_info: list[dict] = []

    for fold in range(5):
        val_f = (fold + 1) % 5
        te = np.where(folds == fold)[0]
        tr = np.where((folds != fold) & (folds != val_f))[0]
        cfg = cfg_for(fold)
        if cfg.seed != 42 + fold:
            raise RuntimeError(f"seed drifted: {cfg.seed}")
        y_tr = torch.from_numpy(labels[tr]).to("cuda:0")
        counts = torch.bincount(y_tr, minlength=2).float().clamp(min=1.0)
        class_weights = (counts.sum() / (counts.numel() * counts)).to("cuda:0")
        x_fit = torch.from_numpy(e_fit[tr]).to("cuda:0")
        x_aux = torch.from_numpy(e_fov[tr]).to("cuda:0")
        trunk, extra, info = train_variant("hard_morph", x_fit, x_aux, y_tr, cfg, class_weights)
        trunk_info.append({
            "fold": fold,
            "failed": bool(info["failed"]),
            "error": info["error"],
            "finalEpochLoss": info["finalEpochLoss"],
        })
        if info["failed"] or extra is not None:
            raise RuntimeError(f"fold {fold} hard_morph failed: {info['error']}")
        z = embed_all(trunk, e_fit, e_fov)
        embeddings[fold] = z
        zn = l2_rows(z)
        specs = {
            "A": (te, tr),
            "B": (te[first[te]], tr[first[tr]]),
        }
        for key, (queries, gallery) in specs.items():
            ranked = rank_from_scores(
                zn[queries] @ zn[gallery].T,
                labels[gallery],
                labels[queries],
                pcode[gallery],
                unique_patient=False,
            )
            rep[key]["p5"][queries] = ranked["p5"]
            rep[key]["knn"][queries] = ranked["knnCancerScore"]
        cancer = labels[te] == 1
        local = rank_from_scores(
            zn[te] @ zn[tr].T, labels[tr], labels[te], pcode[tr], unique_patient=False
        )
        print(
            f"fold {fold} hard_morph cancerP5={float(np.mean(local['p5'][cancer])):.4f} "
            f"loss={info['finalEpochLoss']:.4f}",
            flush=True,
        )
        del trunk, x_fit, x_aux, y_tr, class_weights
        torch.cuda.empty_cache()

    checks = {}
    ok = True
    for key, arm in (("A", "A"), ("B", "B")):
        for field, locked_name in (("p5", "p5"), ("knn", "knn")):
            got = rep[key][field]
            ref = locked[f"{arm}__nca_hard_morph__{locked_name}"].astype(np.float64)
            same_mask = bool(np.array_equal(np.isfinite(got), np.isfinite(ref)))
            if field == "p5":
                delta = cancer_mean(got, labels) - cancer_mean(ref, labels)
            else:
                delta = ranking_summary(got, labels)["prAuc"] - ranking_summary(ref, labels)["prAuc"]
            passed = same_mask and abs(delta) <= TOL
            checks[f"{key}_{field}"] = {
                "delta": float(delta),
                "sameFiniteMask": same_mask,
                "passed": passed,
            }
            ok = ok and passed
    a_pr_locked = float(ranking_summary(locked["A__nca_hard_morph__knn"].astype(np.float64), labels)["prAuc"])
    if abs(a_pr_locked - report_pr) > 1e-12:
        raise RuntimeError(f"v3e npz PR-AUC moved: {a_pr_locked}")

    reproduction = {
        "tolerance": TOL,
        "lockedCancerP5": LOCKED_A_CANCER,
        "lockedPrAuc": report_pr,
        "checks": checks,
        "passed": ok,
    }
    if not ok:
        report = {
            "schema": "v3e-hardmorph-frozen-head",
            "elapsedSeconds": time.time() - t0,
            "reproduction": reproduction,
            "headTrained": False,
            "rdTargetsAreNotThresholds": True,
        }
        (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
        print("REPRODUCTION_FAIL", json.dumps(checks), flush=True)
        raise RuntimeError("reproduced Hard Morph does not match locked v3e")

    print(
        f"REPRODUCTION_OK cancerDelta={checks['A_p5']['delta']} prDelta={checks['A_knn']['delta']}",
        flush=True,
    )

    head_score = np.full(n, np.nan, dtype=np.float64)
    head_info: list[dict] = []
    for fold in range(5):
        val_f = (fold + 1) % 5
        te = np.where(folds == fold)[0]
        tr = np.where((folds != fold) & (folds != val_f))[0]
        cfg = cfg_for(fold)
        z = embeddings[fold]
        assert z is not None
        head, info = train_frozen_head(z[tr], labels[tr], cfg)
        head_info.append({
            "fold": fold,
            "seed": int(cfg.seed + 1000),
            "failed": bool(info["failed"]),
            "error": info["error"],
            "finalEpochLoss": info["finalEpochLoss"],
        })
        if info["failed"]:
            report = {
                "schema": "v3e-hardmorph-frozen-head",
                "elapsedSeconds": time.time() - t0,
                "reproduction": reproduction,
                "headTrained": False,
                "headInfo": head_info,
                "rdTargetsAreNotThresholds": True,
            }
            (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
            print(f"HEAD_FAIL fold {fold} {info['error']}", flush=True)
            raise RuntimeError(f"fold {fold} head failed")
        scored = apply_head_to_embeddings(head, z)
        head_score[te] = scored[te]
        print(f"fold {fold} head loss={info['finalEpochLoss']:.4f}", flush=True)
        del head
        embeddings[fold] = None
        torch.cuda.empty_cache()
    if not np.isfinite(head_score).all():
        raise RuntimeError("head scores are incomplete")

    hard_a = locked["A__nca_hard_morph__knn"].astype(np.float64)
    nca_a = locked["A__residual_nca__knn"].astype(np.float64)
    hard_b = locked["B__nca_hard_morph__knn"].astype(np.float64)
    nca_b = locked["B__residual_nca__knn"].astype(np.float64)
    family = {
        "head_minus_hard_prAuc": pack(paired_boot(head_score, hard_a, labels, subjects, "prAuc")),
        "head_minus_nca_prAuc": pack(paired_boot(head_score, nca_a, labels, subjects, "prAuc")),
    }
    adj = holm({k: v["pValue"] for k, v in family.items()})
    for key, value in adj.items():
        family[key]["pHolm"] = float(value)
    protocol_b = {
        "head_minus_hard_prAuc": pack(paired_boot(head_score, hard_b, labels, subjects, "prAuc")),
        "head_minus_nca_prAuc": pack(paired_boot(head_score, nca_b, labels, subjects, "prAuc")),
    }
    roc = {
        "A_head_minus_hard": pack(paired_boot(head_score, hard_a, labels, subjects, "rocAuc")),
        "A_head_minus_nca": pack(paired_boot(head_score, nca_a, labels, subjects, "rocAuc")),
        "B_head_minus_hard": pack(paired_boot(head_score, hard_b, labels, subjects, "rocAuc")),
        "B_head_minus_nca": pack(paired_boot(head_score, nca_b, labels, subjects, "rocAuc")),
    }
    report = {
        "schema": "v3e-hardmorph-frozen-head",
        "elapsedSeconds": float(time.time() - t0),
        "gpu": torch.cuda.get_device_name(0),
        "seed": "42+fold trunk, seed+1000 head",
        "split": "v3c patient folds, unchanged",
        "head": "unweighted linear CE on frozen Hard Morph embeddings",
        "holmFamily": "protocol A PR-AUC only, two tests",
        "rdTargetsAreNotThresholds": True,
        "reproduction": reproduction,
        "trunkInfo": trunk_info,
        "headInfo": head_info,
        "headTrained": True,
        "points": {
            "A": {
                "head": ranking_summary(head_score, labels),
                "hardMorphKnn": ranking_summary(hard_a, labels),
                "residualNcaKnn": ranking_summary(nca_a, labels),
            },
            "B": {
                "head": ranking_summary(head_score, labels, np.isfinite(hard_b)),
                "hardMorphKnn": ranking_summary(hard_b, labels),
                "residualNcaKnn": ranking_summary(nca_b, labels),
            },
        },
        "holmFamilyResults": family,
        "protocolBUnadjusted": protocol_b,
        "rocDescriptive": roc,
    }
    (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    np.savez_compressed(
        OUT / "oof_scores.npz",
        labels=labels,
        folds=folds,
        anon_patient=pcode,
        first_nodule=first,
        proxy_diameter_mm=diams,
        head_score=head_score.astype(np.float32),
    )
    print("REPORT_WRITTEN", flush=True)
    print(json.dumps({
        "elapsed": report["elapsedSeconds"],
        "family": {
            k: {"diff": family[k]["diff"], "ci95": family[k]["ci95"], "p": family[k]["pValue"], "pHolm": family[k]["pHolm"]}
            for k in family
        },
        "protocolB": {k: {"diff": protocol_b[k]["diff"], "ci95": protocol_b[k]["ci95"], "p": protocol_b[k]["pValue"]} for k in protocol_b},
        "pointsA": report["points"]["A"],
    }), flush=True)


if __name__ == "__main__":
    main()
