#!/usr/bin/env python3
"""End-to-end JBHI benchmark for SCALE-Gate (Modules 1, 2, 3) with strict patient-disjoint 5-fold CV.

Evaluates:
  - Exp 1: Main retrieval comparison (Full-gallery P@5, P@10, MAP, nDCG@5, Size-Controlled P@5, kNN AUC)
           with patient-clustered paired bootstrap 95% CI and p-values.
  - Exp 2: Missingness robustness stress test (0%, 25%, 50%, 75%, 100% attribute dropout).
  - Exp 3: Selective prediction & calibrated evidence gating (AURC, E-AURC, ECE, Risk-Coverage,
           and distribution-free Clopper-Pearson risk control vs old heuristic gate).
"""
from __future__ import annotations

import argparse
import json
import math
import time
from pathlib import Path

import faiss
import numpy as np
from sklearn.metrics import roc_auc_score

from lesion.jbhi.calibrated_gate import (
    CalibratedEvidenceGate,
    evaluate_selective_prediction,
    extract_uncertainty_features,
)
from lesion.jbhi.geometry import extract_box_geometry, physical_scale_similarity
from lesion.jbhi.mn_fusion import (
    FusionConfig,
    masked_channel_zscore,
    predict_mn_fusion,
    train_mn_fusion,
)
from lesion.jbhi.scale_encoder import (
    ScaleEncoderConfig,
    encode_scale_aware,
    train_scale_encoder,
)
from scripts.compare_crop_pipelines import diameter
from scripts.evaluate_sr_proxy_ranking import group, rating
from scripts.train_encoder_adapter import _annotation

ATTR_FIELDS = ("texture", "sphericity", "calcification", "margin", "spiculation")
CHANNEL_NAMES = ("scale_vis", "base_vis", "phys_geom", "size_mm", "attributes")


def load_faiss_vectors(index_path: Path) -> np.ndarray:
    idx = faiss.read_index(str(index_path))
    vecs = idx.reconstruct_n(0, idx.ntotal)
    norms = np.linalg.norm(vecs, axis=1, keepdims=True)
    return (vecs / np.maximum(norms, 1e-8)).astype(np.float32)


def make_patient_folds(subjects: list[str], labels: np.ndarray, n_folds: int = 5, seed: int = 42) -> np.ndarray:
    """Stratified patient-disjoint fold assignment."""
    pat_to_indices: dict[str, list[int]] = {}
    for i, subj in enumerate(subjects):
        pat_to_indices.setdefault(subj, []).append(i)
    pos_pats, neg_pats = [], []
    for pat, idxs in sorted(pat_to_indices.items()):
        if any(labels[i] == 1 for i in idxs):
            pos_pats.append(pat)
        else:
            neg_pats.append(pat)
    rng = np.random.default_rng(seed)
    rng.shuffle(pos_pats)
    rng.shuffle(neg_pats)
    pat_fold = {}
    for k, pat in enumerate(pos_pats):
        pat_fold[pat] = k % n_folds
    for k, pat in enumerate(neg_pats):
        pat_fold[pat] = (k + len(pos_pats)) % n_folds
    return np.asarray([pat_fold[s] for s in subjects], dtype=np.int64)


def attr_similarity(q_attr: dict, g_attrs: list[dict], active_fields: tuple[str, ...] = ATTR_FIELDS) -> tuple[np.ndarray, np.ndarray]:
    vals = np.zeros(len(g_attrs), dtype=np.float32)
    avail = np.zeros(len(g_attrs), dtype=np.float32)
    if not active_fields:
        return vals, avail
    for j, ca in enumerate(g_attrs):
        known = [f for f in active_fields if q_attr.get(f) and ca.get(f)]
        if known:
            vals[j] = sum(q_attr[f] == ca[f] for f in known) / len(known)
            avail[j] = 1.0
    return vals, avail


def build_channel_matrix(
    qi: int,
    gallery_idx: np.ndarray,
    e_scale: np.ndarray,
    e_base: np.ndarray,
    geom: np.ndarray,
    diams: np.ndarray,
    attrs: list[dict],
    attr_drop_rate: float = 0.0,
    rng: np.random.Generator | None = None,
) -> tuple[np.ndarray, np.ndarray, np.ndarray, dict[str, np.ndarray]]:
    """Build raw & standardized [N_gal, 5] channel matrices, availability mask, and 6-D query state."""
    n_gal = len(gallery_idx)
    raw = np.zeros((n_gal, 5), dtype=np.float32)
    avail = np.zeros((n_gal, 5), dtype=np.float32)

    s_scale = e_scale[gallery_idx] @ e_scale[qi]
    s_base = e_base[gallery_idx] @ e_base[qi]
    s_phys = physical_scale_similarity(geom[qi], geom[gallery_idx])

    raw[:, 0], avail[:, 0] = s_scale, 1.0
    raw[:, 1], avail[:, 1] = s_base, 1.0
    raw[:, 2], avail[:, 2] = s_phys, 1.0

    # Diameter channel (available unless dropped or missing)
    q_d = diams[qi]
    g_d = diams[gallery_idx]
    if np.isfinite(q_d) and q_d > 0:
        valid_d = np.isfinite(g_d) & (g_d > 0)
        raw[valid_d, 3] = -np.abs(g_d[valid_d] - q_d)
        avail[valid_d, 3] = 1.0

    # Structured attributes with optional controlled dropout (for Exp 2)
    if attr_drop_rate >= 1.0:
        active_fields: tuple[str, ...] = ()
    elif attr_drop_rate > 0.0 and rng is not None:
        active_fields = tuple(f for f in ATTR_FIELDS if rng.random() >= attr_drop_rate)
    else:
        active_fields = ATTR_FIELDS

    g_attrs = [attrs[int(j)] for j in gallery_idx]
    s_attr, a_attr = attr_similarity(attrs[qi], g_attrs, active_fields=active_fields)
    raw[:, 4], avail[:, 4] = s_attr, a_attr

    z_scores = masked_channel_zscore(raw, avail)

    # 6-D query state vector (purely observable at query time, zero label info)
    top2_scale = np.partition(s_scale, -2)[-2:]
    top2_base = np.partition(s_base, -2)[-2:]
    q_state = np.asarray(
        [
            float(np.max(s_scale)),
            float(top2_scale[-1] - top2_scale[-2]),
            float(np.max(s_base)),
            float(geom[qi, 4]),  # log equiv diameter
            float(geom[qi, 9]),  # log slice thickness
            float(len(active_fields) / len(ATTR_FIELDS)),
        ],
        dtype=np.float32,
    )
    raw_dict = {
        "scale_vis": s_scale,
        "base_vis": s_base,
        "phys_geom": s_phys,
        "size_mm": raw[:, 3],
        "attributes": s_attr,
    }
    return z_scores, avail, q_state, raw_dict


def static_rrf_score(raw_dict: dict[str, np.ndarray], avail: np.ndarray, rrf_k: int = 60) -> np.ndarray:
    """Reproduce legacy static weighted RRF over image (1.0), size (0.5), attributes (0.6)."""
    n = avail.shape[0]
    channels = [
        (1.0, raw_dict["base_vis"], avail[:, 1]),
        (0.5, raw_dict["size_mm"], avail[:, 3]),
        (0.6, raw_dict["attributes"], avail[:, 4]),
    ]
    scores = np.zeros(n, dtype=np.float64)
    total_w = np.zeros(n, dtype=np.float64)
    for w, vals, av in channels:
        valid = np.where(av > 0.5)[0]
        if len(valid) == 0:
            continue
        order = valid[np.argsort(-vals[valid], kind="stable")]
        ranks = np.arange(1, len(order) + 1, dtype=np.float64)
        scores[order] += w / (rrf_k + ranks)
        total_w[order] += w
    return scores / np.maximum(total_w, 1e-8)


def static_masked_zscore(z_scores: np.ndarray, avail: np.ndarray) -> np.ndarray:
    """Reproduce previous locked structured fusion: z(base) + 0.5*z(attr) + 0.25*z(size)."""
    num = z_scores[:, 1] + 0.5 * z_scores[:, 4] * avail[:, 4] + 0.25 * z_scores[:, 3] * avail[:, 3]
    den = 1.0 + 0.5 * avail[:, 4] + 0.25 * avail[:, 3]
    return num / np.maximum(den, 1e-8)


def ranking_metrics_for_query(
    scores: np.ndarray,
    gallery_labels: np.ndarray,
    query_label: int,
    gallery_diams: np.ndarray,
    query_diam: float,
) -> dict:
    order = np.argsort(-scores, kind="stable")
    rel = (gallery_labels[order] == query_label).astype(np.float64)
    p5 = float(rel[:5].mean())
    p10 = float(rel[:10].mean())

    # nDCG@5 (binary relevance)
    dcg5 = float(np.sum(rel[:5] / np.log2(np.arange(2, 7))))
    n_pos = int(rel.sum())
    idcg5 = float(np.sum(1.0 / np.log2(np.arange(2, 2 + min(5, n_pos))))) if n_pos > 0 else 1.0
    ndcg5 = dcg5 / max(idcg5, 1e-8)

    # MAP@20
    rel20 = rel[:20]
    if rel20.sum() > 0:
        prec_at_i = np.cumsum(rel20) / np.arange(1, len(rel20) + 1)
        ap20 = float((prec_at_i * rel20).sum() / min(20, max(n_pos, 1)))
    else:
        ap20 = 0.0

    # Size-controlled P@5 (candidates within +-2 mm of query diameter)
    size_mask = np.abs(gallery_diams[order] - query_diam) <= 2.0
    if size_mask.sum() >= 5:
        sc_p5 = float(rel[size_mask][:5].mean())
    else:
        sc_p5 = np.nan

    # Soft malignant probability from Top-20 similarity-weighted neighbors (standard kernel kNN for AUC)
    top20 = order[:20]
    top20_sc = scores[top20]
    top20_sc = top20_sc - np.max(top20_sc)
    scale_t = max(float(np.std(top20_sc)), 0.1)
    top20_w = np.exp(top20_sc / scale_t)
    top20_high_prob = float(np.sum((gallery_labels[top20] == 1) * top20_w) / np.sum(top20_w))
    return {
        "p5": p5,
        "p10": p10,
        "ndcg5": ndcg5,
        "ap20": ap20,
        "sizeControlledP5": sc_p5,
        "top5HighProb": top20_high_prob,
        "error": 1.0 if p5 < 0.6 else 0.0,
    }


def patient_paired_bootstrap(
    vals_a: np.ndarray,
    vals_b: np.ndarray,
    subjects: list[str],
    n_boot: int = 2000,
    seed: int = 42,
) -> dict:
    """Patient-clustered paired bootstrap difference (A - B), 95% CI, and two-sided p-value."""
    valid = np.isfinite(vals_a) & np.isfinite(vals_b)
    a, b = vals_a[valid], vals_b[valid]
    subjs = [s for s, ok in zip(subjects, valid) if ok]
    pat_groups: dict[str, list[int]] = {}
    for i, s in enumerate(subjs):
        pat_groups.setdefault(s, []).append(i)
    pats = sorted(pat_groups.keys())
    pat_diffs = np.asarray([np.mean(a[pat_groups[p]] - b[pat_groups[p]]) for p in pats], dtype=np.float64)
    pat_weights = np.asarray([len(pat_groups[p]) for p in pats], dtype=np.float64)

    obs = float(np.mean(a - b))
    rng = np.random.default_rng(seed)
    boot = np.empty(n_boot, dtype=np.float64)
    n_p = len(pats)
    for bi in range(n_boot):
        pick = rng.integers(0, n_p, size=n_p)
        boot[bi] = float(np.sum(pat_diffs[pick] * pat_weights[pick]) / np.sum(pat_weights[pick]))
    lo, hi = float(np.percentile(boot, 2.5)), float(np.percentile(boot, 97.5))
    p_le = float(np.mean(boot <= 0.0))
    p_ge = float(np.mean(boot >= 0.0))
    pval = float(min(1.0, 2.0 * min(p_le, p_ge)))
    return {"diff": obs, "ci95": [lo, hi], "pValue": pval, "significant": bool(lo > 0.0 or hi < 0.0)}


def heuristic_old_risk(
    fused_scores: np.ndarray,
    channel_rankings: dict[str, list[str]],
    top_vis_sim: float,
) -> float:
    """Reproduce legacy corpus.py heuristic risk = 1 - confidence."""
    order = np.argsort(-fused_scores, kind="stable")
    s1 = float(fused_scores[order[0]])
    s2 = float(fused_scores[order[1]]) if len(order) > 1 else 0.0
    margin = (s1 - s2) / max(abs(s1), 1e-6)
    img_top = channel_rankings["visual"][0] if channel_rankings.get("visual") else None
    active = [rows for rows in channel_rankings.values() if rows]
    agree = sum(bool(rows and rows[0] == img_top) for rows in active) / max(len(active), 1)
    sim_conf = max(0.0, min(1.0, (top_vis_sim + 1.0) / 2.0))
    conf = max(0.0, min(1.0, 0.40 * agree + 0.35 * min(1.0, max(0.0, margin) * 10.0) + 0.25 * sim_conf))
    return float(1.0 - conf)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--snapshot-dir",
        default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/encoder-adapter-research-v2/research-v2-adapter-index/73e2caabaea347d1a7853bfabca3aa7b",
    )
    parser.add_argument(
        "--output-dir",
        default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-scale-gate-v1",
    )
    parser.add_argument("--folds", type=int, default=5)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    t_start = time.time()
    snap = Path(args.snapshot_dir)
    out_dir = Path(args.output_dir)
    out_dir.mkdir(parents=True, exist_ok=True)

    rec_data = json.loads((snap / "records.json").read_text(encoding="utf-8"))
    all_records = rec_data["records"]
    all_base_vecs = load_faiss_vectors(snap / "baseline.index.faiss")

    # Filter to nodules with definitive malignancy group (high=1, low=0; indeterminate=3 excluded)
    keep_idx = []
    labels_list = []
    for i, r in enumerate(all_records):
        g = group(rating(r))
        if g in ("low", "high"):
            keep_idx.append(i)
            labels_list.append(1 if g == "high" else 0)

    records = [all_records[i] for i in keep_idx]
    e_base = all_base_vecs[keep_idx]
    labels = np.asarray(labels_list, dtype=np.int64)
    subjects = [r["subjectId"] for r in records]
    case_ids = [r["caseId"] for r in records]
    diams = np.asarray([float(diameter(r) or np.nan) for r in records], dtype=np.float32)
    attrs = [_annotation(r) for r in records]
    geom = np.stack(
        [
            extract_box_geometry(
                r["box"],
                r["spacing"],
                voxel_count=(r.get("selectedAnnotation") or {}).get("voxelCount"),
            )
            for r in records
        ],
        axis=0,
    ).astype(np.float32)

    n_total = len(records)
    n_pats = len(set(subjects))
    print(f"Loaded {n_total} labeled nodules from {n_pats} unique patients (high={int(labels.sum())}, low={int((labels==0).sum())})", flush=True)

    folds = make_patient_folds(subjects, labels, n_folds=args.folds, seed=args.seed)

    methods = [
        "baseline_medimageinsight",
        "static_rrf_v4",
        "static_masked_zscore",
        "scale_vis_only_zero_text",
        "scale_gate_zero_attr",
        "scale_gate_full",
    ]
    oof_metrics: dict[str, dict[str, np.ndarray]] = {
        m: {k: np.full(n_total, np.nan, dtype=np.float64) for k in ("p5", "p10", "ndcg5", "ap20", "sizeControlledP5", "top5HighProb", "error")}
        for m in methods
    }

    # For Exp 2 (Missingness sweep)
    drop_rates = (0.0, 0.25, 0.50, 0.75, 1.0)
    miss_methods = ("baseline_medimageinsight", "static_rrf_v4", "static_masked_zscore", "scale_gate_full")
    miss_p5 = {r: {m: np.full(n_total, np.nan, dtype=np.float64) for m in miss_methods} for r in drop_rates}

    # For Exp 3 (Selective prediction / Evidence Gate)
    oof_gate_risk = np.full(n_total, np.nan, dtype=np.float64)
    oof_old_risk = np.full(n_total, np.nan, dtype=np.float64)
    oof_base_err = np.full(n_total, np.nan, dtype=np.float64)
    oof_sg_err = np.full(n_total, np.nan, dtype=np.float64)
    oof_rc_decisions = {0.10: [], 0.15: []}
    oof_rc_errors = {0.10: [], 0.15: []}

    for fold in range(args.folds):
        val_fold = (fold + 1) % args.folds
        test_mask = folds == fold
        val_mask = folds == val_fold
        train_mask = (~test_mask) & (~val_mask)

        # Strict patient isolation check
        assert set(np.array(subjects)[test_mask]).isdisjoint(set(np.array(subjects)[train_mask]))
        assert set(np.array(subjects)[test_mask]).isdisjoint(set(np.array(subjects)[val_mask]))
        assert set(np.array(subjects)[val_mask]).isdisjoint(set(np.array(subjects)[train_mask]))

        train_idx = np.where(train_mask)[0]
        val_idx = np.where(val_mask)[0]
        test_idx = np.where(test_mask)[0]

        # 1. Train Module 1 (ScaleAwareProjectionHead, Spectral-Preserving Gram Distillation + NCA) strictly on train_idx
        sc_cfg = ScaleEncoderConfig(
            visual_dim=e_base.shape[1],
            geom_dim=geom.shape[1],
            seed=args.seed + fold,
        )
        sc_model, gm, gs = train_scale_encoder(e_base[train_idx], geom[train_idx], labels[train_idx], cfg=sc_cfg)
        e_scale = encode_scale_aware(sc_model, e_base, geom, gm, gs)

        # 2. Build val query items against train gallery & train Module 2 (MN-GateFusion) with Dual-Pass & AUC calibration
        val_pos_ratio = float(labels[val_idx].mean())
        w_pos = 0.5 / max(val_pos_ratio, 1e-3)
        w_neg = 0.5 / max(1.0 - val_pos_ratio, 1e-3)
        val_items = []
        gal_high = (labels[train_idx] == 1).astype(np.float32)
        for qi in val_idx:
            z_sc, av, qs, _ = build_channel_matrix(qi, train_idx, e_scale, e_base, geom, diams, attrs)
            rel = (labels[train_idx] == labels[qi]).astype(np.float32)
            qw = w_pos if int(labels[qi]) == 1 else w_neg
            val_items.append(
                {
                    "scores": z_sc,
                    "avail": av,
                    "query_state": qs,
                    "relevance": rel,
                    "gallery_high": gal_high,
                    "query_label": int(labels[qi]),
                    "query_weight": qw,
                }
            )

        f_cfg = FusionConfig(
            num_channels=5,
            query_state_dim=6,
            mandatory_channels=(0, 1, 2),
            attr_channel_idx=4,
            attr_state_idx=5,
            seed=args.seed + fold,
        )
        f_model, st_mean, st_std = train_mn_fusion(val_items, f_cfg)

        # 3. Fit Module 3 (CalibratedEvidenceGate) on val queries (strictly out-of-test)
        u_val_list, err_val_list = [], []
        for qi, item in zip(val_idx, val_items):
            fused_val, _ = predict_mn_fusion(f_model, item["scores"], item["avail"], item["query_state"], st_mean, st_std)
            m_val = ranking_metrics_for_query(fused_val, labels[train_idx], int(labels[qi]), diams[train_idx], float(diams[qi]))
            order_f = np.argsort(-fused_val, kind="stable")
            ch_ranks = {
                "visual": [case_ids[int(train_idx[j])] for j in np.argsort(-item["scores"][:, 0], kind="stable")[:10]],
                "base": [case_ids[int(train_idx[j])] for j in np.argsort(-item["scores"][:, 1], kind="stable")[:10]],
                "geom": [case_ids[int(train_idx[j])] for j in np.argsort(-item["scores"][:, 2], kind="stable")[:10]],
                "attr": [case_ids[int(train_idx[j])] for j in np.argsort(-item["scores"][:, 4], kind="stable")[:10]]
                if item["avail"][:, 4].sum() > 0 else [],
            }
            top_embs = e_scale[train_idx[order_f[:5]]]
            top_sim = float(np.max(e_scale[train_idx] @ e_scale[qi]))
            active_ch = int(np.sum(item["avail"].mean(axis=0) > 0.1))
            u_vec = extract_uncertainty_features(fused_val, ch_ranks, top_embs, top_sim, active_ch, 5, reference_channel="visual")
            u_val_list.append(u_vec)
            err_val_list.append(m_val["error"])

        u_val = np.stack(u_val_list, axis=0)
        err_val = np.asarray(err_val_list, dtype=np.float64)
        gate = CalibratedEvidenceGate(l2_reg=2.0).fit(u_val, err_val)
        cal_10 = gate.calibrate_threshold(u_val, err_val, alpha=0.10, delta=0.10)
        cal_15 = gate.calibrate_threshold(u_val, err_val, alpha=0.15, delta=0.10)

        # 4. Evaluate strictly on held-out test_idx against train_idx gallery (identical gallery distribution to val)
        for qi in test_idx:
            z_sc, av, qs, raw_d = build_channel_matrix(qi, train_idx, e_scale, e_base, geom, diams, attrs)
            s_base_only = raw_d["base_vis"]
            s_rrf = static_rrf_score(raw_d, av)
            s_z = static_masked_zscore(z_sc, av)
            s_scale_only = raw_d["scale_vis"]
            s_sg_full, _ = predict_mn_fusion(f_model, z_sc, av, qs, st_mean, st_std)

            # Pure imaging + 3D physics version (mask out attributes & manual size)
            av_zero_attr = av.copy()
            av_zero_attr[:, 4] = 0.0
            qs_zero_attr = qs.copy()
            qs_zero_attr[5] = 0.0
            s_sg_noattr, _ = predict_mn_fusion(f_model, z_sc, av_zero_attr, qs_zero_attr, st_mean, st_std)

            score_map = {
                "baseline_medimageinsight": s_base_only,
                "static_rrf_v4": s_rrf,
                "static_masked_zscore": s_z,
                "scale_vis_only_zero_text": s_scale_only,
                "scale_gate_zero_attr": s_sg_noattr,
                "scale_gate_full": s_sg_full,
            }
            for m_name, sc_vec in score_map.items():
                res = ranking_metrics_for_query(sc_vec, labels[train_idx], int(labels[qi]), diams[train_idx], float(diams[qi]))
                for k, v in res.items():
                    oof_metrics[m_name][k][qi] = v

            # Exp 3: Gate evaluation on test query
            order_f = np.argsort(-s_sg_full, kind="stable")
            ch_ranks = {
                "visual": [case_ids[int(train_idx[j])] for j in np.argsort(-z_sc[:, 0], kind="stable")[:10]],
                "base": [case_ids[int(train_idx[j])] for j in np.argsort(-z_sc[:, 1], kind="stable")[:10]],
                "geom": [case_ids[int(train_idx[j])] for j in np.argsort(-z_sc[:, 2], kind="stable")[:10]],
                "attr": [case_ids[int(train_idx[j])] for j in np.argsort(-z_sc[:, 4], kind="stable")[:10]]
                if av[:, 4].sum() > 0 else [],
            }
            top_embs = e_scale[train_idx[order_f[:5]]]
            top_sim = float(np.max(raw_d["scale_vis"]))
            active_ch = int(np.sum(av.mean(axis=0) > 0.1))
            u_test = extract_uncertainty_features(s_sg_full, ch_ranks, top_embs, top_sim, active_ch, 5, reference_channel="visual")
            pred_r = float(gate.predict_risk(u_test.reshape(1, -1))[0])
            oof_gate_risk[qi] = pred_r
            oof_old_risk[qi] = heuristic_old_risk(s_sg_full, ch_ranks, top_sim)
            oof_base_err[qi] = oof_metrics["baseline_medimageinsight"]["error"][qi]
            oof_sg_err[qi] = oof_metrics["scale_gate_full"]["error"][qi]

            for alpha_val, cal_res in ((0.10, cal_10), (0.15, cal_15)):
                tau = cal_res["tauEmpirical"]
                oof_rc_decisions[alpha_val].append(pred_r <= tau)
                oof_rc_errors[alpha_val].append(oof_sg_err[qi])

            # Exp 2: Missingness robustness sweep
            for rate in drop_rates:
                rng_m = np.random.default_rng(args.seed * 1000 + qi * 17 + int(rate * 100))
                z_m, av_m, qs_m, raw_m = build_channel_matrix(
                    qi, train_idx, e_scale, e_base, geom, diams, attrs, attr_drop_rate=rate, rng=rng_m
                )
                s_sg_m, _ = predict_mn_fusion(f_model, z_m, av_m, qs_m, st_mean, st_std)
                m_scores = {
                    "baseline_medimageinsight": raw_m["base_vis"],
                    "static_rrf_v4": static_rrf_score(raw_m, av_m),
                    "static_masked_zscore": static_masked_zscore(z_m, av_m),
                    "scale_gate_full": s_sg_m,
                }
                for mm, sv in m_scores.items():
                    miss_p5[rate][mm][qi] = ranking_metrics_for_query(
                        sv, labels[train_idx], int(labels[qi]), diams[train_idx], float(diams[qi])
                    )["p5"]

        print(
            f"Fold {fold+1}/{args.folds} done | test_n={len(test_idx)} | "
            f"Base P@5={np.nanmean(oof_metrics['baseline_medimageinsight']['p5'][test_idx]):.4f} | "
            f"SCALE-Vis P@5={np.nanmean(oof_metrics['scale_vis_only_zero_text']['p5'][test_idx]):.4f} | "
            f"SCALE-Gate P@5={np.nanmean(oof_metrics['scale_gate_full']['p5'][test_idx]):.4f}",
            flush=True,
        )

    # Summarize Exp 1
    exp1_summary = {}
    high_mask = labels == 1
    low_mask = labels == 0
    for m in methods:
        auc = float(roc_auc_score(labels, oof_metrics[m]["top5HighProb"]))
        p5_high = float(np.nanmean(oof_metrics[m]["p5"][high_mask]))
        p5_low = float(np.nanmean(oof_metrics[m]["p5"][low_mask]))
        exp1_summary[m] = {
            "p5": float(np.nanmean(oof_metrics[m]["p5"])),
            "macroP5": 0.5 * (p5_high + p5_low),
            "p5High": p5_high,
            "p5Low": p5_low,
            "p10": float(np.nanmean(oof_metrics[m]["p10"])),
            "ndcg5": float(np.nanmean(oof_metrics[m]["ndcg5"])),
            "ap20": float(np.nanmean(oof_metrics[m]["ap20"])),
            "sizeControlledP5": float(np.nanmean(oof_metrics[m]["sizeControlledP5"])),
            "top5RiskAUC": auc,
            "queryErrorRate": float(np.nanmean(oof_metrics[m]["error"])),
        }

    # Patient-clustered paired bootstrap tests vs Baseline and vs Static Masked Z-Score
    comparisons = {}
    for target_m in ("scale_vis_only_zero_text", "scale_gate_zero_attr", "scale_gate_full"):
        comparisons[f"{target_m}_vs_baseline"] = {
            metric: patient_paired_bootstrap(
                oof_metrics[target_m][metric], oof_metrics["baseline_medimageinsight"][metric], subjects
            )
            for metric in ("p5", "p10", "ndcg5", "ap20", "sizeControlledP5")
        }
    comparisons["scale_gate_full_vs_static_masked_zscore"] = {
        metric: patient_paired_bootstrap(
            oof_metrics["scale_gate_full"][metric], oof_metrics["static_masked_zscore"][metric], subjects
        )
        for metric in ("p5", "p10", "ndcg5", "ap20", "sizeControlledP5")
    }
    comparisons["scale_gate_full_vs_static_rrf_v4"] = {
        metric: patient_paired_bootstrap(
            oof_metrics["scale_gate_full"][metric], oof_metrics["static_rrf_v4"][metric], subjects
        )
        for metric in ("p5", "p10", "ndcg5", "ap20", "sizeControlledP5")
    }

    # Summarize Exp 2
    exp2_summary = {
        f"drop_{int(r*100)}pct": {
            mm: float(np.nanmean(miss_p5[r][mm])) for mm in miss_methods
        }
        for r in drop_rates
    }

    # Summarize Exp 3
    sel_cal = evaluate_selective_prediction(oof_gate_risk, oof_sg_err)
    sel_old = evaluate_selective_prediction(oof_old_risk, oof_sg_err)
    rc_summary = {}
    for alpha_val in (0.10, 0.15):
        dec = np.asarray(oof_rc_decisions[alpha_val], dtype=bool)
        errs = np.asarray(oof_rc_errors[alpha_val], dtype=np.float64)
        rc_summary[f"alpha_{int(alpha_val*100)}pct"] = {
            "targetAlpha": alpha_val,
            "observedCoverage": float(dec.mean()),
            "observedSelectiveRisk": float(errs[dec].mean()) if dec.any() else None,
            "observedSelectiveAccuracy": float(1.0 - errs[dec].mean()) if dec.any() else None,
            "rejectedErrorRate": float(errs[~dec].mean()) if (~dec).any() else None,
        }

    report = {
        "schema": "jbhi-scale-gate-5fold-v1",
        "dataset": "LIDC-IDRI (1130 definitively rated nodules across patient-disjoint 5-fold CV)",
        "nNodules": n_total,
        "nPatients": n_pats,
        "folds": args.folds,
        "elapsedSeconds": round(time.time() - t_start, 2),
        "exp1_mainRetrieval": exp1_summary,
        "exp1_significanceTests": comparisons,
        "exp2_missingnessRobustness_P5": exp2_summary,
        "exp3_selectivePrediction": {
            "calibratedEvidenceGate": sel_cal,
            "legacyHeuristicGate": sel_old,
            "riskControl": rc_summary,
        },
    }

    report_path = out_dir / "jbhi_scale_gate_5fold_report.json"
    report_path.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")

    print("\n================ EXP 1: MAIN RETRIEVAL (5-FOLD PATIENT-DISJOINT CV) ================")
    print(f"{'Method':28s} | {'P@5':>7s} | {'MacP@5':>7s} | {'HighP5':>7s} | {'nDCG@5':>7s} | {'MAP@20':>7s} | {'SizeCtrlP5':>10s} | {'RiskAUC':>7s}")
    print("-" * 104)
    for m, row in exp1_summary.items():
        print(
            f"{m:28s} | {row['p5']*100:6.2f}% | {row['macroP5']*100:6.2f}% | {row['p5High']*100:6.2f}% | "
            f"{row['ndcg5']*100:6.2f}% | {row['ap20']*100:6.2f}% | {row['sizeControlledP5']*100:9.2f}% | {row['top5RiskAUC']:7.4f}"
        )

    print("\n================ EXP 1: PAIRED BOOTSTRAP SIGNIFICANCE ================")
    for cname, mdict in comparisons.items():
        p5c = mdict["p5"]
        scc = mdict["sizeControlledP5"]
        print(
            f"{cname:42s} | dP@5={p5c['diff']*100:+5.2f}pp CI=[{p5c['ci95'][0]*100:+.2f},{p5c['ci95'][1]*100:+.2f}] p={p5c['pValue']:.4f} | "
            f"dSizeCtrlP5={scc['diff']*100:+5.2f}pp p={scc['pValue']:.4f}"
        )

    print("\n================ EXP 2: MISSINGNESS ROBUSTNESS (P@5) ================")
    for k, row in exp2_summary.items():
        print(
            f"{k:12s} | Base={row['baseline_medimageinsight']*100:5.2f}% | "
            f"RRF={row['static_rrf_v4']*100:5.2f}% | "
            f"StaticZ={row['static_masked_zscore']*100:5.2f}% | "
            f"SCALE-Gate={row['scale_gate_full']*100:5.2f}%"
        )

    print("\n================ EXP 3: SELECTIVE PREDICTION & EVIDENCE GATE ================")
    print(
        f"Legacy Heuristic Gate   | FullRisk={sel_old['fullCoverageRisk']*100:.2f}% | AURC={sel_old['aurc']:.4f} | "
        f"E-AURC={sel_old['eAurc']:.4f} | ECE={sel_old['ece']:.4f} | "
        f"Acc@70%={sel_old['atCoverage']['cov_70']['selectiveAccuracy']*100:.2f}% | Acc@80%={sel_old['atCoverage']['cov_80']['selectiveAccuracy']*100:.2f}%"
    )
    print(
        f"Calibrated EvidenceGate | FullRisk={sel_cal['fullCoverageRisk']*100:.2f}% | AURC={sel_cal['aurc']:.4f} | "
        f"E-AURC={sel_cal['eAurc']:.4f} | ECE={sel_cal['ece']:.4f} | "
        f"Acc@70%={sel_cal['atCoverage']['cov_70']['selectiveAccuracy']*100:.2f}% | Acc@80%={sel_cal['atCoverage']['cov_80']['selectiveAccuracy']*100:.2f}%"
    )
    for k, v in rc_summary.items():
        print(
            f"Risk Control ({k}) | Cov={v['observedCoverage']*100:.1f}% | "
            f"SelRisk={v['observedSelectiveRisk']*100:.2f}% (Acc={v['observedSelectiveAccuracy']*100:.2f}%) | "
            f"RejectedErr={v['rejectedErrorRate']*100:.2f}%"
        )
    print(f"\nSaved full JSON report to: {report_path}")


if __name__ == "__main__":
    main()
