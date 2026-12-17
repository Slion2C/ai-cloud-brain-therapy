#!/usr/bin/env python3
"""Hard Morph with the morphology bias restricted to cancer anchors.

One factor versus locked Hard Morph. Benign anchors use ordinary NCA logits.
Cancer anchors keep the Fit-512 bias at temperature 0.05. Class weights, trunk,
epochs, batch, seed 42+fold, and the patient split stay as in v3e. This is a
one-seed exploratory screen, not a multi-seed confirmation.

Holm family, protocol A only, two tests, patient-cluster bootstrap 5000,
RNG seed 42:
  Cancer P@5 minus locked Hard Morph
  kNN PR-AUC minus locked Hard Morph
Contrasts versus Residual NCA, protocol B, and benign-query cancer-neighbor
rates are computed and are not in the Holm family. R&D targets are not
thresholds. No gate and no second loss.
"""
from __future__ import annotations

import json
import time
from pathlib import Path

import numpy as np
import torch
import torch.nn as nn

from experiments.run_luna25_v3c_protocol import N_BOOT, class_summary, holm, paired_boot
from experiments.run_luna25_v3d_loss_ablation import (
    cfg_for,
    embed_all,
    l2_rows,
    new_trunk,
    pair_diagnostics,
    rank_from_scores,
    used_mib,
)
from experiments.run_luna25_v3e_nca_extensions import morph_bias, nca_with_bias

CACHE = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25/cache")
V3C = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3c-protocol-evaluation/oof_scores.npz")
V3E = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-nca-extensions")
INDEP = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-independent-heads/oof_scores.npz")
OUT = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-cancer-anchor-bias")
LOCKED_HARD_CANCER = 0.42990990990990996
LOCKED_HARD_PR = 0.4107393061500253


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


def cancer_frac_at_k(sim: np.ndarray, gallery_y: np.ndarray, k: int) -> np.ndarray:
    k = min(k, sim.shape[1])
    chosen = np.argpartition(-sim, kth=k - 1, axis=1)[:, :k]
    return gallery_y[chosen].mean(axis=1).astype(np.float64)


def stratum_mean_diff(a: np.ndarray, b: np.ndarray, labels: np.ndarray, subjects: list[str], query_label: int) -> dict:
    valid = np.isfinite(a) & np.isfinite(b) & (labels == query_label)
    groups: dict[str, list[int]] = {}
    for i, s in enumerate(subjects):
        if valid[i]:
            groups.setdefault(s, []).append(i)
    pats = sorted(groups)
    rng = np.random.default_rng(42)
    obs = float(np.mean(a[valid] - b[valid]))
    boots = []
    for _ in range(N_BOOT):
        pick = rng.integers(0, len(pats), size=len(pats))
        idx = [i for j in pick for i in groups[pats[j]]]
        boots.append(float(np.mean(a[idx] - b[idx])))
    arr = np.asarray(boots, dtype=np.float64)
    lo, hi = float(np.percentile(arr, 2.5)), float(np.percentile(arr, 97.5))
    p_le = float(np.mean(arr <= 0.0))
    p_ge = float(np.mean(arr >= 0.0))
    return {
        "diff": obs,
        "ci95": [lo, hi],
        "pValue": float(min(1.0, 2.0 * min(p_le, p_ge))),
        "nEffective": int(len(arr)),
        "nQueries": int(valid.sum()),
        "nPatients": int(len(pats)),
    }


def train_cancer_anchor(x_fit, x_aux, y, cfg, class_weights):
    torch.manual_seed(cfg.seed)
    np.random.seed(cfg.seed)
    dev = x_fit.device
    trunk = new_trunk("residual", cfg).to(dev)
    params = list(trunk.parameters())
    opt = torch.optim.AdamW(params, lr=cfg.lr, weight_decay=cfg.weight_decay)
    sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=cfg.epochs)
    n = x_fit.shape[0]
    bs = min(cfg.batch_size, n)
    trunk.train()
    last_loss = 0.0
    bad = False
    error = None
    for _ in range(cfg.epochs):
        perm = torch.randperm(n, device=dev)
        batches = [perm[s : s + bs] for s in range(0, n, bs) if perm[s : s + bs].numel() >= 8]
        total, seen = 0.0, 0
        for idx in batches:
            ef, ea, yb = x_fit[idx], x_aux[idx], y[idx]
            try:
                z = trunk(ef, ea)
                sim = z @ z.T
                bias = morph_bias(ef, yb)
                bias = bias * (yb == 1).to(bias.dtype)[:, None]
                loss = nca_with_bias(sim, yb, cfg.nca_temperature, class_weights, bias)
            except Exception as exc:
                bad = True
                error = f"{type(exc).__name__}: {exc}"
                break
            if not torch.isfinite(loss):
                bad = True
                error = "nonfinite loss"
                break
            opt.zero_grad()
            loss.backward()
            torch.nn.utils.clip_grad_norm_(params, 2.0)
            opt.step()
            total += float(loss.detach())
            seen += 1
        sched.step()
        last_loss = total / max(seen, 1)
        if bad:
            break
    info = {"finalEpochLoss": None if bad else last_loss, "failed": bad, "error": error}
    if hasattr(trunk, "gamma"):
        info["tanhGamma"] = float(torch.tanh(trunk.gamma).detach().cpu())
    trunk.eval()
    return trunk, info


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
    locked = np.load(V3E / "oof_scores.npz")
    neigh = np.load(INDEP)
    report_lock = json.loads((V3E / "report.json").read_text(encoding="utf-8"))
    hard_cancer = float(report_lock["summaries"]["A_all_records"]["nca_hard_morph"]["cancerP5"])
    hard_pr = float(report_lock["summaries"]["A_all_records"]["nca_hard_morph"]["prAuc"])
    if abs(hard_cancer - LOCKED_HARD_CANCER) > 1e-12 or abs(hard_pr - LOCKED_HARD_PR) > 1e-12:
        raise RuntimeError("locked Hard Morph report moved")
    for key in (
        "hard_morph__A_top5_cancer",
        "hard_morph__A_top20_cancer",
        "residual_nca__A_top5_cancer",
        "residual_nca__A_top20_cancer",
    ):
        if key not in neigh.files:
            raise RuntimeError(f"missing neighborhood array {key}")

    n = len(labels)
    subjects = [str(int(s)) for s in pcode]
    p5 = {"A": np.full(n, np.nan), "B": np.full(n, np.nan)}
    knn = {"A": np.full(n, np.nan), "B": np.full(n, np.nan)}
    top5 = np.full(n, np.nan)
    top20 = np.full(n, np.nan)
    oof = np.full((n, 1024), np.nan, dtype=np.float32)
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
        trunk, info = train_cancer_anchor(x_fit, x_aux, y_tr, cfg, class_weights)
        train_info.append({"fold": fold, "seed": int(cfg.seed), **info})
        if info["failed"]:
            partial = {
                "schema": "v3e-cancer-anchor-bias",
                "elapsedSeconds": time.time() - t0,
                "trainInfo": train_info,
                "failed": True,
                "rdTargetsAreNotThresholds": True,
            }
            (OUT / "report.json").write_text(json.dumps(plain(partial), indent=2), encoding="utf-8")
            print(f"TRAIN_FAIL fold {fold} {info['error']}", flush=True)
            raise RuntimeError(f"fold {fold} failed")
        z = embed_all(trunk, e_fit, e_fov)
        oof[te] = z[te]
        zn = l2_rows(z)
        specs = {"A": (te, tr), "B": (te[first[te]], tr[first[tr]])}
        for key, (queries, gallery) in specs.items():
            sim = zn[queries] @ zn[gallery].T
            ranked = rank_from_scores(sim, labels[gallery], labels[queries], pcode[gallery], unique_patient=False)
            p5[key][queries] = ranked["p5"]
            knn[key][queries] = ranked["knnCancerScore"]
            if key == "A":
                top5[queries] = cancer_frac_at_k(sim, labels[gallery].astype(np.float64), 5)
                top20[queries] = cancer_frac_at_k(sim, labels[gallery].astype(np.float64), 20)
        local = float(np.mean(p5["A"][te][labels[te] == 1]))
        print(f"fold {fold} cancerAnchor cancerP5={local:.4f} loss={info['finalEpochLoss']:.4f}", flush=True)
        del trunk, z, x_fit, x_aux, y_tr, class_weights
        torch.cuda.empty_cache()

    hard_a_p5 = locked["A__nca_hard_morph__p5"].astype(np.float64)
    hard_a_knn = locked["A__nca_hard_morph__knn"].astype(np.float64)
    nca_a_p5 = locked["A__residual_nca__p5"].astype(np.float64)
    nca_a_knn = locked["A__residual_nca__knn"].astype(np.float64)
    hard_b_p5 = locked["B__nca_hard_morph__p5"].astype(np.float64)
    hard_b_knn = locked["B__nca_hard_morph__knn"].astype(np.float64)
    nca_b_p5 = locked["B__residual_nca__p5"].astype(np.float64)
    nca_b_knn = locked["B__residual_nca__knn"].astype(np.float64)
    family = {
        "cancerAnchor_minus_hardMorph_cancerP5": pack(paired_boot(p5["A"], hard_a_p5, labels, subjects, "cancerP5")),
        "cancerAnchor_minus_hardMorph_prAuc": pack(paired_boot(knn["A"], hard_a_knn, labels, subjects, "prAuc")),
    }
    adj = holm({k: v["pValue"] for k, v in family.items()})
    for key, value in adj.items():
        family[key]["pHolm"] = float(value)
    versus_nca = {
        "cancerAnchor_minus_nca_cancerP5": pack(paired_boot(p5["A"], nca_a_p5, labels, subjects, "cancerP5")),
        "cancerAnchor_minus_nca_prAuc": pack(paired_boot(knn["A"], nca_a_knn, labels, subjects, "prAuc")),
    }
    protocol_b = {
        "minus_hardMorph_cancerP5": pack(paired_boot(p5["B"], hard_b_p5, labels, subjects, "cancerP5")),
        "minus_hardMorph_prAuc": pack(paired_boot(knn["B"], hard_b_knn, labels, subjects, "prAuc")),
        "minus_nca_cancerP5": pack(paired_boot(p5["B"], nca_b_p5, labels, subjects, "cancerP5")),
        "minus_nca_prAuc": pack(paired_boot(knn["B"], nca_b_knn, labels, subjects, "prAuc")),
    }
    hard_top5 = neigh["hard_morph__A_top5_cancer"].astype(np.float64)
    hard_top20 = neigh["hard_morph__A_top20_cancer"].astype(np.float64)
    nca_top5 = neigh["residual_nca__A_top5_cancer"].astype(np.float64)
    nca_top20 = neigh["residual_nca__A_top20_cancer"].astype(np.float64)
    mechanism = {
        "benignTop5_minus_hardMorph": stratum_mean_diff(top5, hard_top5, labels, subjects, 0),
        "benignTop20_minus_hardMorph": stratum_mean_diff(top20, hard_top20, labels, subjects, 0),
        "cancerTop20_minus_hardMorph": stratum_mean_diff(top20, hard_top20, labels, subjects, 1),
        "benignTop5_minus_nca": stratum_mean_diff(top5, nca_top5, labels, subjects, 0),
        "benignTop20_minus_nca": stratum_mean_diff(top20, nca_top20, labels, subjects, 0),
        "cancerTop20_minus_nca": stratum_mean_diff(top20, nca_top20, labels, subjects, 1),
    }
    diag = pair_diagnostics(oof, labels)
    diag["cancerQueryTop5CancerFrac"] = float(np.mean(top5[labels == 1]))
    diag["cancerQueryTop20CancerFrac"] = float(np.mean(top20[labels == 1]))
    diag["benignQueryTop5CancerFrac"] = float(np.mean(top5[labels == 0]))
    diag["benignQueryTop20CancerFrac"] = float(np.mean(top20[labels == 0]))

    def point(protocol: str) -> dict:
        row = ranking_summary(knn[protocol], labels, np.isfinite(knn[protocol]))
        row["cancerP5"] = cancer_mean(p5[protocol], labels)
        return row

    report = {
        "schema": "v3e-cancer-anchor-bias",
        "role": "one-seed exploratory screen; one factor versus locked Hard Morph",
        "elapsedSeconds": float(time.time() - t0),
        "gpu": torch.cuda.get_device_name(0),
        "factor": "morphology bias rows kept only where the anchor label is cancer",
        "holmFamily": [
            "Cancer P@5 minus locked Hard Morph",
            "kNN PR-AUC minus locked Hard Morph",
        ],
        "rdTargetsAreNotThresholds": True,
        "trainInfo": train_info,
        "points": {"A": point("A"), "B": point("B")},
        "lockedHardMorph": {"cancerP5": LOCKED_HARD_CANCER, "prAuc": LOCKED_HARD_PR},
        "holmFamilyResults": family,
        "versusResidualNcaUnadjusted": versus_nca,
        "protocolBUnadjusted": protocol_b,
        "neighborhoodUnadjusted": mechanism,
        "diagnostics": diag,
    }
    (OUT / "report.json").write_text(json.dumps(plain(report), indent=2), encoding="utf-8")
    np.savez_compressed(
        OUT / "oof_scores.npz",
        labels=labels,
        folds=folds,
        anon_patient=pcode,
        first_nodule=first,
        proxy_diameter_mm=diams.astype(np.float32),
        A_p5=p5["A"].astype(np.float32),
        A_knn=knn["A"].astype(np.float32),
        B_p5=p5["B"].astype(np.float32),
        B_knn=knn["B"].astype(np.float32),
        A_top5_cancer=top5.astype(np.float32),
        A_top20_cancer=top20.astype(np.float32),
    )
    print("REPORT_WRITTEN", flush=True)
    print(json.dumps({
        "elapsed": report["elapsedSeconds"],
        "pointsA": report["points"]["A"],
        "family": {
            k: {"diff": family[k]["diff"], "ci95": family[k]["ci95"], "p": family[k]["pValue"], "pHolm": family[k]["pHolm"]}
            for k in family
        },
        "benignTop5": mechanism["benignTop5_minus_hardMorph"],
    }), flush=True)


if __name__ == "__main__":
    main()
