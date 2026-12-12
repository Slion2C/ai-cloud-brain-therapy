#!/usr/bin/env python3
"""v3d: one-factor ablation of the visual metric head on LUNA25.

The question is which piece produces the Cancer P@5 gain of v3a over frozen
Fit-512. Every trained arm uses the same folds, 35 epochs, batch size 256,
AdamW, and seed 42+fold. The test fold is never used to choose a loss.

Attribution family, fixed before the run, protocol A, Holm across both
primary endpoints (Cancer P@5 and kNN PR-AUC):
  residual CE versus Fit-512
  residual NCA versus residual CE
  label Gram versus residual CE
  label Gram + NCA versus label Gram
  label Gram + NCA + anchor versus label Gram + NCA
  residual CE versus linear CE
  residual CE versus plain MLP CE
  label Gram versus visual-only Gram

SCALE-Vis is a separate route. It is not one of these factors.
Classical metric losses are controls under the same residual trunk.
kNN PR-AUC is the comparable ranking endpoint. A classifier or proxy score
is stored separately and is not mixed into that column.

Does not write into v2, v3a, v3b, or v3c.
"""
from __future__ import annotations

import json
import math
import time
from pathlib import Path

import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F

from lesion.jbhi.scale_encoder import (
    ScaleEncoderConfig,
    _soft_knn_nca_loss,
    _supcon_loss,
    encode_scale_aware,
    train_scale_encoder,
)
from lesion.jbhi.visual_only_v3 import VisualOnlyProjection, train_visual_only
from scripts.run_luna25_v3c_protocol import class_summary, holm, paired_boot, rank_from_scores

CACHE = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25/cache")
V3C = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3c-protocol-evaluation/oof_scores.npz")
OUT = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3d-metric-learning-ablation")
N_BOOT = 5000

# Controls and the v2 route. Not in the attribution family.
CONTROLS = (
    "residual_supcon",
    "residual_triplet",
    "proxy_nca",
    "proxy_anchor",
    "multi_similarity",
    "circle",
    "arcface",
    "cosface",
    "scale_vis",
)


def used_mib() -> int:
    free, total = torch.cuda.mem_get_info(0)
    return int((total - free) / (1024 ** 2))


def l2_rows(x: np.ndarray) -> np.ndarray:
    nrm = np.linalg.norm(x, axis=1, keepdims=True)
    return (x / np.clip(nrm, 1e-8, None)).astype(np.float32)


def cfg_for(fold: int) -> ScaleEncoderConfig:
    return ScaleEncoderConfig(
        visual_dim=1024,
        geom_dim=15,
        aux_visual_dim=1024,
        epochs=35,
        batch_size=256,
        seed=42 + fold,
    )


class PlainMLP(nn.Module):
    """Same width and dropout as the v3a block, without the skip."""

    def __init__(self, cfg: ScaleEncoderConfig):
        super().__init__()
        in_dim = cfg.visual_dim + cfg.aux_visual_dim
        self.mlp = nn.Sequential(
            nn.Dropout(cfg.dropout),
            nn.Linear(in_dim, cfg.hidden_dim),
            nn.LayerNorm(cfg.hidden_dim),
            nn.GELU(),
            nn.Dropout(cfg.dropout),
            nn.Linear(cfg.hidden_dim, cfg.visual_dim),
        )

    def forward(self, e_fit: torch.Tensor, e_aux: torch.Tensor) -> torch.Tensor:
        h = torch.cat([F.normalize(e_fit, dim=-1), F.normalize(e_aux, dim=-1)], dim=-1)
        return F.normalize(self.mlp(h), dim=-1)


class LinearMap(nn.Module):
    def __init__(self, cfg: ScaleEncoderConfig):
        super().__init__()
        in_dim = cfg.visual_dim + cfg.aux_visual_dim
        self.map = nn.Linear(in_dim, cfg.visual_dim)

    def forward(self, e_fit: torch.Tensor, e_aux: torch.Tensor) -> torch.Tensor:
        h = torch.cat([F.normalize(e_fit, dim=-1), F.normalize(e_aux, dim=-1)], dim=-1)
        return F.normalize(self.map(h), dim=-1)


def batch_hard_triplet(z: torch.Tensor, y: torch.Tensor, margin: float = 0.2) -> torch.Tensor:
    dist = torch.cdist(z, z, p=2)
    eye = torch.eye(z.shape[0], dtype=torch.bool, device=z.device)
    same = (y[:, None] == y[None, :]) & ~eye
    neg = y[:, None] != y[None, :]
    valid = same.any(dim=1) & neg.any(dim=1)
    if not valid.any():
        return z.new_tensor(0.0)
    hardest_pos = dist.masked_fill(~same, -1.0).max(dim=1).values
    hardest_neg = dist.masked_fill(~neg, 1e9).min(dim=1).values
    return F.relu(hardest_pos[valid] - hardest_neg[valid] + margin).mean()


def multi_similarity(z: torch.Tensor, y: torch.Tensor) -> torch.Tensor:
    # Wang et al., CVPR 2019 defaults. Not tuned.
    alpha, beta, lam, eps = 2.0, 50.0, 0.5, 0.1
    sim = z @ z.T
    eye = torch.eye(z.shape[0], dtype=torch.bool, device=z.device)
    same = (y[:, None] == y[None, :]) & ~eye
    neg = ~same & ~eye
    losses = []
    for i in range(z.shape[0]):
        sp = sim[i][same[i]]
        sn = sim[i][neg[i]]
        if sp.numel() == 0 or sn.numel() == 0:
            continue
        sp_m = sp[sp < sn.max().detach() + eps]
        sn_m = sn[sn > sp.min().detach() - eps]
        if sp_m.numel() == 0:
            sp_m = sp
        if sn_m.numel() == 0:
            sn_m = sn
        lp = torch.logaddexp(sp_m.new_tensor(0.0), torch.logsumexp(-alpha * (sp_m - lam), dim=0)) / alpha
        ln = torch.logaddexp(sn_m.new_tensor(0.0), torch.logsumexp(beta * (sn_m - lam), dim=0)) / beta
        losses.append(lp + ln)
    if not losses:
        return z.new_tensor(0.0)
    return torch.stack(losses).mean()


def circle_loss(z: torch.Tensor, y: torch.Tensor) -> torch.Tensor:
    # Sun et al., CVPR 2020 cosine form. gamma and margin are the paper defaults.
    margin, gamma = 0.25, 256.0
    op, on = 1.0 + margin, -margin
    dp, dn = 1.0 - margin, margin
    sim = z @ z.T
    eye = torch.eye(z.shape[0], dtype=torch.bool, device=z.device)
    same = (y[:, None] == y[None, :]) & ~eye
    neg = ~same & ~eye
    losses = []
    for i in range(z.shape[0]):
        sp = sim[i][same[i]]
        sn = sim[i][neg[i]]
        if sp.numel() == 0 or sn.numel() == 0:
            continue
        ap = torch.clamp(op - sp.detach(), min=0.0)
        an = torch.clamp(sn.detach() - on, min=0.0)
        lp = torch.logsumexp(-gamma * ap * (sp - dp), dim=0)
        ln = torch.logsumexp(gamma * an * (sn - dn), dim=0)
        losses.append(torch.logaddexp(sp.new_tensor(0.0), lp + ln))
    if not losses:
        return z.new_tensor(0.0)
    return torch.stack(losses).mean()


def proxy_nca_loss(z: torch.Tensor, y: torch.Tensor, proxies: torch.Tensor) -> torch.Tensor:
    p = F.normalize(proxies, dim=-1)
    dist = torch.cdist(z, p, p=2).pow(2)
    picked = dist[torch.arange(z.shape[0], device=z.device), y]
    return (picked + torch.logsumexp(-dist, dim=1)).mean()


def proxy_anchor_loss(z: torch.Tensor, y: torch.Tensor, proxies: torch.Tensor) -> torch.Tensor:
    # Kim et al., CVPR 2020 defaults.
    alpha, delta = 32.0, 0.1
    p = F.normalize(proxies, dim=-1)
    sim = z @ p.T
    pos_term = sim.new_tensor(0.0)
    n_pos = 0
    neg_term = sim.new_tensor(0.0)
    for c in range(p.shape[0]):
        sp = sim[y == c, c]
        sn = sim[y != c, c]
        if sp.numel() > 0:
            pos_term = pos_term + torch.logaddexp(sp.new_tensor(0.0), torch.logsumexp(-alpha * (sp - delta), dim=0))
            n_pos += 1
        if sn.numel() > 0:
            neg_term = neg_term + torch.logaddexp(sn.new_tensor(0.0), torch.logsumexp(alpha * (sn + delta), dim=0))
    return pos_term / max(n_pos, 1) + neg_term / p.shape[0]


def arcface_logits(z: torch.Tensor, weight: torch.Tensor, y: torch.Tensor, s: float = 64.0, m: float = 0.5) -> torch.Tensor:
    cosine = (z @ F.normalize(weight, dim=-1).T).clamp(-1.0 + 1e-7, 1.0 - 1e-7)
    sine = torch.sqrt((1.0 - cosine.square()).clamp(min=1e-7))
    cos_m, sin_m = math.cos(m), math.sin(m)
    phi = cosine * cos_m - sine * sin_m
    th = math.cos(math.pi - m)
    mm = math.sin(math.pi - m) * m
    phi = torch.where(cosine > th, phi, cosine - mm)
    one = F.one_hot(y, num_classes=weight.shape[0]).bool()
    logits = torch.where(one, phi, cosine)
    return s * logits


def cosface_logits(z: torch.Tensor, weight: torch.Tensor, y: torch.Tensor, s: float = 64.0, m: float = 0.35) -> torch.Tensor:
    cosine = z @ F.normalize(weight, dim=-1).T
    one = F.one_hot(y, num_classes=weight.shape[0]).bool()
    logits = torch.where(one, cosine - m, cosine)
    return s * logits


def gram_target(ef: torch.Tensor, ea: torch.Tensor, yb: torch.Tensor, eta_y: float) -> torch.Tensor:
    eb = F.normalize(ef, dim=-1)
    s_vis = eb @ eb.T
    s_vis = 0.75 * s_vis + 0.25 * (F.normalize(ea, dim=-1) @ F.normalize(ea, dim=-1).T)
    same = (yb[:, None] == yb[None, :]).float()
    s_y = same * 1.0 + (1.0 - same) * (-0.2)
    vis_w = max(0.0, 1.0 - eta_y)
    return vis_w * s_vis + eta_y * s_y


def new_trunk(kind: str, cfg: ScaleEncoderConfig) -> nn.Module:
    if kind == "linear":
        return LinearMap(cfg)
    if kind == "mlp":
        return PlainMLP(cfg)
    if kind == "residual":
        return VisualOnlyProjection(cfg)
    raise ValueError(kind)


@torch.no_grad()
def embed_all(trunk: nn.Module, e_fit: np.ndarray, e_aux: np.ndarray) -> np.ndarray:
    dev = next(trunk.parameters()).device
    trunk.eval()
    out = []
    xf = torch.from_numpy(e_fit)
    xa = torch.from_numpy(e_aux)
    for i in range(0, len(e_fit), 1024):
        z = trunk(xf[i : i + 1024].to(dev), xa[i : i + 1024].to(dev))
        out.append(z.detach().cpu().numpy())
    return np.concatenate(out, axis=0).astype(np.float32)


def train_custom(
    kind: str,
    loss_name: str,
    x_fit: torch.Tensor,
    x_aux: torch.Tensor,
    y: torch.Tensor,
    cfg: ScaleEncoderConfig,
    class_weights: torch.Tensor,
) -> tuple[nn.Module, nn.Module | None, dict]:
    torch.manual_seed(cfg.seed)
    np.random.seed(cfg.seed)
    dev = x_fit.device
    trunk = new_trunk(kind, cfg).to(dev)
    extra: nn.Module | None = None
    params = list(trunk.parameters())
    if loss_name in {"ce", "arcface", "cosface"}:
        extra = nn.Linear(cfg.visual_dim, 2, bias=True).to(dev)
        params += list(extra.parameters())
    elif loss_name in {"proxy_nca", "proxy_anchor"}:
        extra = nn.Parameter(torch.randn(2, cfg.visual_dim, device=dev))
        params.append(extra)
    opt = torch.optim.AdamW(params, lr=cfg.lr, weight_decay=cfg.weight_decay)
    sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=cfg.epochs)
    n = x_fit.shape[0]
    bs = min(cfg.batch_size, n)
    trunk.train()
    if isinstance(extra, nn.Module):
        extra.train()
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
            ef, ea, yb = x_fit[idx], x_aux[idx], y[idx]
            try:
                z = trunk(ef, ea)
                if loss_name == "ce":
                    loss = F.cross_entropy(extra(z), yb)
                elif loss_name == "supcon":
                    loss = _supcon_loss(z, yb, cfg.temperature, class_weights=None)
                elif loss_name == "triplet":
                    loss = batch_hard_triplet(z, yb, margin=0.2)
                elif loss_name == "nca":
                    loss = _soft_knn_nca_loss(z @ z.T, yb, cfg.nca_temperature, class_weights=class_weights)
                elif loss_name == "arcface":
                    loss = F.cross_entropy(arcface_logits(z, extra.weight, yb), yb)
                elif loss_name == "cosface":
                    loss = F.cross_entropy(cosface_logits(z, extra.weight, yb), yb)
                elif loss_name == "proxy_nca":
                    loss = proxy_nca_loss(z, yb, extra)
                elif loss_name == "proxy_anchor":
                    loss = proxy_anchor_loss(z, yb, extra)
                elif loss_name == "multi_similarity":
                    loss = multi_similarity(z, yb)
                elif loss_name == "circle":
                    loss = circle_loss(z, yb)
                elif loss_name in {"gram_visual", "gram_label", "gram_label_nca", "gram_full"}:
                    eta = 0.0 if loss_name == "gram_visual" else cfg.eta_y
                    target = gram_target(ef, ea, yb, eta)
                    sim = z @ z.T
                    eye = torch.eye(z.shape[0], dtype=torch.bool, device=dev)
                    loss = F.mse_loss(sim[~eye], target[~eye])
                    if loss_name in {"gram_label_nca", "gram_full"}:
                        loss = loss + cfg.nca_weight * _soft_knn_nca_loss(
                            sim, yb, cfg.nca_temperature, class_weights=class_weights
                        )
                    if loss_name == "gram_full":
                        loss = loss + cfg.anchor_weight * (1.0 - (z * F.normalize(ef, dim=-1)).sum(dim=-1)).mean()
                else:
                    raise ValueError(loss_name)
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
    if isinstance(trunk, VisualOnlyProjection):
        info["tanhGamma"] = float(torch.tanh(trunk.gamma).detach().cpu())
    trunk.eval()
    if isinstance(extra, nn.Module):
        extra.eval()
    return trunk, extra, info


@torch.no_grad()
def supplementary_score(loss_name: str, trunk: nn.Module, extra, e_fit: np.ndarray, e_aux: np.ndarray) -> np.ndarray | None:
    if extra is None:
        return None
    dev = next(trunk.parameters()).device
    chunks = []
    xf = torch.from_numpy(e_fit)
    xa = torch.from_numpy(e_aux)
    for i in range(0, len(e_fit), 1024):
        z = trunk(xf[i : i + 1024].to(dev), xa[i : i + 1024].to(dev))
        if loss_name in {"ce"}:
            score = extra(z)[:, 1]
        elif loss_name in {"arcface", "cosface"}:
            w = F.normalize(extra.weight, dim=-1)
            score = z @ w[1]
        elif loss_name in {"proxy_nca", "proxy_anchor"}:
            p = F.normalize(extra, dim=-1)
            score = z @ p[1]
        else:
            return None
        chunks.append(score.detach().cpu().numpy())
    return np.concatenate(chunks).astype(np.float32)


def pair_diagnostics(z: np.ndarray, y: np.ndarray) -> dict:
    z = l2_rows(z)

    def off_mean(idx: np.ndarray) -> float | None:
        if len(idx) < 2:
            return None
        g = z[idx] @ z[idx].T
        return float((g.sum() - np.trace(g)) / (len(idx) * (len(idx) - 1)))

    cancer = np.where(y == 1)[0]
    benign = np.where(y == 0)[0]
    xc = z - z.mean(axis=0, keepdims=True)
    singular = np.linalg.svd(xc, compute_uv=False)
    p = singular / singular.sum()
    p = p[p > 0]
    erank = float(np.exp(-(p * np.log(p)).sum()))

    def to_own(idx: np.ndarray) -> float | None:
        if len(idx) == 0:
            return None
        c = z[idx].mean(axis=0)
        c = c / max(float(np.linalg.norm(c)), 1e-8)
        return float((z[idx] @ c).mean())

    return {
        "cancerCancerCosine": off_mean(cancer),
        "benignBenignCosine": off_mean(benign),
        "cancerBenignCosine": float((z[cancer] @ z[benign].T).mean()) if len(cancer) and len(benign) else None,
        "effectiveRank": erank,
        "top10SingularEnergy": float(singular[:10].sum() / singular.sum()),
        "meanFeatureVariance": float(z.var(axis=0).mean()),
        "cancerToOwnCentroid": to_own(cancer),
        "benignToOwnCentroid": to_own(benign),
    }


def jaccard_rows(a: np.ndarray, b: np.ndarray) -> float:
    vals = []
    for i in range(len(a)):
        sa, sb = set(a[i].tolist()), set(b[i].tolist())
        union = len(sa | sb)
        vals.append(len(sa & sb) / union if union else 1.0)
    return float(np.mean(vals)) if vals else float("nan")


def centroid_cosine(query: np.ndarray, ref: np.ndarray) -> float:
    if len(query) == 0 or len(ref) == 0:
        return float("nan")
    c = ref.mean(axis=0)
    c = c / max(float(np.linalg.norm(c)), 1e-8)
    q = l2_rows(query)
    return float((q @ c).mean())


def fill_ranked(slot: dict, queries: np.ndarray, ranked: dict) -> None:
    slot["p5"][queries] = ranked["p5"]
    slot["knn"][queries] = ranked["knnCancerScore"]
    slot["hit5"][queries] = ranked["hit5"]


def metric_row(p5: np.ndarray, knn: np.ndarray, hit: np.ndarray, labels: np.ndarray, mask: np.ndarray) -> dict:
    y = labels[mask]
    p = p5[mask]
    pos, neg = y == 1, y == 0
    cls = class_summary(knn, labels, mask)
    cp5 = float(np.mean(p[pos]))
    bp5 = float(np.mean(p[neg]))
    return {
        "n": int(mask.sum()),
        "nCancer": int(pos.sum()),
        "p5": float(np.mean(p)),
        "macroP5": 0.5 * (cp5 + bp5),
        "cancerP5": cp5,
        "benignP5": bp5,
        "cancerHit5": float(np.mean(hit[mask][pos])),
        "rocAuc": cls["rocAuc"],
        "prAuc": cls["prAuc"],
        "sensAt90Spec": cls.get("sensAt90Spec"),
    }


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
    g15 = np.load(CACHE / "luna25_geom16.npy")[:, :15].astype(np.float32)
    if e_fit.shape != (6163, 1024) or e_fov.shape != (6163, 1024):
        raise RuntimeError(f"unexpected feature shapes {e_fit.shape} {e_fov.shape}")
    fit_n = l2_rows(e_fit)
    fov_n = l2_rows(e_fov)
    subjects = [str(int(s)) for s in pcode]
    n = len(labels)

    arms = (
        "fit512",
        "frozen_mix",
        "linear_ce",
        "mlp_ce",
        "residual_ce",
        "residual_supcon",
        "residual_triplet",
        "residual_nca",
        "gram_visual",
        "gram_label",
        "gram_label_nca",
        "gram_full",
        "v3a_reference",
        "proxy_nca",
        "proxy_anchor",
        "multi_similarity",
        "circle",
        "arcface",
        "cosface",
        "scale_vis",
    )
    trained = {
        "linear_ce": ("linear", "ce"),
        "mlp_ce": ("mlp", "ce"),
        "residual_ce": ("residual", "ce"),
        "residual_supcon": ("residual", "supcon"),
        "residual_triplet": ("residual", "triplet"),
        "residual_nca": ("residual", "nca"),
        "gram_visual": ("residual", "gram_visual"),
        "gram_label": ("residual", "gram_label"),
        "gram_label_nca": ("residual", "gram_label_nca"),
        "gram_full": ("residual", "gram_full"),
        "proxy_nca": ("residual", "proxy_nca"),
        "proxy_anchor": ("residual", "proxy_anchor"),
        "multi_similarity": ("residual", "multi_similarity"),
        "circle": ("residual", "circle"),
        "arcface": ("residual", "arcface"),
        "cosface": ("residual", "cosface"),
    }
    protocols = ("A_all_records", "B_first_per_nodule")
    store = {
        proto: {m: {k: np.full(n, np.nan) for k in ("p5", "knn", "hit5")} for m in arms}
        for proto in protocols
    }
    extra_scores = {m: np.full(n, np.nan) for m in arms}
    train_info: dict[str, list] = {m: [] for m in list(trained) + ["v3a_reference", "scale_vis"]}
    preserve = {m: {"all": [], "cancer": [], "trainTestCancer": []} for m in arms}
    oof_z = {m: np.zeros((n, e_fit.shape[1]), dtype=np.float32) for m in arms}
    oof_z["fit512"] = fit_n
    oof_z["frozen_mix"] = l2_rows(0.75 * fit_n + 0.25 * fov_n)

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
        specs = {
            "A_all_records": (te, tr),
            "B_first_per_nodule": (te[first[te]], tr[first[tr]]),
        }

        def evaluate(name: str, z: np.ndarray, extra: np.ndarray | None) -> None:
            oof_z[name][te] = z[te]
            if extra is not None:
                extra_scores[name][te] = extra[te]
            zn = l2_rows(z)
            for proto, (queries, gallery) in specs.items():
                scores = zn[queries] @ zn[gallery].T
                ranked = rank_from_scores(
                    scores, labels[gallery], labels[queries], pcode[gallery], unique_patient=False
                )
                fill_ranked(store[proto][name], queries, ranked)
            q = te
            g = tr
            top_fit = np.argsort(-(fit_n[q] @ fit_n[g].T), axis=1, kind="stable")[:, :5]
            top_arm = np.argsort(-(zn[q] @ zn[g].T), axis=1, kind="stable")[:, :5]
            preserve[name]["all"].append(jaccard_rows(top_fit, top_arm))
            cancer_q = labels[q] == 1
            preserve[name]["cancer"].append(jaccard_rows(top_fit[cancer_q], top_arm[cancer_q]))
            preserve[name]["trainTestCancer"].append(
                centroid_cosine(z[q][cancer_q], z[tr][labels[tr] == 1])
            )

        evaluate("fit512", fit_n, None)
        evaluate("frozen_mix", oof_z["frozen_mix"], None)
        print(f"fold {fold} references ready", flush=True)

        ref_model = train_visual_only(e_fit[tr], labels[tr], cfg, e_aux_train=e_fov[tr], device="cuda:0")
        z_ref = embed_all(ref_model, e_fit, e_fov)
        evaluate("v3a_reference", z_ref, None)
        train_info["v3a_reference"].append({"failed": False, "tanhGamma": float(torch.tanh(ref_model.gamma).detach().cpu())})
        del ref_model
        torch.cuda.empty_cache()

        vis_model, sm, ss = train_scale_encoder(
            e_fit[tr], g15[tr], labels[tr], cfg=cfg, e_aux_train=e_fov[tr], device="cuda:0"
        )
        z_vis = encode_scale_aware(vis_model, e_fit, g15, sm, ss, e_aux=e_fov)
        evaluate("scale_vis", z_vis, None)
        train_info["scale_vis"].append({"failed": False})
        del vis_model
        torch.cuda.empty_cache()
        te_c = te[labels[te] == 1]
        print(
            f"fold {fold} repro cancerP5 v3a={float(np.nanmean(store['A_all_records']['v3a_reference']['p5'][te_c])):.4f} "
            f"vis={float(np.nanmean(store['A_all_records']['scale_vis']['p5'][te_c])):.4f}",
            flush=True,
        )

        for name, (kind, loss_name) in trained.items():
            trunk, extra, info = train_custom(kind, loss_name, x_fit, x_aux, y_tr, cfg, class_weights)
            train_info[name].append(info)
            if info["failed"]:
                print(f"fold {fold} {name} FAILED", flush=True)
                del trunk, extra
                torch.cuda.empty_cache()
                continue
            z = embed_all(trunk, e_fit, e_fov)
            extra_vec = supplementary_score(loss_name, trunk, extra, e_fit, e_fov)
            evaluate(name, z, extra_vec)
            del trunk, extra
            torch.cuda.empty_cache()
            print(
                f"fold {fold} {name} cancerP5={float(np.nanmean(store['A_all_records'][name]['p5'][te_c])):.4f} "
                f"loss={info['finalEpochLoss']:.4f}",
                flush=True,
            )
        del x_fit, x_aux, y_tr
        torch.cuda.empty_cache()

    summaries = {}
    small = {}
    for proto in protocols:
        summaries[proto] = {}
        for name in arms:
            mask = np.isfinite(store[proto][name]["p5"])
            if int((labels[mask] == 1).sum()) == 0:
                summaries[proto][name] = {"failed": True}
                continue
            summaries[proto][name] = metric_row(
                store[proto][name]["p5"], store[proto][name]["knn"], store[proto][name]["hit5"], labels, mask
            )
            if np.isfinite(extra_scores[name][mask]).any():
                em = mask & np.isfinite(extra_scores[name])
                cls = class_summary(extra_scores[name], labels, em)
                summaries[proto][name]["supplementaryRanking"] = {
                    "rocAuc": cls["rocAuc"],
                    "prAuc": cls["prAuc"],
                    "sensAt90Spec": cls.get("sensAt90Spec"),
                    "note": "Classifier or proxy score. Not the kNN endpoint used in the attribution tests.",
                }
        if proto == "A_all_records":
            base = summaries[proto]["fit512"]["cancerP5"]
            for name in arms:
                row = summaries[proto][name]
                if "cancerP5" in row and base:
                    row["cancerP5RelativeToFit512"] = (row["cancerP5"] - base) / base
            for name in arms:
                # Proxy diameter <= 15 mm, every finite protocol-A cancer query.
                m = (labels == 1) & (diams <= 15.0) & np.isfinite(store[proto][name]["p5"])
                small[name] = {
                    "n": int(m.sum()),
                    "cancerP5": float(np.mean(store[proto][name]["p5"][m])) if m.any() else None,
                }

    fit_p5 = float(np.nanmean(store["A_all_records"]["fit512"]["p5"]))
    published_fit = 0.8797987992860621
    published_v3a = 0.36936936936936937
    published_vis = 0.36396396396396397
    def cancer_of(name: str) -> float | None:
        row = summaries["A_all_records"].get(name) or {}
        val = row.get("cancerP5")
        return None if val is None else float(val)

    v3a_c = cancer_of("v3a_reference")
    vis_c = cancer_of("scale_vis")
    gram_c = cancer_of("gram_full")
    reproduction = {
        "fit512_p5_delta": fit_p5 - published_fit,
        "v3a_reference_cancerP5_delta": None if v3a_c is None else v3a_c - published_v3a,
        "scale_vis_cancerP5_delta": None if vis_c is None else vis_c - published_vis,
        "gram_full_minus_v3a_reference_cancerP5": None if gram_c is None or v3a_c is None else gram_c - v3a_c,
    }

    def contrast(proto: str, left: str, right: str, kind: str) -> dict:
        key = "p5" if kind == "cancerP5" else "knn"
        aa = store[proto][left][key]
        bb = store[proto][right][key]
        if not np.any(np.isfinite(aa) & np.isfinite(bb)):
            return {
                "diff": None,
                "ci95": None,
                "pValue": None,
                "nEffective": 0,
                "significantUnadjusted": False,
                "skipped": "no finite paired scores",
            }
        return paired_boot(aa, bb, labels, subjects, kind)

    family_spec = (
        ("residual_ce_minus_fit512", "residual_ce", "fit512"),
        ("residual_nca_minus_residual_ce", "residual_nca", "residual_ce"),
        ("gram_label_minus_residual_ce", "gram_label", "residual_ce"),
        ("gram_label_nca_minus_gram_label", "gram_label_nca", "gram_label"),
        ("gram_full_minus_gram_label_nca", "gram_full", "gram_label_nca"),
        ("residual_ce_minus_linear_ce", "residual_ce", "linear_ce"),
        ("residual_ce_minus_mlp_ce", "residual_ce", "mlp_ce"),
        ("gram_label_minus_gram_visual", "gram_label", "gram_visual"),
    )
    family = {}
    for cname, left, right in family_spec:
        for kind in ("cancerP5", "prAuc"):
            family[f"{cname}_{kind}"] = contrast("A_all_records", left, right, kind)
    usable = {k: v["pValue"] for k, v in family.items() if isinstance(v.get("pValue"), float)}
    adj = holm(usable) if usable else {}
    for k in family:
        family[k]["pHolm"] = adj.get(k)

    secondary = {}
    for name in list(CONTROLS) + ["frozen_mix", "gram_visual", "v3a_reference"]:
        secondary[name] = {
            "minus_fit512_cancerP5": contrast("A_all_records", name, "fit512", "cancerP5"),
            "minus_v3a_cancerP5": contrast("A_all_records", name, "v3a_reference", "cancerP5"),
            "minus_fit512_prAuc": contrast("A_all_records", name, "fit512", "prAuc"),
            "minus_v3a_prAuc": contrast("A_all_records", name, "v3a_reference", "prAuc"),
            "protocolB_minus_fit512_cancerP5": contrast("B_first_per_nodule", name, "fit512", "cancerP5"),
        }
    for cname, left, right in family_spec:
        secondary[f"protocolB_{cname}_cancerP5"] = contrast("B_first_per_nodule", left, right, "cancerP5")

    diagnostics = {}
    for name in arms:
        z = oof_z[name]
        present = np.linalg.norm(z, axis=1) > 0
        diagnostics[name] = pair_diagnostics(z[present], labels[present]) if present.any() else {"failed": True}
        diagnostics[name]["neighborhoodJaccardVsFit512"] = float(np.nanmean(preserve[name]["all"])) if preserve[name]["all"] else None
        diagnostics[name]["cancerNeighborhoodJaccardVsFit512"] = float(np.nanmean(preserve[name]["cancer"])) if preserve[name]["cancer"] else None
        diagnostics[name]["testCancerCosineToTrainCancerCentroid"] = float(np.nanmean(preserve[name]["trainTestCancer"])) if preserve[name]["trainTestCancer"] else None
        diagnostics[name]["foldsFailed"] = int(sum(bool(x.get("failed")) for x in train_info.get(name, [])))

    report = {
        "schema": "v3d-metric-learning-ablation",
        "elapsedSeconds": round(time.time() - t0, 1),
        "gpu": torch.cuda.get_device_name(0),
        "bootstrapDraws": N_BOOT,
        "question": "Which single factor produces the Cancer P@5 gain of visual metric learning over frozen Fit-512?",
        "routesKept": {
            "v3a": "v3a_reference is the untouched visual-only trainer.",
            "v2": "scale_vis is the untouched SCALE-Vis trainer, including geometry in the head and in the Gram target.",
        },
        "lossDefinitions": {
            "ce": "Unweighted cross-entropy on a linear classifier of the embedding. No class weights and no label smoothing.",
            "supcon": "Khosla SupCon at temperature 0.30. No class weights and no balanced sampling.",
            "triplet": "Batch-hard triplet, Euclidean distance on the unit sphere, margin 0.2.",
            "nca": "The v3a class-balanced soft-kNN NCA, temperature 0.15.",
            "gram_visual": "MSE to the 0.75 Fit-512 + 0.25 FOV Gram. No label term, NCA, or anchor.",
            "gram_label": "MSE to (1-eta_y) visual Gram + eta_y label kernel, eta_y=0.28. No NCA or anchor.",
            "gram_label_nca": "gram_label plus NCA weight 0.08.",
            "gram_full": "gram_label_nca plus cosine anchor weight 0.05. Same objective as v3a, reimplemented for the one-line anchor contrast.",
            "classical": "Proxy-NCA, Proxy-Anchor, Multi-Similarity, Circle, ArcFace, and CosFace use published defaults. They were not tuned.",
            "primaryRankingScore": "Top-20 similarity-weighted kNN cancer score for every arm.",
        },
        "notUsedForSelection": "No arm was chosen from the test metrics. Validation folds were excluded from training and were not used to stop or to pick a loss.",
        "reproduction": reproduction,
        "proxyDiameterLe15CancerP5": small,
        "proxyDiameterNote": "Diameter is the cached automatic estimate, capped by the 18 mm search radius.",
        "summaries": summaries,
        "holmFamilyExpected": 16,
        "holmFamilyComputed": len(usable),
        "attributionFamily": family,
        "secondary": secondary,
        "diagnostics": diagnostics,
        "trainInfo": train_info,
        "researchTargetsAreNotThresholds": {
            "cancerP5": 0.45,
            "macroP5": 0.69,
            "rocAuc": 0.86,
            "prAuc": 0.48,
            "smallNoduleCancerP5": 0.25,
        },
    }
    if abs(reproduction["fit512_p5_delta"]) > 1e-6:
        OUT.mkdir(parents=True, exist_ok=True)
        (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
        raise RuntimeError(f"Fit-512 P@5 did not reproduce: {reproduction}")
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    np.savez_compressed(
        OUT / "oof_scores.npz",
        labels=labels,
        folds=folds,
        anon_patient=pcode,
        first_nodule=first,
        proxy_diameter_mm=diams.astype(np.float32),
        **{f"A__{m}__p5": store["A_all_records"][m]["p5"] for m in arms},
        **{f"A__{m}__knn": store["A_all_records"][m]["knn"] for m in arms},
        **{f"B__{m}__p5": store["B_first_per_nodule"][m]["p5"] for m in arms},
        **{f"B__{m}__knn": store["B_first_per_nodule"][m]["knn"] for m in arms},
        **{f"extra__{m}": extra_scores[m] for m in arms},
    )
    a = summaries["A_all_records"]
    print(json.dumps({
        "elapsed": report["elapsedSeconds"],
        "reproduction": reproduction,
        "A_cancerP5": {m: a[m].get("cancerP5") for m in arms},
        "A_prAuc": {m: a[m].get("prAuc") for m in arms},
        "A_relative": {m: a[m].get("cancerP5RelativeToFit512") for m in arms},
        "family_cancerP5": {
            k: {"diff": family[k]["diff"], "ci95": family[k]["ci95"], "p": family[k]["pValue"], "pHolm": family[k]["pHolm"]}
            for k in family if k.endswith("cancerP5")
        },
    }, indent=2))


if __name__ == "__main__":
    main()
