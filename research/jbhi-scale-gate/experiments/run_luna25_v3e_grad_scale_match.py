#!/usr/bin/env python3
"""v3e gradient-scale matching. Exploratory one-factor screen.

The name is an experiment label, not a confirmed method name.
Locked Hard Morph and the Q75 benign-mass term stay. The only change is how
the benign-term weight is chosen. On the initialized, untrained model, one
training-fold pass estimates median gradient norms. The fold weight is

    lambda_f = clip(0.2 * median||g_nca|| / (median||g_benign|| + 1e-8), 1, 100)

computed once and then frozen. The 0.2 scale and the clip are pre-specified.
They are not a searched optimum. Validation and test folds are not used.
A lambda=0 pass is an implementation check. If it misses locked Hard Morph,
the script stops before the matched-weight arm.
"""
from __future__ import annotations

import hashlib
import json
import os
import random
import time
from pathlib import Path

import numpy as np
import torch

from experiments.run_luna25_v3c_protocol import N_BOOT, _reduce, class_summary, holm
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
OUT = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-grad-scale-match")
PRIOR = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-benign-neighborhood-mass/oof_scores.npz")
JBHI_CODE = Path(os.environ.get("JBHI_CODE_DIR", Path(__file__).resolve().parents[1]))
LOCKED_HARD_CANCER = 0.42990990990990996
LOCKED_HARD_PR = 0.4107393061500253
SCALE = 0.2
LAMBDA_LO = 1.0
LAMBDA_HI = 100.0
GRAD_EPS = 1e-8
N_REF_PASSES = 5
REPRO_ATOL = 1e-6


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


def file_sha256(path: Path) -> str:
    digest = hashlib.sha256()
    digest.update(path.read_bytes())
    return digest.hexdigest()


def quantile_linear(values: np.ndarray, prob: float) -> float:
    try:
        return float(np.quantile(values, prob, method="linear"))
    except TypeError:
        return float(np.quantile(values, prob, interpolation="linear"))


def snapshot_rng() -> dict:
    return {
        "py": random.getstate(),
        "np": np.random.get_state(),
        "torch": torch.get_rng_state().clone(),
        "cuda": [state.clone() for state in torch.cuda.get_rng_state_all()],
    }


def restore_rng(state: dict) -> None:
    random.setstate(state["py"])
    np.random.set_state(state["np"])
    torch.set_rng_state(state["torch"])
    torch.cuda.set_rng_state_all(state["cuda"])


def final_logits(sim: torch.Tensor, temperature: float, logit_bias: torch.Tensor):
    """Match the logits inside nca_with_bias, including the self mask."""
    eye = torch.eye(sim.shape[0], dtype=torch.bool, device=sim.device)
    logits = sim / temperature
    if logit_bias is not None:
        logits = logits + logit_bias
    return logits.masked_fill(eye, -1e9), eye


def mass_from_logits(logits: torch.Tensor, labels: torch.Tensor, eye: torch.Tensor):
    pos_mask = (labels[:, None] == labels[None, :]) & ~eye
    valid = pos_mask.any(dim=1)
    prob = torch.softmax(logits, dim=1)
    cancer_col = (labels == 1).unsqueeze(0) & ~eye
    p_cancer = (prob * cancer_col).sum(dim=1)
    p_same = (prob * pos_mask).sum(dim=1)
    return p_cancer, p_same, valid


def benign_penalty(p_cancer: torch.Tensor, valid: torch.Tensor, labels: torch.Tensor, delta: float) -> torch.Tensor:
    sel = valid & (labels == 0)
    if not bool(sel.any()):
        return p_cancer.new_zeros(())
    excess = torch.relu(p_cancer[sel] - float(delta))
    return (excess * excess).mean()


def flat_grad(params) -> torch.Tensor:
    parts = []
    for param in params:
        if param.grad is None:
            parts.append(torch.zeros(param.numel(), device=param.device, dtype=param.dtype))
        else:
            parts.append(param.grad.detach().reshape(-1))
    return torch.cat(parts)


def batch_views(n: int, bs: int, device: torch.device):
    perm = torch.randperm(n, device=device)
    return [perm[start : start + bs] for start in range(0, n, bs) if perm[start : start + bs].numel() >= 8]


def collect_reference(trunk, x_fit, x_aux, y, temperature: float, batch_size: int) -> tuple[np.ndarray, np.ndarray]:
    """Five natural passes on the current RNG. Caller saves and restores that RNG."""
    dev = x_fit.device
    n = x_fit.shape[0]
    bs = min(batch_size, n)
    masses = []
    owners = []
    trunk.train()
    with torch.no_grad():
        for _ in range(N_REF_PASSES):
            for idx in batch_views(n, bs, dev):
                yb = y[idx]
                bias = morph_bias(x_fit[idx], yb)
                z = trunk(x_fit[idx], x_aux[idx])
                logits, eye = final_logits(z @ z.T, temperature, bias)
                p_cancer, _, valid = mass_from_logits(logits, yb, eye)
                sel = valid & (yb == 0)
                if bool(sel.any()):
                    masses.append(p_cancer[sel].detach().float().cpu().numpy())
                    owners.append(idx[sel].detach().cpu().numpy())
    if not masses:
        raise RuntimeError("reference pass produced no valid benign anchors")
    return np.concatenate(masses), np.concatenate(owners)


def reference_stats(trunk, x_fit, x_aux, y, temperature: float, batch_size: int) -> dict:
    snap = snapshot_rng()
    pooled, owners = collect_reference(trunk, x_fit, x_aux, y, temperature, batch_size)
    restore_rng(snap)
    probe = torch.randperm(x_fit.shape[0], device=x_fit.device)
    restore_rng(snap)
    probe_again = torch.randperm(x_fit.shape[0], device=x_fit.device)
    restore_rng(snap)
    if not torch.equal(probe, probe_again):
        raise RuntimeError("RNG restore did not preserve the training permutation")
    delta = quantile_linear(pooled, 0.75)
    return {
        "delta": delta,
        "nObservations": int(pooled.size),
        "nUniqueAnchors": int(np.unique(owners).size),
        "mean": float(pooled.mean()),
        "std": float(pooled.std(ddof=0)),
        "q25": quantile_linear(pooled, 0.25),
        "q50": quantile_linear(pooled, 0.50),
        "q75": delta,
        "q90": quantile_linear(pooled, 0.90),
        "activationRate": float(np.mean(pooled > delta)),
        "passes": N_REF_PASSES,
        "quantileMethod": "linear",
    }


def zero_params(params) -> None:
    for param in params:
        if param.grad is not None:
            param.grad = None


def class_weights_for(y: torch.Tensor) -> torch.Tensor:
    counts = torch.bincount(y, minlength=2).float().clamp(min=1.0)
    return counts.sum() / (counts.numel() * counts)


def gradient_match_stats(trunk, params, x_fit, x_aux, y, cfg, class_weights, delta: float) -> dict:
    """One untrained pass. No optimizer step. RNG is restored."""
    snap = snapshot_rng()
    dev = x_fit.device
    n = x_fit.shape[0]
    bs = min(cfg.batch_size, n)
    nca_norms: list[float] = []
    benign_norms: list[float] = []
    cosines: list[float] = []
    n_skip = 0
    trunk.train()
    try:
        for idx in batch_views(n, bs, dev):
            ef, ea, yb = x_fit[idx], x_aux[idx], y[idx]
            z = trunk(ef, ea)
            sim = z @ z.T
            bias = morph_bias(ef, yb)
            nca_loss = nca_with_bias(sim, yb, cfg.nca_temperature, class_weights, bias)
            logits, eye = final_logits(sim, cfg.nca_temperature, bias)
            p_cancer, _, valid = mass_from_logits(logits, yb, eye)
            b_loss = benign_penalty(p_cancer, valid, yb, delta)
            if not torch.isfinite(nca_loss) or not torch.isfinite(b_loss):
                raise RuntimeError("nonfinite gradient probe")
            if not nca_loss.requires_grad:
                n_skip += 1
                continue
            zero_params(params)
            nca_loss.backward(retain_graph=True)
            g_nca = flat_grad(params)
            zero_params(params)
            if b_loss.requires_grad:
                b_loss.backward()
                g_benign = flat_grad(params)
            else:
                g_benign = torch.zeros_like(g_nca)
            zero_params(params)
            n1 = float(torch.linalg.vector_norm(g_nca))
            n2 = float(torch.linalg.vector_norm(g_benign))
            nca_norms.append(n1)
            benign_norms.append(n2)
            if n1 > 0.0 and n2 > 0.0:
                cosines.append(float(torch.dot(g_nca, g_benign) / (n1 * n2)))
    finally:
        zero_params(params)
        restore_rng(snap)
    probe = torch.randperm(n, device=dev)
    restore_rng(snap)
    probe_again = torch.randperm(n, device=dev)
    restore_rng(snap)
    if not torch.equal(probe, probe_again):
        raise RuntimeError("RNG restore failed after the gradient probe")
    if not nca_norms:
        raise RuntimeError("gradient probe produced no batches")
    med_nca = float(np.median(np.asarray(nca_norms, dtype=np.float64)))
    med_benign = float(np.median(np.asarray(benign_norms, dtype=np.float64)))
    raw = SCALE * med_nca / (med_benign + GRAD_EPS)
    if not np.isfinite(raw):
        raise RuntimeError("matched lambda is not finite")
    lam = float(min(LAMBDA_HI, max(LAMBDA_LO, raw)))
    achieved = None if med_nca == 0.0 else lam * med_benign / med_nca
    return {
        "lambda": lam,
        "raw": float(raw),
        "clippedLow": bool(raw < LAMBDA_LO),
        "clippedHigh": bool(raw > LAMBDA_HI),
        "scale": SCALE,
        "clipLow": LAMBDA_LO,
        "clipHigh": LAMBDA_HI,
        "eps": GRAD_EPS,
        "medianGradNormNca": med_nca,
        "medianGradNormBenign": med_benign,
        "achievedInitialScale": achieved,
        "medianCosine": None if not cosines else float(np.median(np.asarray(cosines, dtype=np.float64))),
        "nBatches": len(nca_norms),
        "nSkipped": n_skip,
        "nZeroBenign": int(sum(value == 0.0 for value in benign_norms)),
        "nCosineDefined": len(cosines),
        "passes": 1,
    }


def prepare(x_fit, x_aux, y, cfg):
    torch.manual_seed(cfg.seed)
    np.random.seed(cfg.seed)
    dev = x_fit.device
    trunk = new_trunk("residual", cfg).to(dev)
    params = list(trunk.parameters())
    opt = torch.optim.AdamW(params, lr=cfg.lr, weight_decay=cfg.weight_decay)
    sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=cfg.epochs)
    trunk.train()
    ref = reference_stats(trunk, x_fit, x_aux, y, cfg.nca_temperature, cfg.batch_size)
    return trunk, params, opt, sched, ref


def train_one(x_fit, x_aux, y, cfg, class_weights, loss_weight: float, expected_delta: float | None):
    trunk, params, opt, sched, ref = prepare(x_fit, x_aux, y, cfg)
    if expected_delta is not None and abs(ref["delta"] - expected_delta) > 1e-12:
        raise RuntimeError(f"delta changed between precompute and training: {ref['delta']} vs {expected_delta}")
    delta = float(ref["delta"])
    dev = x_fit.device
    n = x_fit.shape[0]
    bs = min(cfg.batch_size, n)
    if bs != 256 and n >= 256:
        raise RuntimeError(f"batch size drifted: {bs}")
    trunk.train()
    epochs = []
    bad = False
    error = None
    for epoch in range(cfg.epochs):
        batches = batch_views(n, bs, dev)
        nca_sum, benign_sum, seen = 0.0, 0.0, 0
        act_num, act_den = 0.0, 0.0
        benign_mass_sum, cancer_mass_sum = 0.0, 0.0
        cancer_den = 0.0
        gn, gb, gc, g_defined = 0.0, 0.0, 0.0, 0
        cos_batch: list[float] = []
        ratio_batch: list[float] = []
        scaled_batch: list[float] = []
        n_zero_benign = 0
        for idx in batches:
            ef, ea, yb = x_fit[idx], x_aux[idx], y[idx]
            try:
                z = trunk(ef, ea)
                sim = z @ z.T
                bias = morph_bias(ef, yb)
                nca_loss = nca_with_bias(sim, yb, cfg.nca_temperature, class_weights, bias)
                logits, eye = final_logits(sim, cfg.nca_temperature, bias)
                p_cancer, p_same, valid = mass_from_logits(logits, yb, eye)
                b_loss = benign_penalty(p_cancer, valid, yb, delta)
            except Exception as exc:
                bad = True
                error = f"{type(exc).__name__}: {exc}"
                break
            if not torch.isfinite(nca_loss) or not torch.isfinite(b_loss):
                bad = True
                error = "nonfinite loss"
                break
            sel_b = valid & (yb == 0)
            sel_c = valid & (yb == 1)
            if bool(sel_b.any()):
                detached = p_cancer.detach()
                act_num += float((detached[sel_b] > delta).sum())
                act_den += float(sel_b.sum())
                benign_mass_sum += float(detached[sel_b].sum())
            if bool(sel_c.any()):
                cancer_mass_sum += float(p_same.detach()[sel_c].sum())
                cancer_den += float(sel_c.sum())
            opt.zero_grad()
            if loss_weight == 0.0:
                loss = nca_loss
                loss.backward()
            else:
                nca_loss.backward(retain_graph=True)
                g_nca = flat_grad(params)
                opt.zero_grad()
                if b_loss.requires_grad:
                    b_loss.backward(retain_graph=True)
                    g_benign = flat_grad(params)
                else:
                    g_benign = torch.zeros_like(g_nca)
                n1 = float(torch.linalg.vector_norm(g_nca))
                n2 = float(torch.linalg.vector_norm(g_benign))
                gn += n1
                gb += n2
                if n2 == 0.0:
                    n_zero_benign += 1
                if n1 > 0.0:
                    ratio_batch.append(n2 / n1)
                    scaled_batch.append(loss_weight * n2 / n1)
                if n1 > 0.0 and n2 > 0.0:
                    cos_batch.append(float(torch.dot(g_nca, g_benign) / (n1 * n2)))
                    gc += cos_batch[-1]
                    g_defined += 1
                opt.zero_grad()
                loss = nca_loss + loss_weight * b_loss
                loss.backward()
            torch.nn.utils.clip_grad_norm_(params, 2.0)
            opt.step()
            nca_sum += float(nca_loss.detach())
            benign_sum += float(b_loss.detach())
            seen += 1
        sched.step()
        if bad:
            break
        nca_mean = nca_sum / max(seen, 1)
        benign_mean = benign_sum / max(seen, 1)
        epochs.append({
            "epoch": epoch,
            "ncaLoss": nca_mean,
            "benignLoss": benign_mean,
            "lossRatio": None if nca_mean == 0.0 else benign_mean / nca_mean,
            "activationRate": None if act_den == 0.0 else act_num / act_den,
            "benignCancerMass": None if act_den == 0.0 else benign_mass_sum / act_den,
            "cancerSameClassMass": None if cancer_den == 0.0 else cancer_mass_sum / cancer_den,
            "gradNormNca": None if loss_weight == 0.0 else gn / max(seen, 1),
            "gradNormBenign": None if loss_weight == 0.0 else gb / max(seen, 1),
            "gradNormRatioUnscaled": None if loss_weight == 0.0 or not ratio_batch else float(np.median(np.asarray(ratio_batch, dtype=np.float64))),
            "gradNormRatioScaled": None if loss_weight == 0.0 or not scaled_batch else float(np.median(np.asarray(scaled_batch, dtype=np.float64))),
            "gradCosine": None if g_defined == 0 else gc / g_defined,
            "gradCosineMedian": None if not cos_batch else float(np.median(np.asarray(cos_batch, dtype=np.float64))),
            "nZeroBenignGrad": None if loss_weight == 0.0 else n_zero_benign,
            "nBatches": seen,
            "nGradCosineDefined": g_defined,
        })
    info = {
        "failed": bad,
        "error": error,
        "lossWeight": loss_weight,
        "reference": ref,
        "epochs": epochs,
        "finalEpochLoss": None if bad or not epochs else epochs[-1]["ncaLoss"],
    }
    if hasattr(trunk, "gamma"):
        info["tanhGamma"] = float(torch.tanh(trunk.gamma).detach().cpu())
    if epochs and loss_weight != 0.0:
        def epoch_median(key: str):
            vals = [row[key] for row in epochs if row.get(key) is not None]
            if not vals:
                return None
            return float(np.median(np.asarray(vals, dtype=np.float64)))

        # Logged only. These numbers do not change the frozen weight.
        # The lambda=1 screen's unscaled 5% rule is not reused as a verdict.
        info["trainingGradientLog"] = {
            "medianEpochUnscaledGradNormRatio": epoch_median("gradNormRatioUnscaled"),
            "medianEpochScaledGradNormRatio": epoch_median("gradNormRatioScaled"),
            "medianEpochCosine": epoch_median("gradCosineMedian"),
            "medianEpochActivation": epoch_median("activationRate"),
            "medianEpochBenignLoss": epoch_median("benignLoss"),
            "note": "Logged only. The frozen lambda is not updated from these values.",
        }
    trunk.eval()
    return trunk, info


def cancer_mean(values: np.ndarray, labels: np.ndarray) -> float:
    return float(np.mean(values[np.isfinite(values) & (labels == 1)]))


def benign_mean(values: np.ndarray, labels: np.ndarray) -> float:
    return float(np.mean(values[np.isfinite(values) & (labels == 0)]))


def reduce_kind(values, labels, sel, kind: str, indexed: bool = False) -> float:
    if kind == "benignP5":
        v = values[sel]
        y = labels[sel]
        return float(np.mean(v[y == 0]))
    return float(_reduce(values, labels, sel, kind, indexed))


def paired_boot_counts(a, b, labels, subjects, kind: str) -> dict:
    valid = np.isfinite(a) & np.isfinite(b)
    groups: dict[str, list[int]] = {}
    for i, subject in enumerate(subjects):
        if valid[i]:
            groups.setdefault(subject, []).append(i)
    pats = sorted(groups)
    rng = np.random.default_rng(42)
    obs = reduce_kind(a, labels, valid, kind) - reduce_kind(b, labels, valid, kind)
    boots = []
    for _ in range(N_BOOT):
        pick = rng.integers(0, len(pats), size=len(pats))
        idx = [i for j in pick for i in groups[pats[j]]]
        y = labels[idx]
        if kind in {"rocAuc", "prAuc"} and len(np.unique(y)) < 2:
            continue
        if kind in {"cancerP5", "macroP5"} and ((y == 1).sum() == 0 or (y == 0).sum() == 0):
            continue
        if kind == "benignP5" and (y == 0).sum() == 0:
            continue
        chosen = np.asarray(idx)
        boots.append(reduce_kind(a, labels, chosen, kind, True) - reduce_kind(b, labels, chosen, kind, True))
    arr = np.asarray(boots, dtype=np.float64)
    if arr.size == 0:
        raise RuntimeError(f"bootstrap produced no resamples for {kind}")
    n_le = int(np.sum(arr <= 0.0))
    n_ge = int(np.sum(arr >= 0.0))
    return {
        "diff": float(obs),
        "ci95": [float(np.percentile(arr, 2.5)), float(np.percentile(arr, 97.5))],
        "pValue": float(min(1.0, 2.0 * min(n_le, n_ge) / max(len(arr), 1))),
        "nEffective": int(len(arr)),
        "tailLe": n_le,
        "tailGe": n_ge,
        "tailCount": int(min(n_le, n_ge)),
    }


def stratum_mean_diff(a, b, labels, subjects, query_label: int, row_mask=None) -> dict:
    valid = np.isfinite(a) & np.isfinite(b) & (labels == query_label)
    if row_mask is not None:
        valid = valid & row_mask
    groups: dict[str, list[int]] = {}
    for i, subject in enumerate(subjects):
        if valid[i]:
            groups.setdefault(subject, []).append(i)
    pats = sorted(groups)
    if not pats:
        raise RuntimeError("stratum bootstrap has no patients")
    rng = np.random.default_rng(42)
    obs = float(np.mean(a[valid] - b[valid]))
    boots = []
    for _ in range(N_BOOT):
        pick = rng.integers(0, len(pats), size=len(pats))
        idx = [i for j in pick for i in groups[pats[j]]]
        if idx:
            boots.append(float(np.mean(a[idx] - b[idx])))
    arr = np.asarray(boots, dtype=np.float64)
    if arr.size == 0:
        raise RuntimeError("stratum bootstrap produced no resamples")
    n_le = int(np.sum(arr <= 0.0))
    n_ge = int(np.sum(arr >= 0.0))
    return {
        "diff": obs,
        "ci95": [float(np.percentile(arr, 2.5)), float(np.percentile(arr, 97.5))],
        "pValue": float(min(1.0, 2.0 * min(n_le, n_ge) / max(len(arr), 1))),
        "nEffective": int(len(arr)),
        "tailLe": n_le,
        "tailGe": n_ge,
        "tailCount": int(min(n_le, n_ge)),
        "nQueries": int(valid.sum()),
        "nPatients": int(len(pats)),
    }


def pack(result: dict) -> dict:
    n_eff = int(result["nEffective"])
    tail = int(result["tailCount"])
    bound = None if n_eff == 0 else 2.0 / n_eff
    numeric = float(result["pValue"])
    if tail == 0:
        reported = None
        relation = "<"
        holm_input = bound
        reported_bound = bound
    else:
        reported = numeric
        relation = "="
        holm_input = numeric
        reported_bound = None
    return {
        "diff": float(result["diff"]),
        "ci95": [float(x) for x in result["ci95"]],
        "pValue": reported,
        "pValueRelation": relation,
        "pValueBound": reported_bound,
        "tailCount": tail,
        "tailLe": int(result["tailLe"]),
        "tailGe": int(result["tailGe"]),
        "nEffective": n_eff,
        "_holmP": holm_input,
    }


def with_holm(family: dict) -> dict:
    adjusted = holm({key: value["_holmP"] for key, value in family.items()})
    for key, value in family.items():
        if value["pValueRelation"] == "<":
            value["pHolm"] = None
            value["pHolmRelation"] = "<"
            value["pHolmBound"] = float(adjusted[key])
        else:
            value["pHolm"] = float(adjusted[key])
            value["pHolmRelation"] = "="
            value["pHolmBound"] = None
        del value["_holmP"]
    return family


def cancer_frac_at_k(sim: np.ndarray, gallery_y: np.ndarray, k: int) -> np.ndarray:
    k = min(k, sim.shape[1])
    chosen = np.argpartition(-sim, kth=k - 1, axis=1)[:, :k]
    return gallery_y[chosen].mean(axis=1).astype(np.float64)


def ranking_summary(score: np.ndarray, labels: np.ndarray) -> dict:
    use = np.isfinite(score)
    row = class_summary(score, labels, use)
    return {key: (None if row[key] is None else float(row[key]) if not isinstance(row[key], (int, np.integer)) else int(row[key])) for key in row}


def retrieval_points(p5: np.ndarray, knn: np.ndarray, labels: np.ndarray) -> dict:
    finite = np.isfinite(p5)
    row = ranking_summary(knn, labels)
    cancer = cancer_mean(p5, labels)
    benign = benign_mean(p5, labels)
    row.update({
        "cancerP5": cancer,
        "benignP5": benign,
        "macroP5": 0.5 * (cancer + benign),
        "overallP5": float(np.mean(p5[finite])),
        "nRetrieval": int(finite.sum()),
    })
    return row


def max_abs(a: np.ndarray, b: np.ndarray) -> float:
    if not np.array_equal(np.isfinite(a), np.isfinite(b)):
        return float("inf")
    mask = np.isfinite(a)
    if not bool(mask.any()):
        return float("inf")
    return float(np.max(np.abs(a[mask] - b[mask])))


def pr_auc(score: np.ndarray, labels: np.ndarray) -> float:
    mask = np.isfinite(score)
    return float(ranking_summary(score, labels)["prAuc"]) if mask.any() else float("nan")


def fill_fold(trunk, e_fit, e_fov, labels, pcode, first, te, tr, p5, knn, top5, top20):
    z = embed_all(trunk, e_fit, e_fov)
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
    return z


def train_split(fold, e_fit, e_fov, labels, folds, loss_weight, expected_delta):
    val_f = (fold + 1) % 5
    te = np.where(folds == fold)[0]
    tr = np.where((folds != fold) & (folds != val_f))[0]
    cfg = cfg_for(fold)
    if cfg.seed != 42 + fold or cfg.epochs != 35 or cfg.nca_temperature != 0.15 or cfg.dropout != 0.35:
        raise RuntimeError(f"config drifted: seed={cfg.seed} epochs={cfg.epochs} tau={cfg.nca_temperature} drop={cfg.dropout}")
    y_tr = torch.from_numpy(labels[tr]).to("cuda:0")
    counts = torch.bincount(y_tr, minlength=2).float().clamp(min=1.0)
    class_weights = (counts.sum() / (counts.numel() * counts)).to("cuda:0")
    x_fit = torch.from_numpy(e_fit[tr]).to("cuda:0")
    x_aux = torch.from_numpy(e_fov[tr]).to("cuda:0")
    trunk, info = train_one(x_fit, x_aux, y_tr, cfg, class_weights, loss_weight, expected_delta)
    info["fold"] = fold
    info["seed"] = int(cfg.seed)
    info["nTrain"] = int(tr.size)
    info["nTest"] = int(te.size)
    return trunk, info, te, tr


def write_failure(payload: dict) -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "report.json").write_text(json.dumps(plain(payload), indent=2), encoding="utf-8")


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
        "A__nca_hard_morph__p5", "A__nca_hard_morph__knn", "A__residual_nca__p5", "A__residual_nca__knn",
        "B__nca_hard_morph__p5", "B__nca_hard_morph__knn", "B__residual_nca__p5", "B__residual_nca__knn",
        "hard_morph__A_top5_cancer", "hard_morph__A_top20_cancer", "residual_nca__A_top5_cancer", "residual_nca__A_top20_cancer",
    ):
        source = locked if key.startswith("A__") or key.startswith("B__") else neigh
        if key not in source.files:
            raise RuntimeError(f"missing locked array {key}")
    if not PRIOR.is_file():
        raise RuntimeError(f"missing lambda=1 scores: {PRIOR}")
    prior = np.load(PRIOR)
    for key in ("A_p5", "A_knn", "B_p5", "B_knn", "A_top5_cancer", "A_top20_cancer", "labels"):
        if key not in prior.files:
            raise RuntimeError(f"missing lambda=1 array {key}")
    if prior["labels"].shape != labels.shape or not np.array_equal(prior["labels"].astype(np.int64), labels):
        raise RuntimeError("lambda=1 scores are not aligned to this cohort")
    prior_a_p5 = prior["A_p5"].astype(np.float64)
    prior_a_knn = prior["A_knn"].astype(np.float64)
    prior_b_p5 = prior["B_p5"].astype(np.float64)
    prior_b_knn = prior["B_knn"].astype(np.float64)
    prior_top5 = prior["A_top5_cancer"].astype(np.float64)
    prior_top20 = prior["A_top20_cancer"].astype(np.float64)

    n = len(labels)
    subjects = [str(int(s)) for s in pcode]
    repro_p5 = {"A": np.full(n, np.nan), "B": np.full(n, np.nan)}
    repro_knn = {"A": np.full(n, np.nan), "B": np.full(n, np.nan)}
    repro_info = []
    print("REPRO_START lambda=0", flush=True)
    for fold in range(5):
        trunk, info, te, tr = train_split(fold, e_fit, e_fov, labels, folds, 0.0, None)
        repro_info.append({
            "fold": fold,
            "seed": info["seed"],
            "delta": info["reference"]["delta"],
            "failed": info["failed"],
            "error": info["error"],
            "tanhGamma": info.get("tanhGamma"),
        })
        if info["failed"]:
            payload = {"schema": "v3e-grad-scale-match", "reproductionPassed": False, "reproduction": repro_info, "failed": True}
            write_failure(payload)
            print(f"TRAIN_FAIL repro fold {fold} {info['error']}", flush=True)
            raise RuntimeError(f"repro fold {fold} failed")
        fill_fold(trunk, e_fit, e_fov, labels, pcode, first, te, tr, repro_p5, repro_knn, np.full(n, np.nan), np.full(n, np.nan))
        print(f"repro fold {fold} cancerP5={cancer_mean(repro_p5['A'][te], labels[te]):.4f}", flush=True)
        del trunk
        torch.cuda.empty_cache()

    hard_a_p5 = locked["A__nca_hard_morph__p5"].astype(np.float64)
    hard_a_knn = locked["A__nca_hard_morph__knn"].astype(np.float64)
    hard_b_p5 = locked["B__nca_hard_morph__p5"].astype(np.float64)
    hard_b_knn = locked["B__nca_hard_morph__knn"].astype(np.float64)
    nca_a_p5 = locked["A__residual_nca__p5"].astype(np.float64)
    nca_a_knn = locked["A__residual_nca__knn"].astype(np.float64)
    nca_b_p5 = locked["B__residual_nca__p5"].astype(np.float64)
    nca_b_knn = locked["B__residual_nca__knn"].astype(np.float64)
    reproduction = {
        "role": "implementation check; not a candidate model",
        "lambda": 0.0,
        "A_cancerP5_abs": abs(cancer_mean(repro_p5["A"], labels) - cancer_mean(hard_a_p5, labels)),
        "A_prAuc_abs": abs(pr_auc(repro_knn["A"], labels) - pr_auc(hard_a_knn, labels)),
        "B_cancerP5_abs": abs(cancer_mean(repro_p5["B"], labels) - cancer_mean(hard_b_p5, labels)),
        "B_prAuc_abs": abs(pr_auc(repro_knn["B"], labels) - pr_auc(hard_b_knn, labels)),
        "A_p5_maxAbs": max_abs(repro_p5["A"], hard_a_p5),
        "A_knn_maxAbs": max_abs(repro_knn["A"], hard_a_knn),
        "B_p5_maxAbs": max_abs(repro_p5["B"], hard_b_p5),
        "B_knn_maxAbs": max_abs(repro_knn["B"], hard_b_knn),
        "folds": repro_info,
    }
    reproduction["passed"] = all(reproduction[key] <= REPRO_ATOL for key in (
        "A_cancerP5_abs", "A_prAuc_abs", "B_cancerP5_abs", "B_prAuc_abs",
        "A_p5_maxAbs", "A_knn_maxAbs", "B_p5_maxAbs", "B_knn_maxAbs",
    ))
    if not reproduction["passed"]:
        payload = {
            "schema": "v3e-grad-scale-match",
            "reproductionPassed": False,
            "reproduction": reproduction,
            "elapsedSeconds": time.time() - t0,
            "stoppedBeforeMatchedWeight": True,
        }
        write_failure(payload)
        print("REPRO_FAIL", json.dumps(plain(reproduction)), flush=True)
        raise RuntimeError("lambda=0 did not reproduce locked Hard Morph")
    print("REPRO_OK", flush=True)

    precomputed = []
    for fold in range(5):
        val_f = (fold + 1) % 5
        tr = np.where((folds != fold) & (folds != val_f))[0]
        cfg = cfg_for(fold)
        y_tr = torch.from_numpy(labels[tr]).to("cuda:0")
        class_weights = class_weights_for(y_tr).to("cuda:0")
        x_fit = torch.from_numpy(e_fit[tr]).to("cuda:0")
        x_aux = torch.from_numpy(e_fov[tr]).to("cuda:0")
        trunk, params, _, _, ref = prepare(x_fit, x_aux, y_tr, cfg)
        match = gradient_match_stats(
            trunk, params, x_fit, x_aux, y_tr, cfg, class_weights, float(ref["delta"]),
        )
        precomputed.append({"fold": fold, "seed": int(cfg.seed), **ref, "gradientMatch": match})
        cos0 = match["medianCosine"]
        cos_txt = "nan" if cos0 is None else f"{cos0:.4f}"
        print(
            f"LAMBDA_FOLD {fold} lambda={match['lambda']:.6f} raw={match['raw']:.6f} "
            f"clippedLow={int(match['clippedLow'])} clippedHigh={int(match['clippedHigh'])} "
            f"scale={match['achievedInitialScale']} cosine={cos_txt}",
            flush=True,
        )
        del trunk, params, x_fit, x_aux, y_tr, class_weights
        torch.cuda.empty_cache()
    (OUT / "deltas_before_training.json").write_text(json.dumps(plain(precomputed), indent=2), encoding="utf-8")
    (OUT / "lambdas_before_training.json").write_text(
        json.dumps(plain([
            {"fold": row["fold"], "seed": row["seed"], "delta": row["delta"], **row["gradientMatch"]}
            for row in precomputed
        ]), indent=2),
        encoding="utf-8",
    )
    print("LAMBDAS_SAVED", flush=True)

    p5 = {"A": np.full(n, np.nan), "B": np.full(n, np.nan)}
    knn = {"A": np.full(n, np.nan), "B": np.full(n, np.nan)}
    top5 = np.full(n, np.nan)
    top20 = np.full(n, np.nan)
    oof = np.full((n, 1024), np.nan, dtype=np.float32)
    train_info = []
    for fold in range(5):
        expected = float(precomputed[fold]["delta"])
        frozen = precomputed[fold]["gradientMatch"]
        lam = float(frozen["lambda"])
        if not np.isfinite(lam) or lam < LAMBDA_LO or lam > LAMBDA_HI:
            raise RuntimeError(f"fold {fold} frozen lambda is outside the pre-specified clip: {lam}")
        trunk, info, te, tr = train_split(fold, e_fit, e_fov, labels, folds, lam, expected)
        saved_epochs = info.pop("epochs")
        (OUT / f"fold{fold}_epochs.json").write_text(json.dumps(plain(saved_epochs), indent=2), encoding="utf-8")
        info["nEpochs"] = len(saved_epochs)
        info["frozenGradientMatch"] = frozen
        train_info.append(info)
        if info["failed"]:
            payload = {"schema": "v3e-grad-scale-match", "reproductionPassed": True, "trainInfo": train_info, "failed": True}
            write_failure(payload)
            print(f"TRAIN_FAIL fold {fold} {info['error']}", flush=True)
            raise RuntimeError(f"fold {fold} failed")
        z = fill_fold(trunk, e_fit, e_fov, labels, pcode, first, te, tr, p5, knn, top5, top20)
        oof[te] = z[te]
        print(
            f"fold {fold} gradScale cancerP5={cancer_mean(p5['A'][te], labels[te]):.4f} "
            f"lambda={lam:.4f} delta={info['reference']['delta']:.6f}",
            flush=True,
        )
        del trunk, z
        torch.cuda.empty_cache()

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
        fold_lambda=np.asarray([row["gradientMatch"]["lambda"] for row in precomputed], dtype=np.float64),
        repro_A_p5=repro_p5["A"].astype(np.float32),
        repro_A_knn=repro_knn["A"].astype(np.float32),
        repro_B_p5=repro_p5["B"].astype(np.float32),
        repro_B_knn=repro_knn["B"].astype(np.float32),
    )
    print("OOF_SAVED", flush=True)

    family = with_holm({
        "gradScale_minus_hardMorph_cancerP5": pack(paired_boot_counts(p5["A"], hard_a_p5, labels, subjects, "cancerP5")),
        "gradScale_minus_hardMorph_prAuc": pack(paired_boot_counts(knn["A"], hard_a_knn, labels, subjects, "prAuc")),
    })
    auxiliary = {
        "versusHardMorph": {
            "A_macroP5": pack(paired_boot_counts(p5["A"], hard_a_p5, labels, subjects, "macroP5")),
            "A_benignP5": pack(paired_boot_counts(p5["A"], hard_a_p5, labels, subjects, "benignP5")),
            "B_cancerP5": pack(paired_boot_counts(p5["B"], hard_b_p5, labels, subjects, "cancerP5")),
            "B_prAuc": pack(paired_boot_counts(knn["B"], hard_b_knn, labels, subjects, "prAuc")),
        },
        "versusResidualNca": {
            "A_cancerP5": pack(paired_boot_counts(p5["A"], nca_a_p5, labels, subjects, "cancerP5")),
            "A_prAuc": pack(paired_boot_counts(knn["A"], nca_a_knn, labels, subjects, "prAuc")),
            "B_cancerP5": pack(paired_boot_counts(p5["B"], nca_b_p5, labels, subjects, "cancerP5")),
            "B_prAuc": pack(paired_boot_counts(knn["B"], nca_b_knn, labels, subjects, "prAuc")),
        },
        "versusLambda1": {
            "role": "unadjusted contrast against the finished lambda=1 screen; not in the Holm family",
            "A_cancerP5": pack(paired_boot_counts(p5["A"], prior_a_p5, labels, subjects, "cancerP5")),
            "A_prAuc": pack(paired_boot_counts(knn["A"], prior_a_knn, labels, subjects, "prAuc")),
            "B_cancerP5": pack(paired_boot_counts(p5["B"], prior_b_p5, labels, subjects, "cancerP5")),
            "B_prAuc": pack(paired_boot_counts(knn["B"], prior_b_knn, labels, subjects, "prAuc")),
        },
    }
    for block in auxiliary.values():
        for value in block.values():
            if isinstance(value, dict):
                value.pop("_holmP", None)
    hard_top5 = neigh["hard_morph__A_top5_cancer"].astype(np.float64)
    hard_top20 = neigh["hard_morph__A_top20_cancer"].astype(np.float64)
    nca_top5 = neigh["residual_nca__A_top5_cancer"].astype(np.float64)
    nca_top20 = neigh["residual_nca__A_top20_cancer"].astype(np.float64)
    neighborhood_raw = {
        "benignTop5_minus_hardMorph": stratum_mean_diff(top5, hard_top5, labels, subjects, 0),
        "benignTop20_minus_hardMorph": stratum_mean_diff(top20, hard_top20, labels, subjects, 0),
        "cancerTop20_minus_hardMorph": stratum_mean_diff(top20, hard_top20, labels, subjects, 1),
        "benignWeightedMass_minus_hardMorph": stratum_mean_diff(knn["A"], hard_a_knn, labels, subjects, 0),
        "cancerWeightedMass_minus_hardMorph": stratum_mean_diff(knn["A"], hard_a_knn, labels, subjects, 1),
        "benignTop5_minus_nca": stratum_mean_diff(top5, nca_top5, labels, subjects, 0),
        "benignTop20_minus_nca": stratum_mean_diff(top20, nca_top20, labels, subjects, 0),
        "cancerTop20_minus_nca": stratum_mean_diff(top20, nca_top20, labels, subjects, 1),
        "benignWeightedMass_minus_nca": stratum_mean_diff(knn["A"], nca_a_knn, labels, subjects, 0),
        "cancerWeightedMass_minus_nca": stratum_mean_diff(knn["A"], nca_a_knn, labels, subjects, 1),
        "benignTop5_minus_lambda1": stratum_mean_diff(top5, prior_top5, labels, subjects, 0),
        "benignTop20_minus_lambda1": stratum_mean_diff(top20, prior_top20, labels, subjects, 0),
        "cancerTop20_minus_lambda1": stratum_mean_diff(top20, prior_top20, labels, subjects, 1),
        "benignWeightedMass_minus_lambda1": stratum_mean_diff(knn["A"], prior_a_knn, labels, subjects, 0),
        "cancerWeightedMass_minus_lambda1": stratum_mean_diff(knn["A"], prior_a_knn, labels, subjects, 1),
    }
    neighborhood = {}
    for name, result in neighborhood_raw.items():
        packed_nb = pack(result)
        packed_nb.pop("_holmP", None)
        packed_nb["nQueries"] = int(result["nQueries"])
        packed_nb["nPatients"] = int(result["nPatients"])
        neighborhood[name] = packed_nb
    bins = {
        "proxyDiam_le_15": diams <= 15.0,
        "proxyDiam_15_to_30": (diams > 15.0) & (diams < 30.0),
        "proxyDiam_ge_30": diams >= 30.0,
    }
    strata = {}
    for name, mask in bins.items():
        # Cancer-only rows. The cohort paired bootstrap would drop every draw
        # because that draw contains no benign query.
        diff = stratum_mean_diff(p5["A"], hard_a_p5, labels, subjects, 1, mask)
        packed = pack(diff)
        packed.pop("_holmP", None)
        strata[name] = {
            "nCancer": int(diff["nQueries"]),
            "nPatients": int(diff["nPatients"]),
            "cancerP5": cancer_mean(np.where(mask, p5["A"], np.nan), labels),
            "minusHardMorph": packed,
        }
    diag = pair_diagnostics(oof, labels)
    diag["cancerQueryTop5CancerFrac"] = float(np.mean(top5[labels == 1]))
    diag["cancerQueryTop20CancerFrac"] = float(np.mean(top20[labels == 1]))
    diag["benignQueryTop5CancerFrac"] = float(np.mean(top5[labels == 0]))
    diag["benignQueryTop20CancerFrac"] = float(np.mean(top20[labels == 0]))
    diag["benignQueryWeightedCancerMass"] = benign_mean(knn["A"], labels)
    diag["cancerQueryWeightedCancerMass"] = cancer_mean(knn["A"], labels)
    points = {"A": retrieval_points(p5["A"], knn["A"], labels), "B": retrieval_points(p5["B"], knn["B"], labels)}
    report = {
        "schema": "v3e-grad-scale-match",
        "role": "one-seed exploratory screen; experiment label, not a confirmed method name",
        "elapsedSeconds": float(time.time() - t0),
        "gpu": torch.cuda.get_device_name(0),
        "lambdaRule": "clip(0.2 * median||g_nca|| / (median||g_benign|| + 1e-8), 1, 100); one untrained training-fold pass; frozen per fold",
        "scale": SCALE,
        "clip": [LAMBDA_LO, LAMBDA_HI],
        "eps": GRAD_EPS,
        "scaleAndClipAreExploratory": True,
        "scaleAndClipWereNotTuned": True,
        "cosineRole": "Recorded to see whether the new term aligns with or conflicts with NCA. The sign is not a training switch.",
        "factor": "same Q75 benign-mass hinge as the lambda=1 screen; only the frozen per-fold weight changes",
        "deltaRule": "Q75 linear interpolation of five untrained passes; RNG restored before training",
        "holmFamily": ["Cancer P@5 minus locked Hard Morph", "kNN PR-AUC minus locked Hard Morph"],
        "pValueRule": "tail count 0 is reported as p < 2/nEffective, not as p=0",
        "rdTargetsAreNotThresholds": True,
        "codeSha256": {
            "thisScript": file_sha256(Path(__file__).resolve()),
            "v3e": file_sha256(JBHI_CODE / "experiments/run_luna25_v3e_nca_extensions.py"),
            "visualOnly": file_sha256(JBHI_CODE / "jbhi/visual_only_v3.py"),
        },
        "reproductionPassed": True,
        "reproduction": reproduction,
        "deltasBeforeTraining": precomputed,
        "trainInfo": train_info,
        "points": points,
        "lockedHardMorph": {"cancerP5": LOCKED_HARD_CANCER, "prAuc": LOCKED_HARD_PR},
        "holmFamilyResults": family,
        "auxiliaryUnadjusted": auxiliary,
        "neighborhoodUnadjusted": neighborhood,
        "proxyDiameterStrataProtocolA": strata,
        "proxyDiameterNote": "Automatic connected-component estimate. The >=30 mm bin is capped near 36 mm and is not a clinical large-nodule stratum.",
        "diagnostics": diag,
        "weightedMassDefinition": "Protocol Top-20 similarity-weighted cancer-neighbor score, averaged within the query class. This is not the training softmax mass.",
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
        fold_lambda=np.asarray([row["gradientMatch"]["lambda"] for row in precomputed], dtype=np.float64),
        repro_A_p5=repro_p5["A"].astype(np.float32),
        repro_A_knn=repro_knn["A"].astype(np.float32),
        repro_B_p5=repro_p5["B"].astype(np.float32),
        repro_B_knn=repro_knn["B"].astype(np.float32),
    )
    print("REPORT_WRITTEN", flush=True)
    print(json.dumps(plain({
        "elapsed": report["elapsedSeconds"],
        "pointsA": points["A"],
        "family": family,
        "frozenLambda": [row["gradientMatch"]["lambda"] for row in precomputed],
        "trainingGradientLog": [row.get("trainingGradientLog") for row in train_info],
    })), flush=True)


if __name__ == "__main__":
    main()
