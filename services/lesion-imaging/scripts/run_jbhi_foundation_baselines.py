#!/usr/bin/env python3
"""Exp 7: Head-to-Head Foundation Model & Strong Baseline Comparison + Backbone-Agnostic SCALE-Gate Verification.

Evaluates on the exact same 5-fold patient-disjoint CV over 514 real-3D-CT rated nodules (233 patients):
  1. RAD-DINO (Microsoft ViT-B/14, fit-512 & fixed-FOV 32/64mm) - real CUDA encoding
  2. MedImageInsight (fit-512 & fixed-FOV 32/64mm)
  3. Low-Rank EncoderAdapter (per-fold leak-free linear metric projection on MedImageInsight)
  4. Linear Logistic Fusion (per-fold leak-free logistic scorer)
  5. Static RRF (v4) & Static Masked Z-Score
  6. Backbone-Agnostic Check: SCALE-Vis applied to RAD-DINO vs SCALE-Vis applied to MedImageInsight
  7. Full SCALE-Gate (Zero-Attr & Full)
"""
from __future__ import annotations

import base64
import io
import json
import time
from pathlib import Path

import numpy as np
import torch
from PIL import Image
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import roc_auc_score
from transformers import AutoImageProcessor, AutoModel

from lesion.algorithms import crops, fov_crops
from lesion.dicom import build_volume, read_series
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
from lesion.models import spacing_from_affine
from scripts.compare_crop_pipelines import diameter
from scripts.evaluate_sr_proxy_ranking import group, rating
from scripts.run_jbhi_benchmark import (
    ATTR_FIELDS,
    attr_similarity,
    make_patient_folds,
    patient_paired_bootstrap,
    ranking_metrics_for_query,
    static_rrf_score,
)
from scripts.train_encoder_adapter import _annotation


def _decode_png_url(url: str) -> Image.Image:
    raw = base64.b64decode(url.split(",", 1)[1])
    return Image.open(io.BytesIO(raw)).convert("RGB")


def extract_raddino_embeddings(
    records: list[dict],
    ct_root: Path,
    model_dir: Path,
    cache_dir: Path,
) -> tuple[np.ndarray, np.ndarray]:
    fit_p = cache_dir / "raddino_fit512.npy"
    fov_p = cache_dir / "raddino_fov32_64.npy"
    if fit_p.is_file() and fov_p.is_file():
        e_f, e_v = np.load(fit_p), np.load(fov_p)
        if len(e_f) == len(records) and len(e_v) == len(records):
            print(f"Loaded cached RAD-DINO embeddings ({len(records)} nodules) from {cache_dir}", flush=True)
            return e_f, e_v

    dev = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    processor = AutoImageProcessor.from_pretrained(str(model_dir), local_files_only=True)
    model = AutoModel.from_pretrained(str(model_dir), local_files_only=True).to(dev).eval()
    print(f"Loaded local RAD-DINO on {dev} from {model_dir}", flush=True)

    @torch.no_grad()
    def encode_views(view_rows: list[dict]) -> np.ndarray:
        t_imgs = [_decode_png_url(r["tight"]) for r in view_rows]
        c_imgs = [_decode_png_url(r["context"]) for r in view_rows]
        inp = processor(images=t_imgs + c_imgs, return_tensors="pt").to(dev)
        with torch.autocast("cuda", dtype=torch.float16, enabled=dev.type == "cuda"):
            out = model(**inp)
        feats = out.pooler_output if getattr(out, "pooler_output", None) is not None else out.last_hidden_state[:, 0]
        feats = feats.float().cpu().numpy()
        feats = feats / np.maximum(np.linalg.norm(feats, axis=1, keepdims=True), 1e-8)
        k = len(t_imgs)
        fused_slices = 0.6 * feats[:k] + 0.4 * feats[k:]
        fused_slices = fused_slices / np.maximum(np.linalg.norm(fused_slices, axis=1, keepdims=True), 1e-8)
        vec = fused_slices.mean(axis=0)
        return (vec / max(float(np.linalg.norm(vec)), 1e-8)).astype(np.float32)

    by_pat: dict[str, list[tuple[int, dict]]] = {}
    for i, r in enumerate(records):
        by_pat.setdefault(r["subjectId"], []).append((i, r))

    fit_arr = np.zeros((len(records), 768), dtype=np.float32)
    fov_arr = np.zeros((len(records), 768), dtype=np.float32)
    t0 = time.time()
    pats = sorted(by_pat.keys())
    for p_idx, pat in enumerate(pats, 1):
        pat_dir = ct_root / pat
        dcm_dirs = sorted({d.parent for d in pat_dir.rglob("*.dcm")})
        dcm_files = sorted(dcm_dirs[0].glob("*.dcm"))
        groups, _ = read_series(dcm_files)
        uid = next(iter(groups.keys()))
        vol, meta = build_volume(groups[uid])
        sp = spacing_from_affine(meta["affineLps"])
        for orig_i, r in by_pat[pat]:
            box = r["box"]
            clamped = [
                max(0.0, min(float(vol.shape[0] - 1), float(box[0]))),
                max(0.0, min(float(vol.shape[1] - 1), float(box[1]))),
                max(0.0, min(float(vol.shape[2] - 1), float(box[2]))),
                max(1.0, min(float(vol.shape[0]), float(box[3]))),
                max(1.0, min(float(vol.shape[1]), float(box[4]))),
                max(1.0, min(float(vol.shape[2]), float(box[5]))),
            ]
            fit_arr[orig_i] = encode_views(crops(vol, clamped, sp))
            fov_arr[orig_i] = encode_views(fov_crops(vol, clamped, sp))
        if p_idx % 40 == 0 or p_idx == len(pats):
            print(f"RAD-DINO encoded {p_idx}/{len(pats)} patients in {time.time()-t0:.1f}s", flush=True)

    cache_dir.mkdir(parents=True, exist_ok=True)
    np.save(fit_p, fit_arr)
    np.save(fov_p, fov_arr)
    return fit_arr, fov_arr


def train_lowrank_adapter(e_train: np.ndarray, y_train: np.ndarray, rank: int = 32, seed: int = 42) -> tuple[np.ndarray, np.ndarray]:
    """Leak-free per-fold low-rank residual adapter (pure visual, zero geometry/text)."""
    torch.manual_seed(seed)
    dev = torch.device("cuda" if torch.cuda.is_available() else "cpu")
    x = torch.from_numpy(e_train.astype(np.float32)).to(dev)
    y = torch.from_numpy(y_train.astype(np.int64)).to(dev)
    d = x.shape[1]
    left = torch.nn.Parameter(torch.zeros(d, rank, device=dev))
    right = torch.nn.Parameter(torch.randn(rank, d, device=dev) * 0.02)
    opt = torch.optim.AdamW([left, right], lr=3e-3, weight_decay=1e-2)
    for _ in range(45):
        z = torch.nn.functional.normalize(x + 0.3 * (x @ right.T) @ left.T, dim=-1)
        sim = (z @ z.T) / 0.25
        eye = torch.eye(len(x), dtype=torch.bool, device=dev)
        sim = sim.masked_fill(eye, -1e9)
        pos = (y[:, None] == y[None, :]) & (~eye)
        logp = sim - torch.logsumexp(sim, dim=1, keepdim=True)
        loss_con = -(logp * pos.float()).sum(dim=1).div(pos.float().sum(dim=1).clamp(min=1.0)).mean()
        loss_anc = (1.0 - (z * x).sum(dim=-1)).mean()
        loss = loss_con + 1.0 * loss_anc
        opt.zero_grad()
        loss.backward()
        opt.step()
    return left.detach().cpu().numpy(), right.detach().cpu().numpy()


def apply_lowrank_adapter(e: np.ndarray, left: np.ndarray, right: np.ndarray) -> np.ndarray:
    out = e + 0.3 * (e @ right.T) @ left.T
    return (out / np.maximum(np.linalg.norm(out, axis=1, keepdims=True), 1e-8)).astype(np.float32)


def main() -> None:
    t0 = time.time()
    base = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion")
    cache_3d = base / "artifacts/jbhi-3d-dualfov-physics-300/cache"
    out_dir = base / "artifacts/jbhi-foundation-baselines-v1"
    out_dir.mkdir(parents=True, exist_ok=True)

    all_recs = json.loads((cache_3d / "extracted_records.json").read_text(encoding="utf-8"))
    all_mii_fit = np.load(cache_3d / "e_fit512.npy")
    all_mii_fov = np.load(cache_3d / "e_fov32_64.npy")
    all_g10 = np.load(cache_3d / "geom10.npy")
    all_p6 = np.load(cache_3d / "phys6.npy")
    all_rad_fit, all_rad_fov = extract_raddino_embeddings(
        all_recs,
        base / "datasets/aic-datasets/lidc-idri-ct-300",
        base / "artifacts/rad-dino-research-model",
        out_dir / "cache",
    )

    keep, lbls = [], []
    for i, r in enumerate(all_recs):
        g = group(rating(r))
        if g in ("low", "high"):
            keep.append(i)
            lbls.append(1 if g == "high" else 0)

    recs = [all_recs[i] for i in keep]
    mii_fit, mii_fov = all_mii_fit[keep], all_mii_fov[keep]
    rad_fit, rad_fov = all_rad_fit[keep], all_rad_fov[keep]
    g16 = np.concatenate([all_g10[keep], all_p6[keep]], axis=1).astype(np.float32)
    labels = np.asarray(lbls, dtype=np.int64)
    subjects = [r["subjectId"] for r in recs]
    diams = np.asarray([float(diameter(r) or np.nan) for r in recs], dtype=np.float32)
    attrs = [_annotation(r) for r in recs]

    n = len(recs)
    folds = make_patient_folds(subjects, labels, n_folds=5, seed=42)

    methods = [
        "raddino_fit512",
        "raddino_fov32_64",
        "raddino_plus_scale_vis",
        "medimageinsight_fit512",
        "medimageinsight_fov32_64",
        "mii_lowrank_adapter",
        "linear_logistic_fusion",
        "static_rrf_v4",
        "static_masked_zscore",
        "mii_plus_scale_vis",
        "scale_gate_zero_attr",
        "scale_gate_full",
    ]
    oof = {m: {k: np.full(n, np.nan) for k in ("p5", "ndcg5", "ap20", "sizeControlledP5", "top5HighProb")} for m in methods}

    for fold in range(5):
        val_f = (fold + 1) % 5
        te, va = np.where(folds == fold)[0], np.where(folds == val_f)[0]
        tr = np.where((folds != fold) & (folds != val_f))[0]

        gm = g16[tr].mean(axis=0); gs = g16[tr].std(axis=0); gs[gs < 1e-6] = 1.0
        g16n = ((g16 - gm) / gs).astype(np.float32)

        # 1. Leak-free Low-Rank EncoderAdapter on MedImageInsight
        l_mat, r_mat = train_lowrank_adapter(mii_fit[tr], labels[tr], rank=32, seed=42 + fold)
        mii_adap = apply_lowrank_adapter(mii_fit, l_mat, r_mat)

        # 2. Backbone-agnostic Module 1: SCALE-Vis on RAD-DINO (768-D)
        cfg_rad = ScaleEncoderConfig(visual_dim=768, geom_dim=16, aux_visual_dim=0, seed=42 + fold)
        m_rad, rgm, rgs = train_scale_encoder(rad_fit[tr], g16[tr], labels[tr], cfg=cfg_rad)
        rad_sc = encode_scale_aware(m_rad, rad_fit, g16, rgm, rgs)

        # 3. Module 1: SCALE-Vis on MedImageInsight (1024-D)
        cfg_mii = ScaleEncoderConfig(visual_dim=1024, geom_dim=16, aux_visual_dim=0, seed=42 + fold)
        m_mii, mgm, mgs = train_scale_encoder(mii_fit[tr], g16[tr], labels[tr], cfg=cfg_mii)
        mii_sc = encode_scale_aware(m_mii, mii_fit, g16, mgm, mgs)

        def build_ch(qi):
            s0 = mii_sc[tr] @ mii_sc[qi]
            s1 = mii_fit[tr] @ mii_fit[qi]
            s2 = mii_fov[tr] @ mii_fov[qi]
            s3 = -np.linalg.norm(g16n[tr] - g16n[qi][None, :], axis=1)
            s4 = -np.abs(diams[tr] - diams[qi])
            s5, a5 = attr_similarity(attrs[qi], [attrs[int(j)] for j in tr], active_fields=ATTR_FIELDS)
            raw = np.stack([s0, s1, s2, s3, s4, s5], axis=1).astype(np.float32)
            av = np.ones_like(raw)
            av[:, 5] = a5
            z = masked_channel_zscore(raw, av)
            t2 = np.partition(s0, -2)[-2:]
            qs = np.asarray([float(np.max(s0)), float(t2[-1] - t2[-2]), float(np.max(s2)), float(g16n[qi, 4]), float(g16n[qi, 11]), float(a5.mean())], dtype=np.float32)
            return z, av, qs, raw

        # 4. Train Linear Logistic Fusion & MN-GateFusion on val split
        pos_r = float(labels[va].mean())
        wp, wn = 0.5 / max(pos_r, 1e-3), 0.5 / max(1.0 - pos_r, 1e-3)
        val_items, lr_X, lr_y = [], [], []
        gal_high = (labels[tr] == 1).astype(np.float32)
        for qi in va:
            z, av, qs, raw = build_ch(qi)
            rel = (labels[tr] == labels[qi]).astype(np.float32)
            val_items.append(
                {
                    "scores": z,
                    "avail": av,
                    "query_state": qs,
                    "relevance": rel,
                    "gallery_high": gal_high,
                    "query_label": int(labels[qi]),
                    "query_weight": wp if labels[qi] == 1 else wn,
                }
            )
            # Top-50 pool for logistic fusion training (matching train_learned_fusion.py)
            pool = np.argsort(-raw[:, 1], kind="stable")[:50]
            lr_X.append(z[pool][:, [1, 4, 5]])  # base_vis, size_mm, attr
            lr_y.append(rel[pool])

        clf = LogisticRegression(C=0.5, class_weight="balanced", max_iter=500)
        clf.fit(np.concatenate(lr_X, axis=0), np.concatenate(lr_y, axis=0).astype(int))

        f_cfg = FusionConfig(
            num_channels=6, query_state_dim=6, mandatory_channels=(0, 1, 2, 3),
            attr_channel_idx=5, attr_state_idx=5, seed=42 + fold,
        )
        f_model, fm, fs = train_mn_fusion(val_items, f_cfg)

        for qi in te:
            z, av, qs, raw = build_ch(qi)
            s_full, _ = predict_mn_fusion(f_model, z, av, qs, fm, fs)
            av0 = av.copy(); av0[:, 5] = 0.0; qs0 = qs.copy(); qs0[5] = 0.0
            s_noattr, _ = predict_mn_fusion(f_model, z, av0, qs0, fm, fs)

            s_lr = clf.decision_function(z[:, [1, 4, 5]])
            s_rrf = static_rrf_score({"base_vis": raw[:, 1], "size_mm": raw[:, 4], "attributes": raw[:, 5]}, np.stack([av[:, 0], av[:, 1], av[:, 2], av[:, 4], av[:, 5]], axis=1))
            s_stat_z = (z[:, 1] + 0.5 * z[:, 5] * av[:, 5] + 0.25 * z[:, 4] * av[:, 4]) / np.maximum(1.0 + 0.5 * av[:, 5] + 0.25 * av[:, 4], 1e-8)

            s_map = {
                "raddino_fit512": rad_fit[tr] @ rad_fit[qi],
                "raddino_fov32_64": rad_fov[tr] @ rad_fov[qi],
                "raddino_plus_scale_vis": rad_sc[tr] @ rad_sc[qi],
                "medimageinsight_fit512": raw[:, 1],
                "medimageinsight_fov32_64": raw[:, 2],
                "mii_lowrank_adapter": mii_adap[tr] @ mii_adap[qi],
                "linear_logistic_fusion": s_lr,
                "static_rrf_v4": s_rrf,
                "static_masked_zscore": s_stat_z,
                "mii_plus_scale_vis": raw[:, 0],
                "scale_gate_zero_attr": s_noattr,
                "scale_gate_full": s_full,
            }
            for mn, sv in s_map.items():
                rm = ranking_metrics_for_query(sv, labels[tr], int(labels[qi]), diams[tr], float(diams[qi]))
                for k in oof[mn]:
                    oof[mn][k][qi] = rm[k]

    high_m, low_m = labels == 1, labels == 0
    summary = {}
    print("\n================ EXP 7: HEAD-TO-HEAD FOUNDATION MODELS & STRONG BASELINES (5-FOLD CV, N=514) ================")
    print(f"{'Method':28s} | {'P@5':>7s} | {'MacP@5':>7s} | {'HighP5':>7s} | {'nDCG@5':>7s} | {'MAP@20':>7s} | {'SizeCtrlP5':>10s} | {'RiskAUC':>7s}")
    print("-" * 104)
    for mn in methods:
        p5_h = float(np.nanmean(oof[mn]["p5"][high_m]))
        p5_l = float(np.nanmean(oof[mn]["p5"][low_m]))
        row = {
            "p5": float(np.nanmean(oof[mn]["p5"])),
            "macroP5": 0.5 * (p5_h + p5_l),
            "p5High": p5_h,
            "ndcg5": float(np.nanmean(oof[mn]["ndcg5"])),
            "ap20": float(np.nanmean(oof[mn]["ap20"])),
            "sizeControlledP5": float(np.nanmean(oof[mn]["sizeControlledP5"])),
            "riskAUC": float(roc_auc_score(labels, oof[mn]["top5HighProb"])),
        }
        summary[mn] = row
        print(
            f"{mn:28s} | {row['p5']*100:6.2f}% | {row['macroP5']*100:6.2f}% | {row['p5High']*100:6.2f}% | "
            f"{row['ndcg5']*100:6.2f}% | {row['ap20']*100:6.2f}% | {row['sizeControlledP5']*100:9.2f}% | {row['riskAUC']:7.4f}"
        )

    sigs = {}
    print("\n================ BACKBONE-AGNOSTIC & STRONG BASELINE SIGNIFICANCE ================")
    for a, b in [
        ("raddino_plus_scale_vis", "raddino_fit512"),
        ("mii_plus_scale_vis", "medimageinsight_fit512"),
        ("mii_plus_scale_vis", "mii_lowrank_adapter"),
        ("scale_gate_full", "raddino_fit512"),
        ("scale_gate_full", "medimageinsight_fit512"),
        ("scale_gate_full", "linear_logistic_fusion"),
        ("scale_gate_full", "static_rrf_v4"),
    ]:
        pb = patient_paired_bootstrap(oof[a]["p5"], oof[b]["p5"], subjects)
        sigs[f"{a}_vs_{b}"] = pb
        print(f"{a:24s} vs {b:24s} | dP@5={pb['diff']*100:+5.2f}pp CI=[{pb['ci95'][0]*100:+.2f},{pb['ci95'][1]*100:+.2f}] p={pb['pValue']:.4f}")

    report = {
        "schema": "jbhi-foundation-baselines-v1",
        "nNodules": n,
        "nPatients": len(set(subjects)),
        "elapsedSeconds": round(time.time() - t0, 2),
        "summary": summary,
        "significance": sigs,
    }
    rpath = out_dir / "foundation_baselines_report.json"
    rpath.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"Saved report to: {rpath}")


if __name__ == "__main__":
    main()
