#!/usr/bin/env python3
"""Exp 8: Systematic Component & Hyperparameter Sensitivity Ablation for SCALE-Gate (1,130 LIDC Nodules, 5-Fold CV).

Covers:
  - Part A: Anchor Regularization Sensitivity (anchor_weight in {0.0, 0.25, 0.5, 1.0, 2.0, 4.0})
  - Part B: Module 1 Architecture Ablation (Concat-MLP vs FiLM-Only vs Unbalanced SupCon vs Full SCALE-Vis)
  - Part C: Module 2 Fusion Ablation (Equal Weights vs Static Learned Logits vs No Modality Dropout vs Full MN-GateFusion at 0%/50%/100% missingness)
  - Part D: Module 3 Uncertainty Signal Ablation (Legacy Heuristic vs OOD-Only vs Margin-Only vs RBO-Only vs Dispersion-Only vs Full 6-D Calibrated Evidence Gate)
"""
from __future__ import annotations

import json
import time
from pathlib import Path

import numpy as np
import torch
import torch.nn as nn
import torch.nn.functional as F
from sklearn.metrics import roc_auc_score

from lesion.jbhi.calibrated_gate import (
    CalibratedEvidenceGate,
    evaluate_selective_prediction,
    extract_uncertainty_features,
)
from lesion.jbhi.geometry import extract_box_geometry
from lesion.jbhi.mn_fusion import (
    FusionConfig,
    MissingNeutralGatedFusion,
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
from scripts.run_jbhi_benchmark import (
    build_channel_matrix,
    heuristic_old_risk,
    load_faiss_vectors,
    make_patient_folds,
    ranking_metrics_for_query,
)
from scripts.train_encoder_adapter import _annotation


class ConcatOnlyHead(nn.Module):
    """Ablation variant: Simple Concat MLP without FiLM conditioning."""

    def __init__(self, vdim: int, gdim: int, hidden: int = 256):
        super().__init__()
        self.mlp = nn.Sequential(
            nn.Linear(vdim + gdim, hidden),
            nn.LayerNorm(hidden),
            nn.GELU(),
            nn.Dropout(0.3),
            nn.Linear(hidden, vdim),
        )
        nn.init.zeros_(self.mlp[-1].weight)
        nn.init.zeros_(self.mlp[-1].bias)
        self.gamma = nn.Parameter(torch.tensor(0.25))

    def forward(self, e_fit, geom, e_aux=None):
        e_base = F.normalize(e_fit, dim=-1)
        return F.normalize(e_base + torch.tanh(self.gamma) * self.mlp(torch.cat([e_base, geom], dim=-1)), dim=-1)


class FilmOnlyHead(nn.Module):
    """Ablation variant: FiLM modulation only without residual MLP."""

    def __init__(self, vdim: int, gdim: int):
        super().__init__()
        self.g = nn.Sequential(nn.Linear(gdim, 64), nn.LayerNorm(64), nn.GELU(), nn.Linear(64, vdim * 2))
        nn.init.zeros_(self.g[-1].weight)
        nn.init.zeros_(self.g[-1].bias)

    def forward(self, e_fit, geom, e_aux=None):
        e_base = F.normalize(e_fit, dim=-1)
        sc, sh = self.g(geom).chunk(2, dim=-1)
        return F.normalize(e_base * (1.0 + 0.25 * torch.tanh(sc)) + 0.1 * torch.tanh(sh), dim=-1)


def train_variant(head_cls, e_tr, g_tr, y_tr, *, balanced=True, anchor_w=2.0, seed=42):
    torch.manual_seed(seed)
    dev = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    gm = g_tr.mean(axis=0).astype(np.float32)
    gs = g_tr.std(axis=0).astype(np.float32)
    gs[gs < 1e-6] = 1.0
    gn = torch.from_numpy(((g_tr - gm) / gs).astype(np.float32)).to(dev)
    xf = torch.from_numpy(e_tr.astype(np.float32)).to(dev)
    y = torch.from_numpy(y_tr.astype(np.int64)).to(dev)

    model = head_cls(e_tr.shape[1], g_tr.shape[1]).to(dev)
    aux = nn.Linear(e_tr.shape[1], 2).to(dev)
    counts = torch.bincount(y, minlength=2).float().clamp(min=1.0)
    cw = (counts.sum() / (2.0 * counts)).to(dev) if balanced else None
    opt = torch.optim.AdamW(list(model.parameters()) + list(aux.parameters()), lr=1e-3, weight_decay=5e-3)
    sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, T_max=35)

    cls_idx = [torch.where(y == c)[0] for c in (0, 1)]
    max_c = max(int(c.numel()) for c in cls_idx)
    model.train()
    for _ in range(35):
        if balanced:
            ep = torch.cat([c[torch.randint(0, c.numel(), (max_c,), device=dev)] for c in cls_idx])
            ep = ep[torch.randperm(ep.numel(), device=dev)]
        else:
            ep = torch.randperm(len(xf), device=dev)
        for st in range(0, ep.numel(), 128):
            idx = ep[st : st + 128]
            if idx.numel() < 4:
                continue
            z = model(xf[idx], gn[idx])
            sim = (z @ z.T) / 0.30
            eye = torch.eye(len(idx), dtype=torch.bool, device=dev)
            sim = sim.masked_fill(eye, -1e9)
            pos = (y[idx][:, None] == y[idx][None, :]) & (~eye)
            val = pos.any(dim=1)
            logp = sim - torch.logsumexp(sim, dim=1, keepdim=True)
            ps = -(logp * pos.float()).sum(dim=1)[val] / pos.float().sum(dim=1)[val].clamp(min=1.0)
            loss_con = ((ps * cw[y[idx][val]]).sum() / cw[y[idx][val]].sum()) if cw is not None else ps.mean()
            loss_ce = F.cross_entropy(aux(z) / 0.30, y[idx], weight=cw, label_smoothing=0.12)
            loss_anc = (1.0 - (z * F.normalize(xf[idx], dim=-1)).sum(dim=-1)).mean()
            loss = loss_con + 0.25 * loss_ce + anchor_w * loss_anc
            opt.zero_grad(); loss.backward(); opt.step()
        sched.step()
    model.eval()
    return model, gm, gs


def main() -> None:
    t0 = time.time()
    base = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion")
    snap = base / "artifacts/encoder-adapter-research-v2/research-v2-adapter-index/73e2caabaea347d1a7853bfabca3aa7b"
    out_dir = base / "artifacts/jbhi-component-ablations-v1"
    out_dir.mkdir(parents=True, exist_ok=True)

    all_recs = json.loads((snap / "records.json").read_text(encoding="utf-8"))["records"]
    all_base = load_faiss_vectors(snap / "baseline.index.faiss")
    keep, lbls = [], []
    for i, r in enumerate(all_recs):
        g = group(rating(r))
        if g in ("low", "high"):
            keep.append(i); lbls.append(1 if g == "high" else 0)
    recs = [all_recs[i] for i in keep]
    e_base = all_base[keep]
    labels = np.asarray(lbls, dtype=np.int64)
    subjects = [r["subjectId"] for r in recs]
    case_ids = [r["caseId"] for r in recs]
    diams = np.asarray([float(diameter(r) or np.nan) for r in recs], dtype=np.float32)
    attrs = [_annotation(r) for r in recs]
    geom = np.stack([extract_box_geometry(r["box"], r["spacing"], (r.get("selectedAnnotation") or {}).get("voxelCount")) for r in recs], axis=0).astype(np.float32)
    n = len(recs)
    folds = make_patient_folds(subjects, labels, n_folds=5, seed=42)
    high_m, low_m = labels == 1, labels == 0

    # --- PART A: Anchor Weight Sensitivity ---
    print("=== PART A: Anchor Regularization Sensitivity (Module 1, 0% Text) ===", flush=True)
    part_a = {}
    for aw in (0.0, 0.25, 0.5, 1.0, 2.0, 4.0):
        p5s, scs, aps, probs = np.zeros(n), np.zeros(n), np.zeros(n), np.zeros(n)
        for fold in range(5):
            vf = (fold + 1) % 5
            tr = np.where((folds != fold) & (folds != vf))[0]
            te = np.where(folds == fold)[0]
            cfg = ScaleEncoderConfig(
                visual_dim=1024, geom_dim=10, hidden_dim=256, dropout=0.30,
                temperature=0.30, anchor_weight=aw, variance_weight=0.10,
                lr=1e-3, weight_decay=5e-3, epochs=35, batch_size=128, seed=42 + fold,
            )
            m, gm, gs = train_scale_encoder(e_base[tr], geom[tr], labels[tr], cfg=cfg)
            emb = encode_scale_aware(m, e_base, geom, gm, gs)
            for qi in te:
                rm = ranking_metrics_for_query(emb[tr] @ emb[qi], labels[tr], int(labels[qi]), diams[tr], float(diams[qi]))
                p5s[qi], scs[qi], aps[qi], probs[qi] = rm["p5"], rm["sizeControlledP5"], rm["ap20"], rm["top5HighProb"]
        row = {
            "p5": float(np.nanmean(p5s)),
            "macroP5": 0.5 * (float(np.nanmean(p5s[high_m])) + float(np.nanmean(p5s[low_m]))),
            "ap20": float(np.nanmean(aps)),
            "sizeControlledP5": float(np.nanmean(scs)),
            "riskAUC": float(roc_auc_score(labels, probs)),
        }
        part_a[f"anchor_{aw}"] = row
        print(f"anchor={aw:4.2f} | P@5={row['p5']*100:6.2f}% | MacP@5={row['macroP5']*100:6.2f}% | MAP@20={row['ap20']*100:6.2f}% | SizeCtrl={row['sizeControlledP5']*100:6.2f}% | AUC={row['riskAUC']:.4f}", flush=True)

    # --- PART B: Module 1 Architecture & Objective Ablation ---
    print("\n=== PART B: Module 1 Architecture & Objective Ablation (0% Text) ===", flush=True)
    part_b = {}
    for vname, kind in [
        ("supcon_film_residual", "supcon_film"),
        ("supcon_concat_mlp", "concat"),
        ("film_only_no_residual", "film"),
        ("gram_distill_only", "gram_only"),
        ("scale_vis_v2_gram_nca", "gram_nca"),
    ]:
        p5s, scs, probs = np.zeros(n), np.zeros(n), np.zeros(n)
        for fold in range(5):
            vf = (fold + 1) % 5
            tr = np.where((folds != fold) & (folds != vf))[0]
            te = np.where(folds == fold)[0]
            if kind == "concat":
                m, gm, gs = train_variant(ConcatOnlyHead, e_base[tr], geom[tr], labels[tr], balanced=True, seed=42 + fold)
                emb = encode_scale_aware(m, e_base, geom, gm, gs)
            elif kind == "film":
                m, gm, gs = train_variant(FilmOnlyHead, e_base[tr], geom[tr], labels[tr], balanced=True, seed=42 + fold)
                emb = encode_scale_aware(m, e_base, geom, gm, gs)
            elif kind == "supcon_film":
                cfg = ScaleEncoderConfig(visual_dim=1024, geom_dim=10, use_film=True, loss_mode="supcon", dropout=0.30, temperature=0.30, anchor_weight=2.0, variance_weight=0.10, lr=1e-3, weight_decay=5e-3, epochs=35, batch_size=128, seed=42 + fold)
                m, gm, gs = train_scale_encoder(e_base[tr], geom[tr], labels[tr], cfg=cfg)
                emb = encode_scale_aware(m, e_base, geom, gm, gs)
            elif kind == "gram_only":
                cfg = ScaleEncoderConfig(visual_dim=1024, geom_dim=10, loss_mode="gram_nca", nca_weight=0.0, seed=42 + fold)
                m, gm, gs = train_scale_encoder(e_base[tr], geom[tr], labels[tr], cfg=cfg)
                emb = encode_scale_aware(m, e_base, geom, gm, gs)
            else:
                cfg = ScaleEncoderConfig(visual_dim=1024, geom_dim=10, loss_mode="gram_nca", seed=42 + fold)
                m, gm, gs = train_scale_encoder(e_base[tr], geom[tr], labels[tr], cfg=cfg)
                emb = encode_scale_aware(m, e_base, geom, gm, gs)
            for qi in te:
                rm = ranking_metrics_for_query(emb[tr] @ emb[qi], labels[tr], int(labels[qi]), diams[tr], float(diams[qi]))
                p5s[qi], scs[qi], probs[qi] = rm["p5"], rm["sizeControlledP5"], rm["top5HighProb"]
        row = {
            "p5": float(np.nanmean(p5s)),
            "macroP5": 0.5 * (float(np.nanmean(p5s[high_m])) + float(np.nanmean(p5s[low_m]))),
            "highP5": float(np.nanmean(p5s[high_m])),
            "sizeControlledP5": float(np.nanmean(scs)),
            "riskAUC": float(roc_auc_score(labels, probs)),
        }
        part_b[vname] = row
        print(f"{vname:26s} | P@5={row['p5']*100:6.2f}% | MacP@5={row['macroP5']*100:6.2f}% | HighP5={row['highP5']*100:6.2f}% | SizeCtrl={row['sizeControlledP5']*100:6.2f}% | AUC={row['riskAUC']:.4f}", flush=True)

    # --- PART C & D: Module 2 Fusion Ablation + Module 3 Uncertainty Signal Ablation ---
    print("\n=== PART C & D: Module 2 Fusion & Module 3 Gate Signal Ablations ===", flush=True)
    fus_variants = ("equal_weights", "no_modality_dropout", "full_mn_gate_fusion")
    fus_p5 = {v: {r: np.zeros(n) for r in (0.0, 0.5, 1.0)} for v in fus_variants}

    gate_variants = ("legacy_heuristic", "rbo_only", "margins_only", "dispersion_only", "ood_only", "full_6d_calibrated")
    gate_risks = {g: np.zeros(n) for g in gate_variants}
    oof_err = np.zeros(n)

    for fold in range(5):
        vf = (fold + 1) % 5
        tr = np.where((folds != fold) & (folds != vf))[0]
        va = np.where(folds == vf)[0]
        te = np.where(folds == fold)[0]

        cfg = ScaleEncoderConfig(visual_dim=1024, geom_dim=10, seed=42 + fold)
        m_sc, gm, gs = train_scale_encoder(e_base[tr], geom[tr], labels[tr], cfg=cfg)
        e_sc = encode_scale_aware(m_sc, e_base, geom, gm, gs)

        pos_r = float(labels[va].mean())
        wp, wn = 0.5 / max(pos_r, 1e-3), 0.5 / max(1.0 - pos_r, 1e-3)
        val_items = []
        gal_high = (labels[tr] == 1).astype(np.float32)
        for qi in va:
            z, av, qs, _ = build_channel_matrix(qi, tr, e_sc, e_base, geom, diams, attrs)
            val_items.append({"scores": z, "avail": av, "query_state": qs, "relevance": (labels[tr] == labels[qi]).astype(np.float32), "gallery_high": gal_high, "query_label": int(labels[qi]), "query_weight": wp if labels[qi] == 1 else wn})

        fm_nodrop, m1, s1 = train_mn_fusion(val_items, FusionConfig(num_channels=5, query_state_dim=6, modality_dropout_max=0.0, mandatory_channels=(0, 1, 2), attr_channel_idx=4, attr_state_idx=5, seed=42 + fold))
        fm_full, m2, s2 = train_mn_fusion(val_items, FusionConfig(num_channels=5, query_state_dim=6, modality_dropout_max=0.75, mandatory_channels=(0, 1, 2), attr_channel_idx=4, attr_state_idx=5, seed=42 + fold))

        # Fit single-signal & full 6-D gates on val split
        u_v, e_v = [], []
        for qi, it in zip(va, val_items):
            fv, _ = predict_mn_fusion(fm_full, it["scores"], it["avail"], it["query_state"], m2, s2)
            ord_f = np.argsort(-fv, kind="stable")
            mv = ranking_metrics_for_query(fv, labels[tr], int(labels[qi]), diams[tr], float(diams[qi]))
            ch_r = {
                "visual": [case_ids[int(tr[j])] for j in np.argsort(-it["scores"][:, 0], kind="stable")[:10]],
                "base": [case_ids[int(tr[j])] for j in np.argsort(-it["scores"][:, 1], kind="stable")[:10]],
                "geom": [case_ids[int(tr[j])] for j in np.argsort(-it["scores"][:, 2], kind="stable")[:10]],
                "attr": [case_ids[int(tr[j])] for j in np.argsort(-it["scores"][:, 4], kind="stable")[:10]] if it["avail"][:, 4].sum() > 0 else [],
            }
            u_v.append(extract_uncertainty_features(fv, ch_r, e_sc[tr[ord_f[:5]]], float(np.max(e_sc[tr] @ e_sc[qi])), int(np.sum(it["avail"].mean(axis=0) > 0.1)), 5))
            e_v.append(mv["error"])
        u_val = np.stack(u_v, axis=0)
        e_val = np.asarray(e_v, dtype=np.float64)

        g_models = {
            "rbo_only": (CalibratedEvidenceGate(2.0).fit(u_val[:, [0]], e_val), [0]),
            "margins_only": (CalibratedEvidenceGate(2.0).fit(u_val[:, [1, 2]], e_val), [1, 2]),
            "dispersion_only": (CalibratedEvidenceGate(2.0).fit(u_val[:, [3]], e_val), [3]),
            "ood_only": (CalibratedEvidenceGate(2.0).fit(u_val[:, [4]], e_val), [4]),
            "full_6d_calibrated": (CalibratedEvidenceGate(2.0).fit(u_val, e_val), [0, 1, 2, 3, 4, 5]),
        }

        for qi in te:
            for rate in (0.0, 0.5, 1.0):
                rng_m = np.random.default_rng(42000 + qi * 17 + int(rate * 100))
                zm, avm, qsm, rawm = build_channel_matrix(qi, tr, e_sc, e_base, geom, diams, attrs, attr_drop_rate=rate, rng=rng_m)
                s_eq = (zm * avm).sum(axis=1) / np.maximum(avm.sum(axis=1), 1e-8)
                s_nd, _ = predict_mn_fusion(fm_nodrop, zm, avm, qsm, m1, s1)
                s_fl, _ = predict_mn_fusion(fm_full, zm, avm, qsm, m2, s2)
                for vn, sv in (("equal_weights", s_eq), ("no_modality_dropout", s_nd), ("full_mn_gate_fusion", s_fl)):
                    fus_p5[vn][rate][qi] = ranking_metrics_for_query(sv, labels[tr], int(labels[qi]), diams[tr], float(diams[qi]))["p5"]

                if rate == 0.0:
                    ord_f = np.argsort(-s_fl, kind="stable")
                    ch_r = {
                        "visual": [case_ids[int(tr[j])] for j in np.argsort(-zm[:, 0], kind="stable")[:10]],
                        "base": [case_ids[int(tr[j])] for j in np.argsort(-zm[:, 1], kind="stable")[:10]],
                        "geom": [case_ids[int(tr[j])] for j in np.argsort(-zm[:, 2], kind="stable")[:10]],
                        "attr": [case_ids[int(tr[j])] for j in np.argsort(-zm[:, 4], kind="stable")[:10]] if avm[:, 4].sum() > 0 else [],
                    }
                    top_s = float(np.max(rawm["scale_vis"]))
                    ut = extract_uncertainty_features(s_fl, ch_r, e_sc[tr[ord_f[:5]]], top_s, int(np.sum(avm.mean(axis=0) > 0.1)), 5)
                    oof_err[qi] = 1.0 if fus_p5["full_mn_gate_fusion"][0.0][qi] < 0.6 else 0.0
                    gate_risks["legacy_heuristic"][qi] = heuristic_old_risk(s_fl, ch_r, top_s)
                    for gname, (gm_obj, cols) in g_models.items():
                        gate_risks[gname][qi] = float(gm_obj.predict_risk(ut[cols].reshape(1, -1))[0])

    part_c = {}
    for vn in fus_variants:
        part_c[vn] = {f"drop_{int(r*100)}pct": float(np.nanmean(fus_p5[vn][r])) for r in (0.0, 0.5, 1.0)}
        print(f"Fusion {vn:22s} | drop0={part_c[vn]['drop_0pct']*100:6.2f}% | drop50={part_c[vn]['drop_50pct']*100:6.2f}% | drop100={part_c[vn]['drop_100pct']*100:6.2f}%", flush=True)

    part_d = {}
    print("", flush=True)
    for gn in gate_variants:
        ev = evaluate_selective_prediction(gate_risks[gn], oof_err)
        part_d[gn] = ev
        print(f"Gate   {gn:22s} | AURC={ev['aurc']:.4f} | E-AURC={ev['eAurc']:.4f} | ECE={ev['ece']:.4f} | Acc@70%={ev['atCoverage']['cov_70']['selectiveAccuracy']*100:6.2f}% | Acc@80%={ev['atCoverage']['cov_80']['selectiveAccuracy']*100:6.2f}%", flush=True)

    report = {
        "schema": "jbhi-component-ablations-v1",
        "elapsedSeconds": round(time.time() - t0, 2),
        "partA_anchorSensitivity": part_a,
        "partB_module1Architecture": part_b,
        "partC_module2Fusion": part_c,
        "partD_module3GateSignals": part_d,
    }
    rpath = out_dir / "component_ablations_report.json"
    rpath.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"\nSaved component ablations report to: {rpath}")


if __name__ == "__main__":
    main()
