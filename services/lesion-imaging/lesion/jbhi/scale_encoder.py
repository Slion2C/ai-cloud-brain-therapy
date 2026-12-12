"""Module 1: Scale-Aware Spectral-Preserving Visual-Physical Projection (SCALE-Vis).

Replaces neural-collapsing SupCon with Spectral-Preserving Gram-Target Metric Distillation
combined with class-balanced Soft-kNN Neighborhood Components Analysis (NCA) and
cosine-anchor regularization, preserving continuous foundation manifold ordering (RiskAUC)
while injecting 3D physical scale and clinical risk separability (P@5 / MAP@20).
"""
from __future__ import annotations

from dataclasses import dataclass
import math
import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F


@dataclass
class ScaleEncoderConfig:
    visual_dim: int = 1024
    geom_dim: int = 10
    aux_visual_dim: int = 0
    hidden_dim: int = 256
    dropout: float = 0.35
    use_film: bool = False
    loss_mode: str = "gram_nca"  # "gram_nca" (collapse-free default) or "supcon" (ablation)
    eta_y: float = 0.28
    eta_g: float = 0.18
    nca_weight: float = 0.08
    nca_temperature: float = 0.15
    temperature: float = 0.30
    anchor_weight: float = 0.05
    variance_weight: float = 0.05
    lr: float = 1.5e-3
    weight_decay: float = 3e-2
    epochs: int = 45
    batch_size: int = 128
    seed: int = 42


class ScaleAwareProjectionHead(nn.Module):
    """Gated residual visual-physical projection injecting 3D scale/CT physics into frozen embeddings."""

    def __init__(self, cfg: ScaleEncoderConfig):
        super().__init__()
        self.cfg = cfg
        self.use_film = bool(cfg.use_film)
        in_dim = cfg.visual_dim + cfg.aux_visual_dim + 64
        self.geom_encoder = nn.Sequential(
            nn.Linear(cfg.geom_dim, 64),
            nn.LayerNorm(64),
            nn.GELU(),
            nn.Dropout(cfg.dropout),
            nn.Linear(64, 64),
            nn.LayerNorm(64),
            nn.GELU(),
        )
        if self.use_film:
            self.film = nn.Linear(64, cfg.visual_dim * 2)
            nn.init.zeros_(self.film.weight)
            nn.init.zeros_(self.film.bias)
        else:
            self.film = None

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

    def forward(
        self,
        e_fit: torch.Tensor,
        geom: torch.Tensor,
        e_aux: torch.Tensor | None = None,
    ) -> torch.Tensor:
        e_base = F.normalize(e_fit, dim=-1)
        g_emb = self.geom_encoder(geom)
        if self.use_film and self.film is not None:
            film_scale, film_shift = self.film(g_emb).chunk(2, dim=-1)
            vis_in = e_base * (1.0 + 0.15 * torch.tanh(film_scale)) + 0.05 * torch.tanh(film_shift)
        else:
            vis_in = e_base
        parts = [vis_in, g_emb]
        if e_aux is not None and self.cfg.aux_visual_dim > 0:
            parts.insert(1, F.normalize(e_aux, dim=-1))
        delta = self.residual_mlp(torch.cat(parts, dim=-1))
        out = e_base + torch.tanh(self.gamma) * delta
        return F.normalize(out, dim=-1)


def _supcon_loss(
    z: torch.Tensor,
    labels: torch.Tensor,
    temperature: float,
    class_weights: torch.Tensor | None = None,
) -> torch.Tensor:
    """Class-balanced multi-positive supervised contrastive loss (kept for ablation)."""
    sim = (z @ z.T) / temperature
    n = z.shape[0]
    eye = torch.eye(n, dtype=torch.bool, device=z.device)
    sim = sim.masked_fill(eye, -1e9)
    pos_mask = (labels[:, None] == labels[None, :]) & (~eye)
    valid = pos_mask.any(dim=1)
    if not valid.any():
        return z.new_tensor(0.0)
    log_prob = sim - torch.logsumexp(sim, dim=1, keepdim=True)
    mean_log_pos = (log_prob * pos_mask.float()).sum(dim=1) / pos_mask.float().sum(dim=1).clamp(min=1.0)
    per_sample = -mean_log_pos[valid]
    if class_weights is not None:
        w = class_weights[labels[valid]]
        return (per_sample * w).sum() / w.sum().clamp(min=1e-6)
    return per_sample.mean()


def _soft_knn_nca_loss(
    sim: torch.Tensor,
    labels: torch.Tensor,
    temperature: float,
    class_weights: torch.Tensor | None = None,
) -> torch.Tensor:
    """Polymorphism-preserving Soft-kNN Neighborhood Components Analysis (NCA) loss."""
    n = sim.shape[0]
    eye = torch.eye(n, dtype=torch.bool, device=sim.device)
    pos_mask = (labels[:, None] == labels[None, :]) & (~eye)
    valid = pos_mask.any(dim=1)
    if not valid.any():
        return sim.new_tensor(0.0)
    logits = (sim / temperature).masked_fill(eye, -1e9)
    log_denom = torch.logsumexp(logits, dim=1)
    log_num = torch.logsumexp(logits.masked_fill(~pos_mask, -1e9), dim=1)
    per_sample = -(log_num[valid] - log_denom[valid])
    if class_weights is not None:
        w = class_weights[labels[valid]]
        return (per_sample * w).sum() / w.sum().clamp(min=1e-6)
    return per_sample.mean()


def _variance_loss(z: torch.Tensor, target_std: float = 0.025) -> torch.Tensor:
    """Prevent dimensional collapse across the embedding hypersphere."""
    std = torch.sqrt(z.var(dim=0, unbiased=False) + 1e-6)
    return F.relu(target_std - std).mean()


def train_scale_encoder(
    e_fit_train: np.ndarray,
    geom_train: np.ndarray,
    labels_train: np.ndarray,
    cfg: ScaleEncoderConfig | None = None,
    e_aux_train: np.ndarray | None = None,
    device: str | None = None,
) -> tuple[ScaleAwareProjectionHead, np.ndarray, np.ndarray]:
    """Train ScaleAwareProjectionHead on patient-disjoint training fold; returns (model, geom_mean, geom_std)."""
    cfg = cfg or ScaleEncoderConfig(
        visual_dim=e_fit_train.shape[1],
        geom_dim=geom_train.shape[1],
        aux_visual_dim=0 if e_aux_train is None else e_aux_train.shape[1],
    )
    torch.manual_seed(cfg.seed)
    np.random.seed(cfg.seed)
    dev = torch.device(device or ("cuda" if torch.cuda.is_available() else "cpu"))

    geom_mean = geom_train.mean(axis=0).astype(np.float32)
    geom_std = geom_train.std(axis=0).astype(np.float32)
    geom_std[geom_std < 1e-6] = 1.0
    g_norm = ((geom_train - geom_mean) / geom_std).astype(np.float32)

    x_fit = torch.from_numpy(np.asarray(e_fit_train, dtype=np.float32)).to(dev)
    x_geom = torch.from_numpy(g_norm).to(dev)
    x_aux = (
        torch.from_numpy(np.asarray(e_aux_train, dtype=np.float32)).to(dev)
        if e_aux_train is not None
        else None
    )
    y = torch.from_numpy(np.asarray(labels_train, dtype=np.int64)).to(dev)
    num_classes = int(y.max().item()) + 1
    counts = torch.bincount(y, minlength=num_classes).float().clamp(min=1.0)
    class_weights = (counts.sum() / (num_classes * counts)).to(dev)

    model = ScaleAwareProjectionHead(cfg).to(dev)
    n = x_fit.shape[0]
    bs = min(cfg.batch_size, n)

    if cfg.loss_mode == "supcon":
        aux_head = nn.Linear(cfg.visual_dim, num_classes).to(dev)
        params = list(model.parameters()) + list(aux_head.parameters())
        opt = torch.optim.AdamW(params, lr=cfg.lr, weight_decay=cfg.weight_decay)
        sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=cfg.epochs)
        cls_indices = [torch.where(y == c)[0] for c in range(num_classes)]
        max_cls = max(int(ci.numel()) for ci in cls_indices)
        model.train()
        aux_head.train()
        for _ in range(cfg.epochs):
            balanced_parts = [
                ci[torch.randint(0, ci.numel(), (max_cls,), device=dev)]
                for ci in cls_indices
                if ci.numel() > 0
            ]
            epoch_idx = torch.cat(balanced_parts, dim=0)
            epoch_idx = epoch_idx[torch.randperm(epoch_idx.numel(), device=dev)]
            for start in range(0, epoch_idx.numel(), bs):
                idx = epoch_idx[start : start + bs]
                if idx.numel() < 4:
                    continue
                ef = x_fit[idx]
                gg = x_geom[idx]
                ea = x_aux[idx] if x_aux is not None else None
                yb = y[idx]
                z = model(ef, gg, ea)
                loss_con = _supcon_loss(z, yb, cfg.temperature, class_weights=class_weights)
                loss_ce = F.cross_entropy(aux_head(z) / cfg.temperature, yb, weight=class_weights, label_smoothing=0.12)
                loss_anchor = (1.0 - (z * F.normalize(ef, dim=-1)).sum(dim=-1)).mean()
                loss_var = _variance_loss(z)
                loss = loss_con + 0.25 * loss_ce + cfg.anchor_weight * loss_anchor + cfg.variance_weight * loss_var
                opt.zero_grad()
                loss.backward()
                torch.nn.utils.clip_grad_norm_(params, 2.0)
                opt.step()
            sched.step()
    else:
        # Spectral-Preserving Gram-Target Metric Distillation + Soft-kNN NCA (collapse-free default)
        opt = torch.optim.AdamW(model.parameters(), lr=cfg.lr, weight_decay=cfg.weight_decay)
        sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=cfg.epochs)
        g_scale = math.sqrt(max(1, x_geom.shape[1]))
        model.train()
        for _ in range(cfg.epochs):
            perm = torch.randperm(n, device=dev)
            for start in range(0, n, bs):
                idx = perm[start : start + bs]
                if idx.numel() < 8:
                    continue
                ef = x_fit[idx]
                gg = x_geom[idx]
                ea = x_aux[idx] if x_aux is not None else None
                yb = y[idx]
                z = model(ef, gg, ea)
                eb = F.normalize(ef, dim=-1)

                s_vis = eb @ eb.T
                if ea is not None:
                    ea_n = F.normalize(ea, dim=-1)
                    s_vis = 0.75 * s_vis + 0.25 * (ea_n @ ea_n.T)
                dist_g = torch.cdist(gg, gg, p=2) / g_scale
                s_phys = torch.exp(-0.5 * dist_g)
                same = (yb[:, None] == yb[None, :]).float()
                s_y = same * 1.0 + (1.0 - same) * (-0.2)
                vis_w = max(0.0, 1.0 - cfg.eta_y - cfg.eta_g)
                target_gram = vis_w * s_vis + cfg.eta_g * s_phys + cfg.eta_y * s_y

                sim_z = z @ z.T
                eye = torch.eye(z.shape[0], dtype=torch.bool, device=dev)
                loss_gram = F.mse_loss(sim_z[~eye], target_gram[~eye])
                loss_anchor = (1.0 - (z * eb).sum(dim=-1)).mean()
                loss = loss_gram + cfg.anchor_weight * loss_anchor
                if cfg.nca_weight > 0.0:
                    loss_nca = _soft_knn_nca_loss(sim_z, yb, cfg.nca_temperature, class_weights=class_weights)
                    loss = loss + cfg.nca_weight * loss_nca
                opt.zero_grad()
                loss.backward()
                torch.nn.utils.clip_grad_norm_(model.parameters(), 2.0)
                opt.step()
            sched.step()

    model.eval()
    return model, geom_mean, geom_std


@torch.no_grad()
def encode_scale_aware(
    model: ScaleAwareProjectionHead,
    e_fit: np.ndarray,
    geom: np.ndarray,
    geom_mean: np.ndarray,
    geom_std: np.ndarray,
    e_aux: np.ndarray | None = None,
    device: str | None = None,
) -> np.ndarray:
    dev = next(model.parameters()).device if device is None else torch.device(device)
    model.eval()
    g_norm = ((geom - geom_mean) / geom_std).astype(np.float32)
    x_fit = torch.from_numpy(np.asarray(e_fit, dtype=np.float32)).to(dev)
    x_geom = torch.from_numpy(g_norm).to(dev)
    x_aux = (
        torch.from_numpy(np.asarray(e_aux, dtype=np.float32)).to(dev)
        if e_aux is not None
        else None
    )
    out = model(x_fit, x_geom, x_aux)
    return out.detach().cpu().numpy().astype(np.float32)
