#!/usr/bin/env python3
"""v3e: one-factor extensions of Residual NCA on LUNA25.

The control is the v3d Residual NCA arm, not v3a. Every trained arm uses the
same residual trunk, 35 epochs, batch 256, AdamW, and seed 42+fold. The test
fold is never used to choose a loss or a head. R&D targets are recorded and
are not selection thresholds. The small-nodule target was left blank.

Direction 1, class prior, without stacking two corrections:
  nca_unweighted: the v3d NCA loss with class weights removed.
  nca_prior: neighbor logits minus log(batch class count), weights off.
    The prior effect is prior minus unweighted, not prior minus the reference.
  nca_batch_balanced: 128 cancer + 128 benign without replacement, weights off.
    The sampling effect is balanced minus unweighted.

Direction 2, hard negatives. Class weights stay on, as in the reference.
  Opposite-class neighbors are reweighted by a softmax of frozen Fit-512
  cosine at temperature 0.05. Weights in a row sum to the negative count.
  Fit-512 is the morphology; the learned embedding is not used to mine.

Direction 3, multi-prototype NCA. Class weights stay on.
  Four learnable cancer prototypes and one benign prototype. Soft assignment
  inside the true class is detached. Retrieval at test time is still gallery
  kNN on the embedding, not a distance to prototypes.

Direction 4, decouple retrieval and ranking.
  nca_then_head: Residual NCA, then a linear head on frozen eval embeddings.
    Unweighted CE, 35 epochs, seed+1000. kNN retrieval should match the reference.
  nca_joint_ce: the same NCA plus unweighted CE with weight 1. This is the
    coupled control, not the decoupled method.

This is not an implementation of BPaCo. Batch balancing is only the sampling arm.
Does not write into v2, v3a, v3b, v3c, or v3d.
"""
from __future__ import annotations

import json
import time
from collections import defaultdict
from pathlib import Path

import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F

from lesion.jbhi.scale_encoder import _soft_knn_nca_loss
from lesion.jbhi.visual_only_v3 import VisualOnlyProjection
from scripts.run_luna25_v3c_protocol import class_summary, holm, paired_boot, rank_from_scores
from scripts.run_luna25_v3d_loss_ablation import (
    cfg_for,
    embed_all,
    l2_rows,
    metric_row,
    new_trunk,
    pair_diagnostics,
    train_custom,
    used_mib,
)

CACHE = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25/cache")
V3C = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3c-protocol-evaluation/oof_scores.npz")
V3D = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3d-metric-learning-ablation")
OUT = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3e-nca-extensions")
HARD_TAU = 0.05
N_CANCER_PROTO = 4
HEAD_CE_WEIGHT = 1.0

VARIANTS = (
    "nca_unweighted",
    "nca_batch_balanced",
    "nca_prior",
    "nca_hard_morph",
    "nca_multiproto",
    "nca_joint_ce",
)
# Retrieval Holm family, protocol A, Cancer P@5 and kNN PR-AUC.
RETRIEVAL_FAMILY = (
    ("nca_unweighted", "residual_nca"),
    ("nca_prior", "nca_unweighted"),
    ("nca_batch_balanced", "nca_unweighted"),
    ("nca_hard_morph", "residual_nca"),
    ("nca_multiproto", "residual_nca"),
    ("nca_joint_ce", "residual_nca"),
)
TRAINED = ("nca_reference", "nca_then_head") + VARIANTS
LOCKED = ("fit512", "v3a_reference", "scale_vis", "residual_nca")
ALL = LOCKED + TRAINED


def nca_with_bias(
    sim: torch.Tensor,
    labels: torch.Tensor,
    temperature: float,
    class_weights: torch.Tensor | None,
    logit_bias: torch.Tensor | None,
) -> torch.Tensor:
    n = sim.shape[0]
    eye = torch.eye(n, dtype=torch.bool, device=sim.device)
    pos_mask = (labels[:, None] == labels[None, :]) & ~eye
    valid = pos_mask.any(dim=1)
    if not bool(valid.any()):
        return sim.new_tensor(0.0)
    logits = sim / temperature
    if logit_bias is not None:
        logits = logits + logit_bias
    logits = logits.masked_fill(eye, -1e9)
    log_denom = torch.logsumexp(logits, dim=1)
    log_num = torch.logsumexp(logits.masked_fill(~pos_mask, -1e9), dim=1)
    per = -(log_num[valid] - log_denom[valid])
    if class_weights is None:
        return per.mean()
    w = class_weights[labels[valid]]
    return (per * w).sum() / w.sum().clamp(min=1e-6)


def prior_bias(labels: torch.Tensor) -> torch.Tensor:
    counts = torch.bincount(labels, minlength=2).float().clamp(min=1.0)
    return -torch.log(counts)[labels][None, :]


def morph_bias(fit_batch: torch.Tensor, labels: torch.Tensor) -> torch.Tensor:
    fit = F.normalize(fit_batch, dim=-1)
    fsim = fit @ fit.T
    eye = torch.eye(fsim.shape[0], dtype=torch.bool, device=fsim.device)
    neg = (labels[:, None] != labels[None, :]) & ~eye
    masked = fsim.masked_fill(~neg, -1e9) / HARD_TAU
    n_neg = neg.sum(dim=1, keepdim=True).float().clamp(min=1.0)
    raw = masked - torch.logsumexp(masked, dim=1, keepdim=True) + torch.log(n_neg)
    return raw.masked_fill(~neg, 0.0)


def proto_nca_loss(
    z: torch.Tensor,
    labels: torch.Tensor,
    prototypes: torch.Tensor,
    temperature: float,
    class_weights: torch.Tensor | None,
) -> torch.Tensor:
    proto = F.normalize(prototypes, dim=-1)
    sim = z @ proto.T
    own = torch.zeros_like(sim, dtype=torch.bool)
    own[:, 0] = labels == 0
    own[:, 1:] = (labels == 1)[:, None]
    target = torch.softmax(sim.detach().masked_fill(~own, -1e9) / temperature, dim=1)
    log_prob = F.log_softmax(sim / temperature, dim=1)
    per = -(target * log_prob).sum(dim=1)
    finite = torch.isfinite(per)
    if not bool(finite.any()):
        return z.new_tensor(0.0)
    if class_weights is None:
        return per[finite].mean()
    w = class_weights[labels[finite]]
    return (per[finite] * w).sum() / w.sum().clamp(min=1e-6)


def natural_step_count(n: int, bs: int) -> int:
    return sum(1 for start in range(0, n, bs) if min(bs, n - start) >= 8)


def take_without_replacement(pool: torch.Tensor, k: int) -> torch.Tensor:
    if pool.numel() >= k:
        return pool[torch.randperm(pool.numel(), device=pool.device)[:k]]
    return pool[torch.randint(0, pool.numel(), (k,), device=pool.device)]


def balanced_batches(y: torch.Tensor, bs: int, n_steps: int) -> list[torch.Tensor]:
    pos = torch.where(y == 1)[0]
    neg = torch.where(y == 0)[0]
    half = bs // 2
    if pos.numel() == 0 or neg.numel() == 0:
        raise RuntimeError("balanced batch needs both classes")
    return [torch.cat([take_without_replacement(pos, half), take_without_replacement(neg, half)]) for _ in range(n_steps)]


def train_variant(
    mode: str,
    x_fit: torch.Tensor,
    x_aux: torch.Tensor,
    y: torch.Tensor,
    cfg,
    class_weights: torch.Tensor,
) -> tuple[nn.Module, nn.Module | None, dict]:
    torch.manual_seed(cfg.seed)
    np.random.seed(cfg.seed)
    dev = x_fit.device
    trunk = new_trunk("residual", cfg).to(dev)
    params: list = list(trunk.parameters())
    prototypes = None
    head = None
    if mode == "multiproto":
        prototypes = nn.Parameter(torch.randn(1 + N_CANCER_PROTO, cfg.visual_dim, device=dev) * 0.02)
        params.append(prototypes)
    if mode == "joint":
        head = nn.Linear(cfg.visual_dim, 2, bias=True).to(dev)
        params += list(head.parameters())
    opt = torch.optim.AdamW(params, lr=cfg.lr, weight_decay=cfg.weight_decay)
    sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=cfg.epochs)
    n = x_fit.shape[0]
    bs = min(cfg.batch_size, n)
    n_steps = natural_step_count(n, bs)
    trunk.train()
    if head is not None:
        head.train()
    last_loss = 0.0
    bad = False
    error = None
    weights = None if mode in {"unweighted", "balanced", "prior"} else class_weights
    for _ in range(cfg.epochs):
        if mode == "balanced":
            batches = balanced_batches(y, bs, n_steps)
        else:
            perm = torch.randperm(n, device=dev)
            batches = [perm[s : s + bs] for s in range(0, n, bs) if perm[s : s + bs].numel() >= 8]
        total, seen = 0.0, 0
        for idx in batches:
            ef, ea, yb = x_fit[idx], x_aux[idx], y[idx]
            try:
                z = trunk(ef, ea)
                sim = z @ z.T
                if mode == "unweighted":
                    loss = _soft_knn_nca_loss(sim, yb, cfg.nca_temperature, class_weights=None)
                elif mode == "balanced":
                    loss = _soft_knn_nca_loss(sim, yb, cfg.nca_temperature, class_weights=None)
                elif mode == "prior":
                    loss = nca_with_bias(sim, yb, cfg.nca_temperature, None, prior_bias(yb))
                elif mode == "hard_morph":
                    loss = nca_with_bias(sim, yb, cfg.nca_temperature, weights, morph_bias(ef, yb))
                elif mode == "multiproto":
                    loss = proto_nca_loss(z, yb, prototypes, cfg.nca_temperature, weights)
                elif mode == "joint":
                    loss = _soft_knn_nca_loss(sim, yb, cfg.nca_temperature, class_weights=weights)
                    loss = loss + HEAD_CE_WEIGHT * F.cross_entropy(head(z), yb)
                else:
                    raise ValueError(mode)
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
    info = {"finalEpochLoss": None if bad else last_loss, "failed": bad, "error": error, "mode": mode}
    if isinstance(trunk, VisualOnlyProjection):
        info["tanhGamma"] = float(torch.tanh(trunk.gamma).detach().cpu())
    if prototypes is not None:
        with torch.no_grad():
            cancer = F.normalize(prototypes[1:], dim=-1)
            gram = cancer @ cancer.T
            info["cancerPrototypeOffCosine"] = float(((gram.sum() - torch.trace(gram)) / (N_CANCER_PROTO * (N_CANCER_PROTO - 1))).cpu())
    trunk.eval()
    if head is not None:
        head.eval()
    return trunk, head, info


def train_frozen_head(z_train: np.ndarray, y_train: np.ndarray, cfg) -> tuple[nn.Linear, dict]:
    torch.manual_seed(cfg.seed + 1000)
    np.random.seed(cfg.seed + 1000)
    dev = torch.device("cuda:0")
    z = torch.from_numpy(np.asarray(z_train, dtype=np.float32)).to(dev)
    y = torch.from_numpy(np.asarray(y_train, dtype=np.int64)).to(dev)
    head = nn.Linear(z.shape[1], 2, bias=True).to(dev)
    opt = torch.optim.AdamW(head.parameters(), lr=cfg.lr, weight_decay=cfg.weight_decay)
    sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=cfg.epochs)
    n = z.shape[0]
    bs = min(cfg.batch_size, n)
    head.train()
    last_loss = 0.0
    bad = False
    error = None
    for _ in range(cfg.epochs):
        perm = torch.randperm(n, device=dev)
        total, seen = 0.0, 0
        for start in range(0, n, bs):
            idx = perm[start : start + bs]
            if idx.numel() < 8:
                continue
            loss = F.cross_entropy(head(z[idx]), y[idx])
            if not torch.isfinite(loss):
                bad = True
                error = "nonfinite loss"
                break
            opt.zero_grad()
            loss.backward()
            torch.nn.utils.clip_grad_norm_(head.parameters(), 2.0)
            opt.step()
            total += float(loss.detach())
            seen += 1
        sched.step()
        last_loss = total / max(seen, 1)
        if bad:
            break
    head.eval()
    return head, {"finalEpochLoss": None if bad else last_loss, "failed": bad, "error": error}


@torch.no_grad()
def apply_head_to_embeddings(head: nn.Module, z: np.ndarray) -> np.ndarray:
    dev = next(head.parameters()).device
    chunks = []
    src = torch.from_numpy(np.asarray(z, dtype=np.float32))
    for i in range(0, len(z), 2048):
        chunks.append(head(src[i : i + 2048].to(dev))[:, 1].detach().cpu().numpy())
    return np.concatenate(chunks).astype(np.float32)


@torch.no_grad()
def apply_head_through_trunk(head: nn.Module, trunk: nn.Module, e_fit: np.ndarray, e_aux: np.ndarray) -> np.ndarray:
    return apply_head_to_embeddings(head, embed_all(trunk, e_fit, e_aux))


def add_head_metrics(row: dict, head: np.ndarray | None, labels: np.ndarray, mask: np.ndarray) -> dict:
    row["headRocAuc"] = None
    row["headPrAuc"] = None
    row["headSensAt90Spec"] = None
    if head is None:
        return row
    hmask = mask & np.isfinite(head)
    if (labels[hmask] == 1).sum() == 0 or (labels[hmask] == 0).sum() == 0:
        return row
    cls = class_summary(head, labels, hmask)
    row["headRocAuc"] = cls["rocAuc"]
    row["headPrAuc"] = cls["prAuc"]
    row["headSensAt90Spec"] = cls.get("sensAt90Spec")
    return row


def boot_diff(a: np.ndarray, b: np.ndarray, mask: np.ndarray, subjects: list[str]) -> dict:
    groups: dict[str, list[int]] = defaultdict(list)
    for i, s in enumerate(subjects):
        if mask[i] and np.isfinite(a[i]) and np.isfinite(b[i]):
            groups[s].append(i)
    pats = sorted(groups)
    if not pats:
        return {"diff": None, "ci95": None, "pValue": None, "n": 0, "nPatients": 0}
    obs_idx = [i for s in pats for i in groups[s]]
    obs = float(np.mean(a[obs_idx] - b[obs_idx]))
    rng = np.random.default_rng(42)
    boots = []
    for _ in range(5000):
        pick = rng.integers(0, len(pats), size=len(pats))
        idx = [i for j in pick for i in groups[pats[j]]]
        boots.append(float(np.mean(a[idx] - b[idx])))
    arr = np.asarray(boots)
    lo, hi = [float(x) for x in np.percentile(arr, [2.5, 97.5])]
    p = float(min(1.0, 2.0 * min(float(np.mean(arr <= 0.0)), float(np.mean(arr >= 0.0)))))
    return {"diff": obs, "ci95": [lo, hi], "pValue": p, "n": int(len(obs_idx)), "nPatients": int(len(pats))}


def main() -> None:
    if not torch.cuda.is_available():
        raise RuntimeError("CUDA is not available")
    if used_mib() > 2048:
        raise RuntimeError(f"GPU 0 occupied: {used_mib()} MiB")
    torch.backends.cudnn.benchmark = False
    t0 = time.time()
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
    locked_npz = np.load(V3D / "oof_scores.npz")
    locked_report = json.loads((V3D / "report.json").read_text(encoding="utf-8"))
    locked_cp5 = float(locked_report["summaries"]["A_all_records"]["residual_nca"]["cancerP5"])
    subjects = [str(int(s)) for s in pcode]
    n = len(labels)
    protocols = ("A_all_records", "B_first_per_nodule")
    store = {proto: {m: {k: np.full(n, np.nan) for k in ("p5", "knn", "hit5")} for m in ALL} for proto in protocols}
    for src, dst in (
        ("fit512", "fit512"),
        ("v3a_reference", "v3a_reference"),
        ("scale_vis", "scale_vis"),
        ("residual_nca", "residual_nca"),
    ):
        for proto, prefix in (("A_all_records", "A"), ("B_first_per_nodule", "B")):
            store[proto][dst]["p5"] = locked_npz[f"{prefix}__{src}__p5"].astype(np.float64)
            store[proto][dst]["knn"] = locked_npz[f"{prefix}__{src}__knn"].astype(np.float64)
    head_scores = {m: np.full(n, np.nan) for m in ("nca_then_head", "nca_joint_ce")}
    train_info: dict[str, list] = {m: [] for m in TRAINED}
    oof_z = {m: np.zeros((n, e_fit.shape[1]), dtype=np.float32) for m in TRAINED}
    mode_of = {
        "nca_unweighted": "unweighted",
        "nca_batch_balanced": "balanced",
        "nca_prior": "prior",
        "nca_hard_morph": "hard_morph",
        "nca_multiproto": "multiproto",
        "nca_joint_ce": "joint",
    }

    for fold in range(5):
        val_f = (fold + 1) % 5
        te = np.where(folds == fold)[0]
        tr = np.where((folds != fold) & (folds != val_f))[0]
        cfg = cfg_for(fold)
        y_tr = torch.from_numpy(labels[tr]).to("cuda:0")
        counts = torch.bincount(y_tr, minlength=2).float().clamp(min=1.0)
        class_weights = (counts.sum() / (counts.numel() * counts)).to("cuda:0")
        x_fit = torch.from_numpy(e_fit[tr]).to("cuda:0")
        x_aux = torch.from_numpy(e_fov[tr]).to("cuda:0")
        specs = {"A_all_records": (te, tr), "B_first_per_nodule": (te[first[te]], tr[first[tr]])}

        def publish(name: str, z: np.ndarray, head: np.ndarray | None) -> None:
            oof_z[name][te] = z[te]
            if head is not None:
                head_scores[name][te] = head[te]
            zn = l2_rows(z)
            cancer = labels[te] == 1
            for proto, (queries, gallery) in specs.items():
                ranked = rank_from_scores(
                    zn[queries] @ zn[gallery].T,
                    labels[gallery],
                    labels[queries],
                    pcode[gallery],
                    unique_patient=False,
                )
                store[proto][name]["p5"][queries] = ranked["p5"]
                store[proto][name]["knn"][queries] = ranked["knnCancerScore"]
                store[proto][name]["hit5"][queries] = ranked["hit5"]
            local = rank_from_scores(
                zn[te] @ zn[tr].T, labels[tr], labels[te], pcode[tr], unique_patient=False
            )
            print(
                f"fold {fold} {name} cancerP5={float(np.mean(local['p5'][cancer])):.4f}",
                flush=True,
            )

        trunk, _, info = train_custom("residual", "nca", x_fit, x_aux, y_tr, cfg, class_weights)
        z_ref = embed_all(trunk, e_fit, e_fov)
        train_info["nca_reference"].append(info)
        publish("nca_reference", z_ref, None)
        del trunk
        torch.cuda.empty_cache()

        trunk, _, info = train_custom("residual", "nca", x_fit, x_aux, y_tr, cfg, class_weights)
        z_head = embed_all(trunk, e_fit, e_fov)
        head, head_info = train_frozen_head(z_head[tr], labels[tr], cfg)
        head_vec = apply_head_to_embeddings(head, z_head)
        info = dict(info)
        info["headFinalEpochLoss"] = head_info["finalEpochLoss"]
        info["headFailed"] = head_info["failed"]
        info["headError"] = head_info["error"]
        train_info["nca_then_head"].append(info)
        publish("nca_then_head", z_head, None if head_info["failed"] else head_vec)
        del trunk, head
        torch.cuda.empty_cache()

        for name, mode in mode_of.items():
            trunk, joint_head, info = train_variant(mode, x_fit, x_aux, y_tr, cfg, class_weights)
            if info["failed"]:
                train_info[name].append(info)
                print(f"fold {fold} {name} FAILED {info['error']}", flush=True)
                del trunk
                torch.cuda.empty_cache()
                continue
            z = embed_all(trunk, e_fit, e_fov)
            head_vec = None
            if joint_head is not None:
                head_vec = apply_head_through_trunk(joint_head, trunk, e_fit, e_fov)
            loss_txt = "none" if info["finalEpochLoss"] is None else f"{info['finalEpochLoss']:.4f}"
            train_info[name].append(info)
            publish(name, z, head_vec)
            print(f"  loss={loss_txt}", flush=True)
            del trunk
            if joint_head is not None:
                del joint_head
            torch.cuda.empty_cache()
        del x_fit, x_aux, y_tr, class_weights
        torch.cuda.empty_cache()

    def summarize(proto: str) -> dict:
        mask = np.isfinite(store[proto]["residual_nca"]["p5"])
        if proto == "A_all_records":
            mask = np.ones(n, dtype=bool)
        out = {}
        for name in ALL:
            use = mask & np.isfinite(store[proto][name]["p5"]) & np.isfinite(store[proto][name]["knn"])
            if (labels[use] == 1).sum() == 0 or (labels[use] == 0).sum() == 0:
                out[name] = {"failed": True, "n": int(use.sum())}
                continue
            hit = store[proto][name]["hit5"]
            hit_ok = bool(np.isfinite(hit[use]).all())
            row = metric_row(
                store[proto][name]["p5"],
                store[proto][name]["knn"],
                hit if hit_ok else np.zeros(n, dtype=np.float64),
                labels,
                use,
            )
            if not hit_ok:
                row["cancerHit5"] = None
            head = head_scores.get(name)
            add_head_metrics(row, head, labels, use)
            fit_cp5 = float(np.mean(store[proto]["fit512"]["p5"][use & (labels == 1)]))
            ref_cp5 = float(np.mean(store[proto]["residual_nca"]["p5"][use & (labels == 1)]))
            row["cancerP5RelativeToFit512"] = (row["cancerP5"] - fit_cp5) / fit_cp5
            row["cancerP5MinusResidualNca"] = row["cancerP5"] - ref_cp5
            out[name] = row
        return out

    summaries = {proto: summarize(proto) for proto in protocols}

    def contrast(proto: str, left: str, right: str, kind: str, source: str = "knn") -> dict:
        if source == "knn":
            key = "p5" if kind == "cancerP5" else "knn"
            aa = store[proto][left][key]
            bb = store[proto][right][key]
        elif source == "head":
            aa = head_scores[left]
            key = "knn"
            bb = store[proto][right][key]
        else:
            raise ValueError(source)
        if not np.any(np.isfinite(aa) & np.isfinite(bb)):
            return {"diff": None, "ci95": None, "pValue": None, "nEffective": 0, "significantUnadjusted": False, "skipped": "no finite paired scores"}
        return paired_boot(aa, bb, labels, subjects, kind)

    retrieval = {}
    for left, right in RETRIEVAL_FAMILY:
        for kind in ("cancerP5", "prAuc"):
            retrieval[f"{left}_minus_{right}_{kind}"] = contrast("A_all_records", left, right, kind)
    usable = {k: v["pValue"] for k, v in retrieval.items() if isinstance(v.get("pValue"), float)}
    adj = holm(usable) if usable else {}
    for k in retrieval:
        retrieval[k]["pHolm"] = adj.get(k)

    ranking = {
        "nca_then_head_minus_residualNca_prAuc": contrast("A_all_records", "nca_then_head", "residual_nca", "prAuc", "head"),
        "nca_then_head_minus_residualNca_rocAuc": contrast("A_all_records", "nca_then_head", "residual_nca", "rocAuc", "head"),
        "nca_joint_ce_minus_residualNca_prAuc": contrast("A_all_records", "nca_joint_ce", "residual_nca", "prAuc", "head"),
        "nca_joint_ce_minus_residualNca_rocAuc": contrast("A_all_records", "nca_joint_ce", "residual_nca", "rocAuc", "head"),
    }
    rank_usable = {k: v["pValue"] for k, v in ranking.items() if isinstance(v.get("pValue"), float)}
    rank_adj = holm(rank_usable) if rank_usable else {}
    for k in ranking:
        ranking[k]["pHolm"] = rank_adj.get(k)

    secondary = {}
    for name in VARIANTS:
        secondary[f"protocolB_{name}_minus_residualNca_cancerP5"] = contrast("B_first_per_nodule", name, "residual_nca", "cancerP5")
    secondary["protocolA_prior_minus_residualNca_cancerP5"] = contrast("A_all_records", "nca_prior", "residual_nca", "cancerP5")
    secondary["protocolA_prior_minus_residualNca_prAuc"] = contrast("A_all_records", "nca_prior", "residual_nca", "prAuc")
    secondary["protocolA_balanced_minus_residualNca_cancerP5"] = contrast("A_all_records", "nca_batch_balanced", "residual_nca", "cancerP5")
    secondary["protocolA_balanced_minus_residualNca_prAuc"] = contrast("A_all_records", "nca_batch_balanced", "residual_nca", "prAuc")
    secondary["protocolB_then_head_minus_residualNca_prAuc"] = contrast("B_first_per_nodule", "nca_then_head", "residual_nca", "prAuc", "head")
    secondary["protocolB_then_head_minus_residualNca_rocAuc"] = contrast("B_first_per_nodule", "nca_then_head", "residual_nca", "rocAuc", "head")
    secondary["protocolB_joint_minus_residualNca_prAuc"] = contrast("B_first_per_nodule", "nca_joint_ce", "residual_nca", "prAuc", "head")
    secondary["protocolB_joint_minus_residualNca_rocAuc"] = contrast("B_first_per_nodule", "nca_joint_ce", "residual_nca", "rocAuc", "head")

    small_mask = (labels == 1) & (diams <= 15.0) & np.isfinite(store["A_all_records"]["residual_nca"]["p5"])
    small = {}
    for name in ALL:
        aa = store["A_all_records"][name]["p5"]
        use = small_mask & np.isfinite(aa)
        small[name] = {
            "n": int(use.sum()),
            "cancerP5": None if use.sum() == 0 else float(np.mean(aa[use])),
        }
        if name != "residual_nca" and name in TRAINED:
            small[name]["minusResidualNca"] = boot_diff(aa, store["A_all_records"]["residual_nca"]["p5"], small_mask, subjects)

    diagnostics = {}
    for name in TRAINED:
        present = np.linalg.norm(oof_z[name], axis=1) > 0
        diagnostics[name] = pair_diagnostics(oof_z[name][present], labels[present]) if present.sum() > 30 else {"failed": True}
        diagnostics[name]["foldsFailed"] = int(sum(bool(x.get("failed")) for x in train_info[name]))
        cosines = [x.get("cancerPrototypeOffCosine") for x in train_info[name] if x.get("cancerPrototypeOffCosine") is not None]
        if cosines:
            diagnostics[name]["cancerPrototypeOffCosineMean"] = float(np.mean(cosines))

    ref_cp5 = summaries["A_all_records"]["nca_reference"].get("cancerP5")
    head_cp5 = summaries["A_all_records"]["nca_then_head"].get("cancerP5")
    locked_from_scores = float(np.mean(store["A_all_records"]["residual_nca"]["p5"][labels == 1]))
    reproduction = {
        "lockedResidualNcaCancerP5": locked_cp5,
        "lockedResidualNcaCancerP5FromScores": locked_from_scores,
        "retrainedReferenceCancerP5": ref_cp5,
        "referenceMinusLocked": None if ref_cp5 is None else float(ref_cp5 - locked_from_scores),
        "frozenHeadRetrievalMinusReference": None if head_cp5 is None or ref_cp5 is None else float(head_cp5 - ref_cp5),
    }
    report = {
        "schema": "v3e-nca-extensions",
        "elapsedSeconds": round(time.time() - t0, 1),
        "gpu": torch.cuda.get_device_name(0),
        "seed": "42+fold",
        "control": "v3d residual_nca",
        "fixedChoices": {
            "hardMorphTemperature": HARD_TAU,
            "cancerPrototypes": N_CANCER_PROTO,
            "benignPrototypes": 1,
            "jointCeWeight": HEAD_CE_WEIGHT,
            "frozenHeadSeedOffset": 1000,
            "retrievalFamily": [f"{a}_minus_{b}" for a, b in RETRIEVAL_FAMILY],
            "rankingFamily": list(ranking),
            "rdTargetsAreNotThresholds": True,
        },
        "rdTargets": {
            "cancerP5": 0.45,
            "macroP5": 0.69,
            "rocAuc": 0.86,
            "prAuc": 0.48,
            "smallNoduleCancerP5": None,
        },
        "reproduction": reproduction,
        "holmRetrievalExpected": 12,
        "holmRetrievalComputed": len(usable),
        "holmRankingExpected": 4,
        "holmRankingComputed": len(rank_usable),
        "retrievalFamily": retrieval,
        "rankingFamily": ranking,
        "secondary": secondary,
        "proxyLe15CancerP5": small,
        "diagnostics": diagnostics,
        "trainInfo": train_info,
        "summaries": summaries,
    }
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    np.savez_compressed(
        OUT / "oof_scores.npz",
        labels=labels,
        folds=folds,
        anon_patient=pcode,
        first_nodule=first,
        proxy_diameter_mm=diams.astype(np.float32),
        **{f"A__{m}__p5": store["A_all_records"][m]["p5"] for m in ALL},
        **{f"A__{m}__knn": store["A_all_records"][m]["knn"] for m in ALL},
        **{f"B__{m}__p5": store["B_first_per_nodule"][m]["p5"] for m in ALL},
        **{f"B__{m}__knn": store["B_first_per_nodule"][m]["knn"] for m in ALL},
        **{f"head__{m}": head_scores[m] for m in head_scores},
    )
    if reproduction["referenceMinusLocked"] is None or abs(reproduction["referenceMinusLocked"]) > 1e-6:
        raise RuntimeError(f"Residual NCA reference did not reproduce v3d: {reproduction}")
    a = summaries["A_all_records"]
    print(json.dumps({
        "elapsed": report["elapsedSeconds"],
        "reproduction": reproduction,
        "A_cancerP5": {m: a[m].get("cancerP5") for m in ALL},
        "A_prAuc": {m: a[m].get("prAuc") for m in ALL},
        "A_headPr": {m: a[m].get("headPrAuc") for m in ALL},
        "A_headRoc": {m: a[m].get("headRocAuc") for m in ALL},
        "retrieval_cancerP5": {
            k: {"diff": retrieval[k]["diff"], "ci95": retrieval[k]["ci95"], "p": retrieval[k]["pValue"], "pHolm": retrieval[k]["pHolm"]}
            for k in retrieval if k.endswith("cancerP5")
        },
        "ranking": {
            k: {"diff": ranking[k]["diff"], "ci95": ranking[k]["ci95"], "p": ranking[k]["pValue"], "pHolm": ranking[k]["pHolm"]}
            for k in ranking
        },
    }, indent=2))


if __name__ == "__main__":
    main()
