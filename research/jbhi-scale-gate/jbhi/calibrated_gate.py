"""Module 3: Calibrated Uncertainty & Distribution-Free Selective Risk Control Evidence Gate."""
from __future__ import annotations

import math
from typing import Sequence

import numpy as np
from scipy.optimize import minimize
from scipy.stats import beta as beta_dist

UNCERTAINTY_FEATURE_NAMES = (
    "channel_rbo_disagreement",
    "neg_top1_top2_margin",
    "neg_top1_top5_margin",
    "neighbor_dispersion",
    "ood_nearest_distance",
    "missing_channel_fraction",
)


def rank_biased_overlap(list_a: Sequence[str], list_b: Sequence[str], p: float = 0.8, k: int = 10) -> float:
    """Compute top-weighted Rank-Biased Overlap (RBO) in [0, 1] between two ranked ID lists."""
    a = list(list_a[:k])
    b = list(list_b[:k])
    depth = min(len(a), len(b))
    if depth == 0:
        return 0.0
    seen_a, seen_b = set(), set()
    summ = 0.0
    weight_sum = 0.0
    for d in range(1, depth + 1):
        seen_a.add(a[d - 1])
        seen_b.add(b[d - 1])
        overlap = len(seen_a.intersection(seen_b)) / d
        w = p ** (d - 1)
        summ += w * overlap
        weight_sum += w
    return float(summ / max(weight_sum, 1e-8))


def extract_uncertainty_features(
    fused_scores: np.ndarray,
    channel_rankings: dict[str, Sequence[str]],
    top_neighbor_embeddings: np.ndarray,
    top_visual_similarity: float,
    active_channel_count: int,
    total_channel_count: int,
    reference_channel: str = "visual",
) -> np.ndarray:
    """Extract 6-D interpretable query uncertainty vector (higher values indicate higher risk)."""
    order = np.argsort(-fused_scores, kind="stable")
    s1 = float(fused_scores[order[0]]) if len(order) > 0 else 0.0
    s2 = float(fused_scores[order[1]]) if len(order) > 1 else s1
    s5 = float(fused_scores[order[min(4, len(order) - 1)]]) if len(order) > 0 else s1
    scale = max(abs(s1), 1.0)
    margin_12 = (s1 - s2) / scale
    margin_15 = (s1 - s5) / scale

    ref = channel_rankings.get(reference_channel) or []
    other_rbos = [
        rank_biased_overlap(ref, rows, p=0.8, k=10)
        for name, rows in channel_rankings.items()
        if name != reference_channel and rows
    ]
    rbo_disagreement = 1.0 - float(np.mean(other_rbos)) if other_rbos else 0.5

    emb = np.asarray(top_neighbor_embeddings, dtype=np.float32)
    if emb.ndim == 2 and emb.shape[0] >= 2:
        norms = np.linalg.norm(emb, axis=1, keepdims=True)
        emb = emb / np.maximum(norms, 1e-8)
        gram = emb @ emb.T
        iu = np.triu_indices(emb.shape[0], k=1)
        dispersion = float(1.0 - np.mean(gram[iu]))
    else:
        dispersion = 0.5

    ood_dist = float(np.clip(1.0 - float(top_visual_similarity), 0.0, 2.0))
    missing_frac = float(1.0 - active_channel_count / max(total_channel_count, 1))

    return np.asarray(
        [
            rbo_disagreement,
            -margin_12,
            -margin_15,
            dispersion,
            ood_dist,
            missing_frac,
        ],
        dtype=np.float32,
    )


def _clopper_pearson_upper(k_errors: int, n_accepted: int, delta: float = 0.1) -> float:
    """Exact finite-sample upper confidence bound on Bernoulli error rate at confidence 1-delta."""
    if n_accepted <= 0:
        return 1.0
    if k_errors >= n_accepted:
        return 1.0
    return float(beta_dist.ppf(1.0 - delta, k_errors + 1, n_accepted - k_errors))


class CalibratedEvidenceGate:
    """Calibrated logistic risk estimator + distribution-free selective risk control."""

    def __init__(self, l2_reg: float = 1.0):
        self.l2_reg = l2_reg
        self.mean: np.ndarray | None = None
        self.std: np.ndarray | None = None
        self.weights: np.ndarray | None = None
        self.bias: float = 0.0
        self.temperature: float = 1.0

    def fit(self, u_cal: np.ndarray, errors_cal: np.ndarray) -> "CalibratedEvidenceGate":
        """Fit risk model on patient-disjoint calibration split (errors_cal in [0, 1])."""
        u = np.asarray(u_cal, dtype=np.float64)
        y = np.asarray(errors_cal, dtype=np.float64)
        self.mean = u.mean(axis=0)
        self.std = u.std(axis=0)
        self.std[self.std < 1e-6] = 1.0
        x = (u - self.mean) / self.std

        def loss_and_grad(params):
            w = params[:-1]
            b = params[-1]
            logits = np.clip(x @ w + b, -30.0, 30.0)
            p = 1.0 / (1.0 + np.exp(-logits))
            eps = 1e-7
            bce = -np.mean(y * np.log(p + eps) + (1.0 - y) * np.log(1.0 - p + eps))
            reg = 0.5 * self.l2_reg * np.sum(w * w) / len(y)
            diff = (p - y) / len(y)
            gw = x.T @ diff + (self.l2_reg / len(y)) * w
            gb = float(np.sum(diff))
            return float(bce + reg), np.append(gw, gb)

        init = np.zeros(x.shape[1] + 1, dtype=np.float64)
        init[-1] = math.log(max(float(y.mean()), 1e-3) / max(1.0 - float(y.mean()), 1e-3))
        res = minimize(loss_and_grad, init, jac=True, method="L-BFGS-B")
        self.weights = res.x[:-1]
        self.bias = float(res.x[-1])
        self.temperature = 1.0
        return self

    def predict_risk(self, u: np.ndarray) -> np.ndarray:
        if self.weights is None or self.mean is None or self.std is None:
            raise RuntimeError("CalibratedEvidenceGate must be fitted first")
        x = (np.asarray(u, dtype=np.float64) - self.mean) / self.std
        logits = np.clip((x @ self.weights + self.bias) / max(self.temperature, 1e-4), -30.0, 30.0)
        return (1.0 / (1.0 + np.exp(-logits))).astype(np.float64)

    def calibrate_threshold(
        self,
        u_cal: np.ndarray,
        binary_errors_cal: np.ndarray,
        alpha: float = 0.15,
        delta: float = 0.10,
        min_coverage: float = 0.20,
    ) -> dict:
        """Select largest threshold tau such that empirical/UCB selective risk <= alpha."""
        risks = self.predict_risk(u_cal)
        errs = np.asarray(binary_errors_cal, dtype=np.float64)
        n = len(risks)
        order = np.argsort(risks, kind="stable")
        sorted_r = risks[order]
        sorted_e = errs[order]
        best_tau_ucb = None
        best_cov_ucb = 0.0
        best_tau_emp = float(sorted_r[max(0, int(min_coverage * n) - 1)])
        best_cov_emp = min_coverage

        for k in range(max(1, int(min_coverage * n)), n + 1):
            k_err = int(round(float(sorted_e[:k].sum())))
            emp_risk = k_err / k
            ucb_risk = _clopper_pearson_upper(k_err, k, delta=delta)
            if emp_risk <= alpha:
                best_tau_emp = float(sorted_r[k - 1])
                best_cov_emp = k / n
            if ucb_risk <= alpha:
                best_tau_ucb = float(sorted_r[k - 1])
                best_cov_ucb = k / n

        return {
            "alpha": alpha,
            "delta": delta,
            "tauEmpirical": best_tau_emp,
            "calCoverageEmpirical": best_cov_emp,
            "tauUCB": best_tau_ucb,
            "calCoverageUCB": best_cov_ucb,
        }

    def explain(self, u_single: np.ndarray, tau: float) -> dict:
        risk = float(self.predict_risk(u_single.reshape(1, -1))[0])
        x = (np.asarray(u_single, dtype=np.float64) - self.mean) / self.std
        contribs = {
            name: round(float(val), 4)
            for name, val in zip(UNCERTAINTY_FEATURE_NAMES, x * self.weights)
        }
        top_reason = max(contribs.items(), key=lambda kv: kv[1])[0]
        decision = "REVIEW_REQUIRED" if risk > tau else "MATCHED"
        return {
            "decision": decision,
            "predictedRisk": round(risk, 6),
            "threshold": round(float(tau), 6),
            "primaryRiskDriver": top_reason,
            "featureContributions": contribs,
        }


def evaluate_selective_prediction(
    predicted_risks: np.ndarray,
    errors: np.ndarray,
    n_bins: int = 10,
) -> dict:
    """Compute AURC, E-AURC, ECE, and selective accuracy/risk at fixed coverages."""
    r = np.asarray(predicted_risks, dtype=np.float64)
    e = np.asarray(errors, dtype=np.float64)
    n = len(r)
    if n == 0:
        raise ValueError("empty evaluation array")

    order = np.argsort(r, kind="stable")
    e_sorted = e[order]
    cum_err = np.cumsum(e_sorted)
    sel_risks = cum_err / np.arange(1, n + 1, dtype=np.float64)
    aurc = float(np.mean(sel_risks))

    e_oracle = np.sort(e)
    oracle_risks = np.cumsum(e_oracle) / np.arange(1, n + 1, dtype=np.float64)
    oracle_aurc = float(np.mean(oracle_risks))
    e_aurc = float(aurc - oracle_aurc)

    ece = 0.0
    edges = np.linspace(0.0, 1.0, n_bins + 1)
    for lo, hi in zip(edges[:-1], edges[1:]):
        mask = (r >= lo) & (r <= hi if hi == 1.0 else r < hi)
        if mask.any():
            ece += (mask.sum() / n) * abs(float(r[mask].mean()) - float(e[mask].mean()))

    at_cov = {}
    for target_c in (0.60, 0.70, 0.80, 0.90, 1.00):
        k = max(1, min(n, int(round(target_c * n))))
        at_cov[f"cov_{int(target_c * 100)}"] = {
            "selectiveRisk": float(sel_risks[k - 1]),
            "selectiveAccuracy": float(1.0 - sel_risks[k - 1]),
        }

    return {
        "n": n,
        "fullCoverageRisk": float(e.mean()),
        "fullCoverageAccuracy": float(1.0 - e.mean()),
        "aurc": aurc,
        "oracleAurc": oracle_aurc,
        "eAurc": e_aurc,
        "ece": float(ece),
        "atCoverage": at_cov,
    }
