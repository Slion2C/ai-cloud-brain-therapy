"""Module 2: Missing-Neutral Sample-Adaptive Gated Multimodal Fusion (MN-GateFusion)."""
from __future__ import annotations

from dataclasses import dataclass
import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F


@dataclass
class FusionConfig:
    num_channels: int
    query_state_dim: int = 6
    hidden_dim: int = 32
    dropout: float = 0.15
    modality_dropout_max: float = 0.75
    mandatory_channels: tuple[int, ...] = (0,)
    attr_channel_idx: int | None = None
    attr_state_idx: int | None = None
    knn_temp: float = 0.35
    auc_weight: float = 1.0
    list_weight: float = 0.5
    margin_weight: float = 0.5
    clean_pass_weight: float = 0.65
    lr: float = 2e-2
    weight_decay: float = 5e-2
    epochs: int = 120
    seed: int = 42


def masked_channel_zscore(scores: np.ndarray, avail: np.ndarray) -> np.ndarray:
    """Standardize each channel over available candidates only; unavailable entries remain 0."""
    scores = np.asarray(scores, dtype=np.float32)
    avail = np.asarray(avail, dtype=np.float32)
    out = np.zeros_like(scores, dtype=np.float32)
    for m in range(scores.shape[1]):
        mask = avail[:, m] > 0.5
        if mask.sum() >= 2:
            vals = scores[mask, m]
            std = float(vals.std())
            if std > 1e-6:
                out[mask, m] = (vals - float(vals.mean())) / std
            else:
                out[mask, m] = 0.0
        elif mask.sum() == 1:
            out[mask, m] = 0.0
    return out


class MissingNeutralGatedFusion(nn.Module):
    """Compact sample-adaptive masked attention fusion with exact Missing-Neutrality.

    Property:
      If A[..., m] == 0, then alpha[..., m] == 0 and d(fused_score) / d(S[..., m]) == 0 identically.
    """

    def __init__(self, cfg: FusionConfig):
        super().__init__()
        self.cfg = cfg
        self.base_logits = nn.Parameter(torch.zeros(cfg.num_channels))
        self.query_gate = nn.Linear(cfg.query_state_dim, cfg.num_channels)
        nn.init.zeros_(self.query_gate.weight)
        nn.init.zeros_(self.query_gate.bias)

    def forward(
        self,
        scores: torch.Tensor,
        avail: torch.Tensor,
        query_state: torch.Tensor,
    ) -> tuple[torch.Tensor, torch.Tensor]:
        if scores.ndim == 2:
            qs = query_state.unsqueeze(0) if query_state.ndim == 1 else query_state
            raw_logits = self.base_logits.unsqueeze(0) + 0.5 * torch.tanh(self.query_gate(qs))
            logits = raw_logits.expand(scores.shape[0], -1)
        elif scores.ndim == 3:
            raw_logits = self.base_logits.view(1, 1, -1) + 0.5 * torch.tanh(self.query_gate(query_state)).unsqueeze(1)
            logits = raw_logits.expand(scores.shape[0], scores.shape[1], -1)
        else:
            raise ValueError(f"Expected 2D or 3D scores tensor, got shape {tuple(scores.shape)}")
        mask = avail > 0.5
        masked_logits = logits.masked_fill(~mask, -1e9)
        alpha = torch.softmax(masked_logits, dim=-1) * mask.float()
        alpha = alpha / alpha.sum(dim=-1, keepdim=True).clamp(min=1e-8)
        safe_scores = scores * mask.float()
        fused = (alpha * safe_scores).sum(dim=-1)
        return fused, alpha


def _batched_dual_objective_loss(
    fused: torch.Tensor,
    rel: torch.Tensor,
    qw: torch.Tensor,
    cfg: FusionConfig,
    gallery_high: torch.Tensor | None = None,
    query_label: torch.Tensor | None = None,
) -> torch.Tensor:
    """Joint within-query Top-K precision (ListNet + Margin / Soft-kNN BCE) and cross-query AUC calibration."""
    pos = rel > 0.5
    neg = ~pos
    valid_q = pos.any(dim=1) & neg.any(dim=1)
    if not valid_q.any():
        return fused.new_tensor(0.0)

    logp = F.log_softmax(fused / 0.40, dim=1)
    tp_prob = rel / rel.sum(dim=1, keepdim=True).clamp(min=1.0)
    l_list = -(tp_prob * logp).sum(dim=1)

    k_pos = min(10, int(pos.sum(dim=1).min().item()))
    k_neg = min(10, int(neg.sum(dim=1).min().item()))
    if k_pos >= 1 and k_neg >= 1:
        tp = torch.topk(fused.masked_fill(~pos, -1e9), k=k_pos, dim=1).values
        hn = torch.topk(fused.masked_fill(~neg, -1e9), k=k_neg, dim=1).values
        l_marg = F.relu(0.20 - (tp.unsqueeze(2) - hn.unsqueeze(1))).mean(dim=(1, 2))
    else:
        l_marg = fused.new_zeros(fused.shape[0])

    per_q = cfg.list_weight * l_list + cfg.margin_weight * l_marg

    if gallery_high is not None and query_label is not None:
        w_knn = torch.softmax(fused / cfg.knn_temp, dim=1)
        p_high = (w_knn * gallery_high).sum(dim=1).clamp(1e-5, 1.0 - 1e-5)
        l_bce = F.binary_cross_entropy(p_high, query_label.float(), reduction="none")
        per_q = per_q + l_bce
        total = (per_q[valid_q] * qw[valid_q]).sum() / qw[valid_q].sum().clamp(min=1e-6)
        pos_p = p_high[query_label == 1]
        neg_p = p_high[query_label == 0]
        if pos_p.numel() > 0 and neg_p.numel() > 0 and cfg.auc_weight > 0.0:
            l_auc = F.softplus(-10.0 * (pos_p[:, None] - neg_p[None, :])).mean()
            total = total + cfg.auc_weight * l_auc
        return total

    # Fallback when binary query_label / gallery_high is not supplied: within-query Soft-kNN NCA
    l_scaled = fused / cfg.knn_temp
    l_nca = -(torch.logsumexp(l_scaled.masked_fill(~pos, -1e9), dim=1) - torch.logsumexp(l_scaled, dim=1))
    per_q = per_q + l_nca
    return (per_q[valid_q] * qw[valid_q]).sum() / qw[valid_q].sum().clamp(min=1e-6)


def train_mn_fusion(
    query_items: list[dict],
    cfg: FusionConfig,
    device: str | None = None,
) -> tuple[MissingNeutralGatedFusion, np.ndarray, np.ndarray]:
    """Train MissingNeutralGatedFusion with vectorized GPU Dual-Pass Modality Dropout & AUC Calibration."""
    torch.manual_seed(cfg.seed)
    np.random.seed(cfg.seed)
    dev = torch.device(device or ("cuda" if torch.cuda.is_available() else "cpu"))

    states = np.stack([it["query_state"] for it in query_items], axis=0).astype(np.float32)
    st_mean = states.mean(axis=0)
    st_std = states.std(axis=0)
    st_std[st_std < 1e-6] = 1.0

    # Check if all queries share identical gallery size (standard fixed-gallery batching)
    gal_sizes = {it["scores"].shape[0] for it in query_items}
    use_batched = len(gal_sizes) == 1

    model = MissingNeutralGatedFusion(cfg).to(dev)
    opt = torch.optim.AdamW(model.parameters(), lr=cfg.lr, weight_decay=cfg.weight_decay)
    sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=cfg.epochs)
    mandatory = set(cfg.mandatory_channels)
    optional = [m for m in range(cfg.num_channels) if m not in mandatory]

    has_binary = all("gallery_high" in it and "query_label" in it for it in query_items)
    attr_col = cfg.attr_channel_idx if cfg.attr_channel_idx is not None else (cfg.num_channels - 1)
    qs_attr_col = cfg.attr_state_idx if cfg.attr_state_idx is not None else (cfg.query_state_dim - 1)

    if use_batched:
        sc_b = torch.from_numpy(np.stack([it["scores"] for it in query_items], axis=0).astype(np.float32)).to(dev)
        av_b = torch.from_numpy(np.stack([it["avail"] for it in query_items], axis=0).astype(np.float32)).to(dev)
        qs_b = torch.from_numpy(((states - st_mean) / st_std).astype(np.float32)).to(dev)
        rel_b = torch.from_numpy(np.stack([it["relevance"] for it in query_items], axis=0).astype(np.float32)).to(dev)
        qw_b = torch.tensor([float(it.get("query_weight", 1.0)) for it in query_items], dtype=torch.float32, device=dev)
        gh_b = (
            torch.from_numpy(np.stack([it["gallery_high"] for it in query_items], axis=0).astype(np.float32)).to(dev)
            if has_binary
            else None
        )
        qy_b = (
            torch.tensor([int(it["query_label"]) for it in query_items], dtype=torch.long, device=dev)
            if has_binary
            else None
        )
        zero_attr_qs = torch.tensor(float((0.0 - st_mean[qs_attr_col]) / st_std[qs_attr_col]), dtype=torch.float32, device=dev)
        q_cnt = sc_b.shape[0]

        model.train()
        for _ in range(cfg.epochs):
            fused_clean, _ = model(sc_b, av_b, qs_b)
            loss_clean = _batched_dual_objective_loss(fused_clean, rel_b, qw_b, cfg, gh_b, qy_b)

            if optional and cfg.modality_dropout_max > 0.0:
                av_drop = av_b.clone()
                qs_drop = qs_b.clone()
                p_drop = torch.rand((q_cnt, 1), device=dev) * cfg.modality_dropout_max
                for m in optional:
                    drop_m = (torch.rand((q_cnt, 1), device=dev) < p_drop).float()
                    av_drop[:, :, m] = av_drop[:, :, m] * (1.0 - drop_m)
                    if m == attr_col:
                        qs_drop[:, qs_attr_col] = torch.where(drop_m[:, 0] > 0.5, zero_attr_qs, qs_drop[:, qs_attr_col])
                fused_drop, _ = model(sc_b, av_drop, qs_drop)
                loss_drop = _batched_dual_objective_loss(fused_drop, rel_b, qw_b, cfg, gh_b, qy_b)
                loss = cfg.clean_pass_weight * loss_clean + (1.0 - cfg.clean_pass_weight) * loss_drop
            else:
                loss = loss_clean

            opt.zero_grad()
            loss.backward()
            torch.nn.utils.clip_grad_norm_(model.parameters(), 2.0)
            opt.step()
            sched.step()
    else:
        # Variable gallery size fallback
        prepared = []
        q_weights_raw = []
        for it in query_items:
            qs = ((it["query_state"] - st_mean) / st_std).astype(np.float32)
            q_weights_raw.append(float(it.get("query_weight", 1.0)))
            prepared.append(
                (
                    torch.from_numpy(np.asarray(it["scores"], dtype=np.float32)).to(dev),
                    torch.from_numpy(np.asarray(it["avail"], dtype=np.float32)).to(dev),
                    torch.from_numpy(qs).to(dev),
                    torch.from_numpy(np.asarray(it["relevance"], dtype=np.float32)).to(dev),
                )
            )
        rng = np.random.default_rng(cfg.seed)
        model.train()
        for _ in range(cfg.epochs):
            opt.zero_grad()
            total_loss = torch.tensor(0.0, device=dev)
            total_w = 0.0
            for idx in rng.permutation(len(prepared)):
                sc, av, qs, rel = prepared[int(idx)]
                qw = q_weights_raw[int(idx)]
                av_drop = av.clone()
                if optional and cfg.modality_dropout_max > 0:
                    p_d = float(rng.uniform(0.0, cfg.modality_dropout_max))
                    for m in optional:
                        if rng.random() < p_d:
                            av_drop[:, m] = 0.0
                fused, _ = model(sc, av_drop, qs)
                loss = _batched_dual_objective_loss(fused.unsqueeze(0), rel.unsqueeze(0), torch.tensor([1.0], device=dev), cfg)
                if torch.isfinite(loss):
                    total_loss = total_loss + qw * loss
                    total_w += qw
            if total_w > 0:
                (total_loss / total_w).backward()
                torch.nn.utils.clip_grad_norm_(model.parameters(), 2.0)
                opt.step()
            sched.step()

    model.eval()
    return model, st_mean.astype(np.float32), st_std.astype(np.float32)


@torch.no_grad()
def predict_mn_fusion(
    model: MissingNeutralGatedFusion,
    scores: np.ndarray,
    avail: np.ndarray,
    query_state: np.ndarray,
    st_mean: np.ndarray,
    st_std: np.ndarray,
) -> tuple[np.ndarray, np.ndarray]:
    dev = next(model.parameters()).device
    model.eval()
    qs = ((np.asarray(query_state, dtype=np.float32) - st_mean) / st_std).astype(np.float32)
    sc_t = torch.from_numpy(np.asarray(scores, dtype=np.float32)).to(dev)
    av_t = torch.from_numpy(np.asarray(avail, dtype=np.float32)).to(dev)
    qs_t = torch.from_numpy(qs).to(dev)
    fused, alpha = model(sc_t, av_t, qs_t)
    return fused.detach().cpu().numpy(), alpha.detach().cpu().numpy()
