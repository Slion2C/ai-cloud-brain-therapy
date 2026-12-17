#!/usr/bin/env python3
"""Unweighted linear head on frozen Fit-512 and FOV features.

One factor relative to the locked Hard Morph frozen head: the input vector.
Each modality is L2-normalized, then the two 1024-d vectors are concatenated.
That is the trunk input before the retrieval projection. The head recipe is
unchanged: unweighted cross-entropy, 35 epochs, AdamW, batch 256, clip 2.0,
seed 42+fold+1000. No class weights, no MLP, no proxy loss, no gate.

The trunk is not trained. Hard Morph retrieval is not refit.

Holm family, protocol A only, two PR-AUC tests, patient-cluster bootstrap
5000, RNG seed 42:
  this head minus the locked Hard Morph frozen-head score
  this head minus locked Residual NCA kNN
Protocol B uses the same two contrasts without Holm. ROC-AUC contrasts are
descriptive and are not in the family. R&D targets are not thresholds.

If the loaded Hard Morph head PR-AUC or Residual NCA kNN PR-AUC differs from
the locked report by more than 1e-6, write report.json and raise. The new
head is not trained against a drifted control.
"""
from __future__ import annotations

import json
import time
from pathlib import Path

import numpy as np
import torch

from experiments.run_luna25_v3c_protocol import class_summary, holm, paired_boot
from experiments.run_luna25_v3d_loss_ablation import cfg_for, l2_rows, used_mib
from experiments.run_luna25_v3e_nca_extensions import apply_head_to_embeddings, train_frozen_head

CACHE = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25/cache")
V3C = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3c-protocol-evaluation/oof_scores.npz")
V3E = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-nca-extensions")
HARD_HEAD = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-hardmorph-frozen-head")
OUT = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-fitfov-frozen-head")
LOCKED_HARD_HEAD_PR = 0.3060882020624154
LOCKED_NCA_PR = 0.43602754573711106
TOL = 1e-6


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
    return {
        "diff": float(result["diff"]),
        "ci95": [float(x) for x in result["ci95"]],
        "pValue": float(result["pValue"]),
        "nEffective": int(result["nEffective"]),
    }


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
    if e_fit.shape != (6163, 1024) or e_fov.shape != (6163, 1024) or len(labels) != 6163:
        raise RuntimeError(f"unexpected shapes {e_fit.shape} {e_fov.shape} {len(labels)}")
    features = np.concatenate([l2_rows(e_fit), l2_rows(e_fov)], axis=1).astype(np.float32)
    if features.shape != (6163, 2048):
        raise RuntimeError(f"feature dim changed: {features.shape}")

    hard_npz = np.load(HARD_HEAD / "oof_scores.npz")
    hard_report = json.loads((HARD_HEAD / "report.json").read_text(encoding="utf-8"))
    v3e = np.load(V3E / "oof_scores.npz")
    hard_head = hard_npz["head_score"].astype(np.float64)
    nca_a = v3e["A__residual_nca__knn"].astype(np.float64)
    nca_b = v3e["B__residual_nca__knn"].astype(np.float64)
    hard_pr = float(ranking_summary(hard_head, labels)["prAuc"])
    nca_pr = float(ranking_summary(nca_a, labels)["prAuc"])
    report_hard = float(hard_report["points"]["A"]["head"]["prAuc"])
    report_nca = float(hard_report["points"]["A"]["residualNcaKnn"]["prAuc"])
    checks = {
        "hardHeadPrMinusReport": hard_pr - report_hard,
        "hardHeadPrMinusLock": hard_pr - LOCKED_HARD_HEAD_PR,
        "ncaPrMinusReport": nca_pr - report_nca,
        "ncaPrMinusLock": nca_pr - LOCKED_NCA_PR,
    }
    ok = all(abs(v) <= TOL for v in checks.values())
    if abs(report_hard - LOCKED_HARD_HEAD_PR) > 1e-12 or abs(report_nca - LOCKED_NCA_PR) > 1e-12:
        ok = False
    if not ok:
        report = {
            "schema": "v3e-fitfov-frozen-head",
            "elapsedSeconds": time.time() - t0,
            "controlCheck": {k: float(v) for k, v in checks.items()},
            "headTrained": False,
            "rdTargetsAreNotThresholds": True,
        }
        (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
        print("CONTROL_FAIL", json.dumps(checks), flush=True)
        raise RuntimeError("locked controls moved")
    print(
        f"CONTROL_OK hardDelta={checks['hardHeadPrMinusLock']} ncaDelta={checks['ncaPrMinusLock']}",
        flush=True,
    )

    subjects = [str(int(s)) for s in pcode]
    n = len(labels)
    head_score = np.full(n, np.nan, dtype=np.float64)
    head_info = []
    for fold in range(5):
        val_f = (fold + 1) % 5
        te = np.where(folds == fold)[0]
        tr = np.where((folds != fold) & (folds != val_f))[0]
        cfg = cfg_for(fold)
        if cfg.seed != 42 + fold:
            raise RuntimeError(f"seed drifted: {cfg.seed}")
        head, info = train_frozen_head(features[tr], labels[tr], cfg)
        head_info.append({
            "fold": fold,
            "seed": int(cfg.seed + 1000),
            "failed": bool(info["failed"]),
            "error": info["error"],
            "finalEpochLoss": info["finalEpochLoss"],
            "trainRows": int(len(tr)),
            "testRows": int(len(te)),
        })
        if info["failed"]:
            report = {
                "schema": "v3e-fitfov-frozen-head",
                "elapsedSeconds": time.time() - t0,
                "controlCheck": {k: float(v) for k, v in checks.items()},
                "headInfo": head_info,
                "headTrained": False,
                "rdTargetsAreNotThresholds": True,
            }
            (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
            print(f"HEAD_FAIL fold {fold} {info['error']}", flush=True)
            raise RuntimeError(f"fold {fold} head failed")
        scored = apply_head_to_embeddings(head, features)
        head_score[te] = scored[te]
        print(f"fold {fold} head loss={info['finalEpochLoss']:.4f}", flush=True)
        del head
        torch.cuda.empty_cache()
    if not np.isfinite(head_score).all():
        raise RuntimeError("head scores are incomplete")

    bmask = np.isfinite(nca_b)
    family = {
        "fitfov_minus_hardHead_prAuc": pack(paired_boot(head_score, hard_head, labels, subjects, "prAuc")),
        "fitfov_minus_ncaKnn_prAuc": pack(paired_boot(head_score, nca_a, labels, subjects, "prAuc")),
    }
    adj = holm({k: v["pValue"] for k, v in family.items()})
    for key, value in adj.items():
        family[key]["pHolm"] = float(value)
    protocol_b = {
        "fitfov_minus_hardHead_prAuc": pack(
            paired_boot(np.where(bmask, head_score, np.nan), np.where(bmask, hard_head, np.nan), labels, subjects, "prAuc")
        ),
        "fitfov_minus_ncaKnn_prAuc": pack(paired_boot(head_score, nca_b, labels, subjects, "prAuc")),
    }
    roc = {
        "A_fitfov_minus_hardHead": pack(paired_boot(head_score, hard_head, labels, subjects, "rocAuc")),
        "A_fitfov_minus_ncaKnn": pack(paired_boot(head_score, nca_a, labels, subjects, "rocAuc")),
        "B_fitfov_minus_hardHead": pack(
            paired_boot(np.where(bmask, head_score, np.nan), np.where(bmask, hard_head, np.nan), labels, subjects, "rocAuc")
        ),
        "B_fitfov_minus_ncaKnn": pack(paired_boot(head_score, nca_b, labels, subjects, "rocAuc")),
    }
    report = {
        "schema": "v3e-fitfov-frozen-head",
        "elapsedSeconds": float(time.time() - t0),
        "gpu": torch.cuda.get_device_name(0),
        "input": "L2 Fit-512 concatenated with L2 FOV-32/64, frozen, 2048-d",
        "head": "unweighted linear CE, seed 42+fold+1000",
        "split": "v3c patient folds, unchanged",
        "holmFamily": "protocol A PR-AUC only, two tests",
        "rdTargetsAreNotThresholds": True,
        "controlCheck": {k: float(v) for k, v in checks.items()},
        "headInfo": head_info,
        "headTrained": True,
        "points": {
            "A": {
                "fitFovHead": ranking_summary(head_score, labels),
                "hardMorphHead": ranking_summary(hard_head, labels),
                "residualNcaKnn": ranking_summary(nca_a, labels),
            },
            "B": {
                "fitFovHead": ranking_summary(head_score, labels, bmask),
                "hardMorphHead": ranking_summary(hard_head, labels, bmask),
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
            k: {
                "diff": family[k]["diff"],
                "ci95": family[k]["ci95"],
                "p": family[k]["pValue"],
                "pHolm": family[k]["pHolm"],
            }
            for k in family
        },
        "pointsA": report["points"]["A"],
    }), flush=True)


if __name__ == "__main__":
    main()
