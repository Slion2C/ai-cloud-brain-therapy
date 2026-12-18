#!/usr/bin/env python3
"""Independent projections from frozen Fit-512 and FOV. Validation screen.

Each arm is a separate module. No parameters are shared, and no score is
gated or averaged. This run asks whether that separation produces anything
beyond the models already trained. If Hard Morph, Proxy-Anchor, and Linear CE
match their locked runs, the outcome is a validation, not a new method.

Arms, all seed 42+fold, 35 epochs, batch 256, AdamW, cosine, clip 2.0:
  hard_morph: v3e train_variant residual Hard Morph NCA, class weights on,
    Fit-512 bias temperature 0.05.
  residual_nca: v3d train_custom residual NCA. Diagnostic control only.
  proxy_anchor: v3d residual Proxy-Anchor, alpha 32, margin 0.1.
  linear_ce: v3d linear map plus unweighted CE.

Holm family, protocol A only, three tests, patient-cluster bootstrap 5000,
RNG seed 42:
  hard_morph Cancer P@5 minus locked v3e Hard Morph Cancer P@5
  proxy_anchor kNN PR-AUC minus locked Residual NCA kNN PR-AUC
  linear_ce kNN PR-AUC minus locked Residual NCA kNN PR-AUC
Direct logits are auxiliary. They are not mixed into the kNN column and they
are not in the Holm family. Protocol B repeats the three contrasts without
Holm. Neighborhood summaries are descriptive. R&D targets are not thresholds.
No 3D encoder, no gate, no new loss.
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
    pair_diagnostics,
    rank_from_scores,
    supplementary_score,
    train_custom,
    used_mib,
)
from experiments.run_luna25_v3e_nca_extensions import train_variant

CACHE = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25/cache")
V3C = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3c-protocol-evaluation/oof_scores.npz")
V3D = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3d-metric-learning-ablation")
V3E = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-nca-extensions")
OUT = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-independent-heads")
LOCKED_HARD_CANCER = 0.42990990990990996
LOCKED_NCA_PR = 0.43602754573711106
LOCKED_NCA_CANCER = 0.3949549549549549
TOL = 1e-6
ARMS = ("hard_morph", "residual_nca", "proxy_anchor", "linear_ce")
TRAIN = {
    "residual_nca": ("residual", "nca"),
    "proxy_anchor": ("residual", "proxy_anchor"),
    "linear_ce": ("linear", "ce"),
}


def cancer_mean(p5: np.ndarray, labels: np.ndarray) -> float:
    return float(np.mean(p5[np.isfinite(p5) & (labels == 1)]))


def ranking_summary(score: np.ndarray, labels: np.ndarray, mask: np.ndarray | None = None) -> dict:
    use = np.isfinite(score) if mask is None else (mask & np.isfinite(score))
    row = class_summary(score, labels, use)
    return {
        "n": int(row["n"]),
        "nCancer": int(row["nCancer"]),
        "rocAuc": None if row["rocAuc"] is None else float(row["rocAuc"]),
        "prAuc": None if row["prAuc"] is None else float(row["prAuc"]),
        "sensAt90Spec": None if row["sensAt90Spec"] is None else float(row["sensAt90Spec"]),
    }


def plain(obj):
    if isinstance(obj, dict):
        return {str(k): plain(v) for k, v in obj.items()}
    if isinstance(obj, (list, tuple)):
        return [plain(v) for v in obj]
    if isinstance(obj, (np.floating, np.integer)):
        return obj.item()
    if isinstance(obj, np.ndarray):
        return obj.tolist()
    return obj


def pack(result: dict) -> dict:
    return {
        "diff": float(result["diff"]),
        "ci95": [float(x) for x in result["ci95"]],
        "pValue": float(result["pValue"]),
        "nEffective": int(result["nEffective"]),
    }


def cancer_frac_at_k(sim: np.ndarray, gallery_y: np.ndarray, k: int) -> np.ndarray:
    k = min(k, sim.shape[1])
    chosen = np.argpartition(-sim, kth=k - 1, axis=1)[:, :k]
    return gallery_y[chosen].mean(axis=1).astype(np.float64)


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
    v3d_report = json.loads((V3D / "report.json").read_text(encoding="utf-8"))
    v3e_report = json.loads((V3E / "report.json").read_text(encoding="utf-8"))
    hard_lock = float(v3e_report["summaries"]["A_all_records"]["nca_hard_morph"]["cancerP5"])
    nca_lock_cancer = float(v3e_report["summaries"]["A_all_records"]["residual_nca"]["cancerP5"])
    nca_lock_pr = float(v3e_report["summaries"]["A_all_records"]["residual_nca"]["prAuc"])
    if abs(hard_lock - LOCKED_HARD_CANCER) > 1e-12 or abs(nca_lock_pr - LOCKED_NCA_PR) > 1e-12:
        raise RuntimeError("locked report values moved")
    if abs(nca_lock_cancer - LOCKED_NCA_CANCER) > 1e-12:
        raise RuntimeError("locked NCA Cancer P@5 moved")

    n = len(labels)
    subjects = [str(int(s)) for s in pcode]
    store = {
        arm: {
            "A_p5": np.full(n, np.nan),
            "A_knn": np.full(n, np.nan),
            "B_p5": np.full(n, np.nan),
            "B_knn": np.full(n, np.nan),
            "A_top5": np.full(n, np.nan),
            "A_top20": np.full(n, np.nan),
            "aux": np.full(n, np.nan),
        }
        for arm in ARMS
    }
    oof_z = {arm: np.full((n, 1024), np.nan, dtype=np.float32) for arm in ARMS}
    train_info = []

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
        specs = {"A": (te, tr), "B": (te[first[te]], tr[first[tr]])}
        for arm in ARMS:
            if arm == "hard_morph":
                trunk, extra, info = train_variant("hard_morph", x_fit, x_aux, y_tr, cfg, class_weights)
                loss_name = None
            else:
                kind, loss_name = TRAIN[arm]
                trunk, extra, info = train_custom(kind, loss_name, x_fit, x_aux, y_tr, cfg, class_weights)
            train_info.append({
                "fold": fold,
                "arm": arm,
                "failed": bool(info["failed"]),
                "error": info["error"],
                "finalEpochLoss": info["finalEpochLoss"],
            })
            if info["failed"]:
                partial = {
                    "schema": "v3e-independent-heads",
                    "elapsedSeconds": time.time() - t0,
                    "headTrained": False,
                    "trainInfo": train_info,
                    "rdTargetsAreNotThresholds": True,
                }
                (OUT / "report.json").write_text(json.dumps(partial, indent=2), encoding="utf-8")
                print(f"TRAIN_FAIL {arm} fold {fold} {info['error']}", flush=True)
                raise RuntimeError(f"{arm} fold {fold} failed")
            z = embed_all(trunk, e_fit, e_fov)
            oof_z[arm][te] = z[te]
            zn = l2_rows(z)
            for key, (queries, gallery) in specs.items():
                sim = zn[queries] @ zn[gallery].T
                ranked = rank_from_scores(sim, labels[gallery], labels[queries], pcode[gallery], unique_patient=False)
                store[arm][f"{key}_p5"][queries] = ranked["p5"]
                store[arm][f"{key}_knn"][queries] = ranked["knnCancerScore"]
                if key == "A":
                    store[arm]["A_top5"][queries] = cancer_frac_at_k(sim, labels[gallery].astype(np.float64), 5)
                    store[arm]["A_top20"][queries] = cancer_frac_at_k(sim, labels[gallery].astype(np.float64), 20)
            if loss_name in {"ce", "proxy_anchor"}:
                aux = supplementary_score(loss_name, trunk, extra, e_fit, e_fov)
                store[arm]["aux"][te] = aux[te]
            cancer = labels[te] == 1
            local = float(np.mean(store[arm]["A_p5"][te][cancer]))
            print(f"fold {fold} {arm} cancerP5={local:.4f} loss={info['finalEpochLoss']:.4f}", flush=True)
            del trunk, extra, z
            torch.cuda.empty_cache()
        del x_fit, x_aux, y_tr, class_weights
        torch.cuda.empty_cache()

    def arm_point(arm: str, protocol: str) -> dict:
        p5 = store[arm][f"{protocol}_p5"]
        knn = store[arm][f"{protocol}_knn"]
        mask = np.isfinite(p5) & np.isfinite(knn)
        row = ranking_summary(knn, labels, mask)
        row["cancerP5"] = cancer_mean(p5, labels)
        return row

    validation = {
        "hardMorphCancerP5MinusLock": cancer_mean(store["hard_morph"]["A_p5"], labels) - LOCKED_HARD_CANCER,
        "residualNcaCancerP5MinusLock": cancer_mean(store["residual_nca"]["A_p5"], labels) - LOCKED_NCA_CANCER,
        "residualNcaPrMinusLock": ranking_summary(store["residual_nca"]["A_knn"], labels)["prAuc"] - LOCKED_NCA_PR,
    }
    v3d_a = v3d_report["summaries"]["A_all_records"]
    for arm in ("proxy_anchor", "linear_ce"):
        validation[f"{arm}CancerP5MinusV3d"] = arm_point(arm, "A")["cancerP5"] - float(v3d_a[arm]["cancerP5"])
        validation[f"{arm}PrMinusV3d"] = arm_point(arm, "A")["prAuc"] - float(v3d_a[arm]["prAuc"])
    validation_pass = {k: abs(v) <= TOL for k, v in validation.items()}
    print("VALIDATION", json.dumps({k: float(v) for k, v in validation.items()}), flush=True)

    hard_a = locked["A__nca_hard_morph__p5"].astype(np.float64)
    nca_a = locked["A__residual_nca__knn"].astype(np.float64)
    hard_b = locked["B__nca_hard_morph__p5"].astype(np.float64)
    nca_b = locked["B__residual_nca__knn"].astype(np.float64)
    family = {
        "hardMorph_minus_locked_cancerP5": pack(paired_boot(store["hard_morph"]["A_p5"], hard_a, labels, subjects, "cancerP5")),
        "proxyAnchor_minus_nca_prAuc": pack(paired_boot(store["proxy_anchor"]["A_knn"], nca_a, labels, subjects, "prAuc")),
        "linearCe_minus_nca_prAuc": pack(paired_boot(store["linear_ce"]["A_knn"], nca_a, labels, subjects, "prAuc")),
    }
    adj = holm({k: v["pValue"] for k, v in family.items()})
    for key, value in adj.items():
        family[key]["pHolm"] = float(value)
    protocol_b = {
        "hardMorph_minus_locked_cancerP5": pack(paired_boot(store["hard_morph"]["B_p5"], hard_b, labels, subjects, "cancerP5")),
        "proxyAnchor_minus_nca_prAuc": pack(paired_boot(store["proxy_anchor"]["B_knn"], nca_b, labels, subjects, "prAuc")),
        "linearCe_minus_nca_prAuc": pack(paired_boot(store["linear_ce"]["B_knn"], nca_b, labels, subjects, "prAuc")),
    }

    def stratum_mean(values: np.ndarray, query_label: int) -> float:
        m = np.isfinite(values) & (labels == query_label)
        return float(np.mean(values[m]))

    diagnostics = {}
    for arm in ARMS:
        z = oof_z[arm]
        if not np.isfinite(z).all():
            raise RuntimeError(f"missing embeddings for {arm}")
        diag = pair_diagnostics(z, labels)
        diag["cancerQueryTop5CancerFrac"] = stratum_mean(store[arm]["A_top5"], 1)
        diag["cancerQueryTop20CancerFrac"] = stratum_mean(store[arm]["A_top20"], 1)
        diag["benignQueryTop5CancerFrac"] = stratum_mean(store[arm]["A_top5"], 0)
        diag["benignQueryTop20CancerFrac"] = stratum_mean(store[arm]["A_top20"], 0)
        diagnostics[arm] = diag
        oof_z[arm] = None

    points = {"A": {}, "B": {}}
    auxiliary = {}
    for arm in ARMS:
        points["A"][arm] = arm_point(arm, "A")
        points["B"][arm] = arm_point(arm, "B")
        if np.isfinite(store[arm]["aux"]).any():
            auxiliary[arm] = {
                "A": ranking_summary(store[arm]["aux"], labels),
                "note": "Direct logit or proxy cosine. Not a kNN endpoint and not in the Holm family.",
            }
    report = {
        "schema": "v3e-independent-heads",
        "role": "validation of independent projections; not a combined method",
        "elapsedSeconds": float(time.time() - t0),
        "gpu": torch.cuda.get_device_name(0),
        "sharedParameters": False,
        "gate": False,
        "holmFamily": [
            "hardMorph Cancer P@5 minus locked Hard Morph",
            "proxyAnchor kNN PR-AUC minus locked Residual NCA",
            "linearCe kNN PR-AUC minus locked Residual NCA",
        ],
        "rdTargetsAreNotThresholds": True,
        "validation": {k: float(v) for k, v in validation.items()},
        "validationWithin1e-6": validation_pass,
        "reproducesLockedModels": bool(all(validation_pass.values())),
        "trainInfo": train_info,
        "points": points,
        "auxiliaryDirectScores": auxiliary,
        "holmFamilyResults": family,
        "protocolBUnadjusted": protocol_b,
        "neighborhoodDiagnostics": diagnostics,
    }
    (OUT / "report.json").write_text(json.dumps(plain(report), indent=2), encoding="utf-8")
    np.savez_compressed(
        OUT / "oof_scores.npz",
        labels=labels,
        folds=folds,
        anon_patient=pcode,
        first_nodule=first,
        proxy_diameter_mm=diams.astype(np.float32),
        **{f"{arm}__A_p5": store[arm]["A_p5"].astype(np.float32) for arm in ARMS},
        **{f"{arm}__A_knn": store[arm]["A_knn"].astype(np.float32) for arm in ARMS},
        **{f"{arm}__B_p5": store[arm]["B_p5"].astype(np.float32) for arm in ARMS},
        **{f"{arm}__B_knn": store[arm]["B_knn"].astype(np.float32) for arm in ARMS},
        **{f"{arm}__A_top5_cancer": store[arm]["A_top5"].astype(np.float32) for arm in ARMS},
        **{f"{arm}__A_top20_cancer": store[arm]["A_top20"].astype(np.float32) for arm in ARMS},
        **{f"{arm}__aux": store[arm]["aux"].astype(np.float32) for arm in ("proxy_anchor", "linear_ce")},
    )
    print("REPORT_WRITTEN", flush=True)
    print(json.dumps({
        "elapsed": report["elapsedSeconds"],
        "reproduces": report["reproducesLockedModels"],
        "family": {
            k: {"diff": family[k]["diff"], "ci95": family[k]["ci95"], "p": family[k]["pValue"], "pHolm": family[k]["pHolm"]}
            for k in family
        },
    }), flush=True)


if __name__ == "__main__":
    main()
