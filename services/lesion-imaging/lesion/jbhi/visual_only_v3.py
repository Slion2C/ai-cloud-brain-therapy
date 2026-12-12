"""Geometry-free visual projection for the v3 ablations.

v3a removes geometry from the v2 SCALE-Vis head and from the physical Gram term.
v3b can additionally drop same-nodule pairs from the Gram loss and from soft-kNN NCA.
Those pairs are neither positives nor negatives. The v2 scale_encoder.py file is untouched.
"""
from __future__ import annotations

import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F

from lesion.jbhi.scale_encoder import ScaleEncoderConfig, _soft_knn_nca_loss


class VisualOnlyProjection(nn.Module):
    def __init__(self, cfg: ScaleEncoderConfig):
        super().__init__()
        self.cfg = cfg
        in_dim = cfg.visual_dim + cfg.aux_visual_dim
        self.residual_mlp = nn.Sequential(
            nn.Dropout(cfg.dropout),
            nn.Linear(in_dim, cfg.hidden_dim),
            nn.LayerNorm(cfg.hidden_dim),
            nn.GELU(),
            nn.Dropout(cfg.dropout),
            nn.Linear(cfg.hidden_dim, cfg.visual_dim),
        )
        nn.init.zeros_(self.residual_mlp[-1].weight)
        nn.init.zeros_(self.residual_mlp[-1].bias)
        self.gamma = nn.Parameter(torch.tensor(0.30))

    def forward(self, e_fit: torch.Tensor, e_aux: torch.Tensor | None = None) -> torch.Tensor:
        e_base = F.normalize(e_fit, dim=-1)
        parts = [e_base]
        if e_aux is not None and self.cfg.aux_visual_dim > 0:
            parts.append(F.normalize(e_aux, dim=-1))
        delta = self.residual_mlp(torch.cat(parts, dim=-1))
        return F.normalize(e_base + torch.tanh(self.gamma) * delta, dim=-1)


def _nca_excluding_pairs(
    sim: torch.Tensor,
    labels: torch.Tensor,
    blocked: torch.Tensor,
    temperature: float,
    class_weights: torch.Tensor | None = None,
) -> torch.Tensor:
    """Soft-kNN NCA. `blocked` pairs are removed from the numerator and the denominator."""
    pos_mask = (labels[:, None] == labels[None, :]) & (~blocked)
    valid = pos_mask.any(dim=1)
    if not valid.any():
        return sim.new_tensor(0.0)
    logits = (sim / temperature).masked_fill(blocked, -1e9)
    log_denom = torch.logsumexp(logits, dim=1)
    log_num = torch.logsumexp(logits.masked_fill(~pos_mask, -1e9), dim=1)
    per_sample = -(log_num[valid] - log_denom[valid])
    if class_weights is not None:
        w = class_weights[labels[valid]]
        return (per_sample * w).sum() / w.sum().clamp(min=1e-6)
    return per_sample.mean()


def train_visual_only(
    e_fit_train: np.ndarray,
    labels_train: np.ndarray,
    cfg: ScaleEncoderConfig,
    e_aux_train: np.ndarray | None = None,
    device: str = "cuda:0",
    nodule_ids: np.ndarray | None = None,
    pair_stats: dict | None = None,
) -> VisualOnlyProjection:
    """Train the geometry-free head.

    `nodule_ids` uses integer codes aligned with the training rows. Same-nodule
    off-diagonal pairs are then omitted from the Gram MSE and from NCA. Leaving
    it as None preserves the v3a objective.
    """
    torch.manual_seed(cfg.seed)
    np.random.seed(cfg.seed)
    dev = torch.device(device)
    x_fit = torch.from_numpy(np.asarray(e_fit_train, dtype=np.float32)).to(dev)
    x_aux = (
        torch.from_numpy(np.asarray(e_aux_train, dtype=np.float32)).to(dev)
        if e_aux_train is not None
        else None
    )
    y = torch.from_numpy(np.asarray(labels_train, dtype=np.int64)).to(dev)
    nod = (
        torch.from_numpy(np.asarray(nodule_ids, dtype=np.int64)).to(dev)
        if nodule_ids is not None
        else None
    )
    counts = torch.bincount(y, minlength=int(y.max().item()) + 1).float().clamp(min=1.0)
    class_weights = (counts.sum() / (counts.numel() * counts)).to(dev)
    model = VisualOnlyProjection(cfg).to(dev)
    opt = torch.optim.AdamW(model.parameters(), lr=cfg.lr, weight_decay=cfg.weight_decay)
    sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=cfg.epochs)
    n = x_fit.shape[0]
    bs = min(cfg.batch_size, n)
    excluded_pairs = 0
    off_pairs = 0
    steps = 0
    model.train()
    for _ in range(cfg.epochs):
        perm = torch.randperm(n, device=dev)
        for start in range(0, n, bs):
            idx = perm[start : start + bs]
            if idx.numel() < 8:
                continue
            ef = x_fit[idx]
            ea = x_aux[idx] if x_aux is not None else None
            yb = y[idx]
            z = model(ef, ea)
            eb = F.normalize(ef, dim=-1)
            s_vis = eb @ eb.T
            if ea is not None:
                s_vis = 0.75 * s_vis + 0.25 * (F.normalize(ea, dim=-1) @ F.normalize(ea, dim=-1).T)
            same = (yb[:, None] == yb[None, :]).float()
            s_y = same * 1.0 + (1.0 - same) * (-0.2)
            vis_w = max(0.0, 1.0 - cfg.eta_y)
            target = vis_w * s_vis + cfg.eta_y * s_y
            sim_z = z @ z.T
            eye = torch.eye(z.shape[0], dtype=torch.bool, device=dev)
            if nod is None:
                blocked = eye
            else:
                nb = nod[idx]
                blocked = eye | ((nb[:, None] == nb[None, :]) & (~eye))
            keep = ~blocked
            loss = F.mse_loss(sim_z[keep], target[keep])
            loss = loss + cfg.anchor_weight * (1.0 - (z * eb).sum(dim=-1)).mean()
            if cfg.nca_weight > 0.0:
                if nod is None:
                    loss = loss + cfg.nca_weight * _soft_knn_nca_loss(
                        sim_z, yb, cfg.nca_temperature, class_weights=class_weights
                    )
                else:
                    loss = loss + cfg.nca_weight * _nca_excluding_pairs(
                        sim_z, yb, blocked, cfg.nca_temperature, class_weights=class_weights
                    )
            opt.zero_grad()
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 2.0)
            opt.step()
            excluded_pairs += int((blocked & ~eye).sum().item())
            off_pairs += int((~eye).sum().item())
            steps += 1
        sched.step()
    if pair_stats is not None:
        pair_stats["steps"] = steps
        pair_stats["excludedDirectedPairs"] = excluded_pairs
        pair_stats["offDiagonalDirectedPairs"] = off_pairs
        pair_stats["excludedFraction"] = float(excluded_pairs / max(off_pairs, 1))
    model.eval()
    return model


@torch.no_grad()
def encode_visual_only(
    model: VisualOnlyProjection,
    e_fit: np.ndarray,
    e_aux: np.ndarray | None = None,
) -> np.ndarray:
    dev = next(model.parameters()).device
    model.eval()
    x_fit = torch.from_numpy(np.asarray(e_fit, dtype=np.float32)).to(dev)
    x_aux = (
        torch.from_numpy(np.asarray(e_aux, dtype=np.float32)).to(dev)
        if e_aux is not None
        else None
    )
    return model(x_fit, x_aux).detach().cpu().numpy().astype(np.float32)
