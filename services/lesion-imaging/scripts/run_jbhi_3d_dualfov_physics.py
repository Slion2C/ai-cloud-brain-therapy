#!/usr/bin/env python3
"""Exp 1b + Exp 5: Real 3D CT Dual-FOV (fit-512 + fixed 32/64mm FOV) & 16-D 3D HU/Pleura Physics SCALE-Gate Benchmark.

Extracts real 3D CT HU intensity & pleural proximity physics + dual-FOV MedImageInsight embeddings on CUDA GPU
across all 773 staged nodules from the 300 real 3D CT DICOM scans (lidc-idri-ct-300), then runs strict
patient-disjoint 5-fold CV comparing fit-512 vs fixed-FOV vs Dual-FOV vs 16-D 3D Physics vs SCALE-Gate-3D.
"""
from __future__ import annotations

import argparse
import json
import time
import zipfile
from pathlib import Path

import numpy as np
import pydicom
import SimpleITK as sitk
from sklearn.metrics import roc_auc_score

from lesion.algorithms import crops, fov_crops
from lesion.dicom import build_volume, read_series
from lesion.jbhi.calibrated_gate import (
    CalibratedEvidenceGate,
    evaluate_selective_prediction,
    extract_uncertainty_features,
)
from lesion.jbhi.geometry import (
    extract_box_geometry,
    extract_volume_physics,
    physical_scale_similarity,
)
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
from lesion.models import ImageEncoder, spacing_from_affine
from scripts.compare_crop_pipelines import diameter
from scripts.evaluate_sr_proxy_ranking import group, rating
from scripts.run_jbhi_benchmark import (
    ATTR_FIELDS,
    attr_similarity,
    heuristic_old_risk,
    make_patient_folds,
    patient_paired_bootstrap,
    ranking_metrics_for_query,
)
from scripts.train_encoder_adapter import _annotation


def load_aligned_lung_mask(mhd_path: Path, vol_shape: tuple[int, int, int], affine_lps: list[list[float]]) -> np.ndarray:
    img = sitk.ReadImage(str(mhd_path))
    aff = np.asarray(affine_lps, dtype=np.float64)
    spacing = np.linalg.norm(aff[:3, :3], axis=0)
    direction_mat = aff[:3, :3] / spacing[None, :]
    origin = aff[:3, 3]
    ref = sitk.Image(int(vol_shape[0]), int(vol_shape[1]), int(vol_shape[2]), sitk.sitkUInt8)
    ref.SetSpacing(tuple(float(s) for s in spacing))
    ref.SetOrigin(tuple(float(o) for o in origin))
    ref.SetDirection(tuple(float(v) for v in direction_mat.reshape(-1)))
    resampler = sitk.ResampleImageFilter()
    resampler.SetReferenceImage(ref)
    resampler.SetInterpolator(sitk.sitkNearestNeighbor)
    resampler.SetDefaultPixelValue(0)
    aligned = resampler.Execute(img)
    return sitk.GetArrayFromImage(aligned).transpose(2, 1, 0) > 0


def extract_features_from_real_ct(
    manifest_path: Path,
    ct_root: Path,
    seg_dir: Path,
    cache_dir: Path,
) -> tuple[list[dict], np.ndarray, np.ndarray, np.ndarray, np.ndarray]:
    fit_path = cache_dir / "e_fit512.npy"
    fov_path = cache_dir / "e_fov32_64.npy"
    g10_path = cache_dir / "geom10.npy"
    p6_path = cache_dir / "phys6.npy"
    rec_path = cache_dir / "extracted_records.json"
    if all(p.is_file() for p in (fit_path, fov_path, g10_path, p6_path, rec_path)):
        print(f"Loaded cached 3D Dual-FOV & HU physics features from {cache_dir}", flush=True)
        return (
            json.loads(rec_path.read_text(encoding="utf-8")),
            np.load(fit_path),
            np.load(fov_path),
            np.load(g10_path),
            np.load(p6_path),
        )

    rows = json.loads(manifest_path.read_text(encoding="utf-8"))
    by_pat: dict[str, list[dict]] = {}
    for r in rows:
        by_pat.setdefault(r["subjectId"], []).append(r)

    seg_mhds = {p.stem: p for p in seg_dir.glob("*.mhd")} if seg_dir.is_dir() else {}

    out_records: list[dict] = []
    fit_vecs: list[np.ndarray] = []
    fov_vecs: list[np.ndarray] = []
    g10_list: list[np.ndarray] = []
    p6_list: list[np.ndarray] = []

    t0 = time.time()
    pats = sorted(by_pat.keys())
    with ImageEncoder() as encoder:
        for p_idx, pat in enumerate(pats, 1):
            pat_dir = ct_root / pat
            if not pat_dir.is_dir():
                continue
            dcm_dirs = sorted({d.parent for d in pat_dir.rglob("*.dcm")})
            if not dcm_dirs:
                continue
            # Pick the series matching the staged nodule geometry/CT folder
            dcm_files = sorted(dcm_dirs[0].glob("*.dcm"))
            try:
                groups, _ = read_series(dcm_files)
                uid = next(iter(groups.keys()))
                volume, meta = build_volume(groups[uid])
                affine = meta["affineLps"]
                spacing = spacing_from_affine(affine)
                lmask = load_aligned_lung_mask(seg_mhds[uid], volume.shape, affine) if uid in seg_mhds else None
            except Exception as exc:
                print(f"[SKIP PAT] {pat}: {exc}", flush=True)
                continue

            for r in by_pat[pat]:
                box = r.get("box")
                if not box or len(box) != 6:
                    continue
                try:
                    # Clamp box strictly inside volume bounds just in case
                    clamped = [
                        max(0.0, min(float(volume.shape[0] - 1), float(box[0]))),
                        max(0.0, min(float(volume.shape[1] - 1), float(box[1]))),
                        max(0.0, min(float(volume.shape[2] - 1), float(box[2]))),
                        max(1.0, min(float(volume.shape[0]), float(box[3]))),
                        max(1.0, min(float(volume.shape[1]), float(box[4]))),
                        max(1.0, min(float(volume.shape[2]), float(box[5]))),
                    ]
                    if any(clamped[i] >= clamped[i + 3] for i in range(3)):
                        continue
                    c_fit = crops(volume, clamped, spacing)
                    c_fov = fov_crops(volume, clamped, spacing)
                    v_fit = encoder.encode_lesion(c_fit)
                    v_fov = encoder.encode_lesion(c_fov)
                    g10 = extract_box_geometry(
                        clamped, spacing, voxel_count=(r.get("selectedAnnotation") or {}).get("voxelCount")
                    )
                    p6 = extract_volume_physics(volume, clamped, spacing, lung_mask=lmask)
                    out_records.append(r)
                    fit_vecs.append(v_fit)
                    fov_vecs.append(v_fov)
                    g10_list.append(g10)
                    p6_list.append(p6)
                except Exception as exc:
                    print(f"[SKIP NODULE] {r.get('caseId')}: {exc}", flush=True)
                    continue

            if p_idx % 25 == 0 or p_idx == len(pats):
                print(
                    f"Encoded {p_idx}/{len(pats)} patients -> {len(out_records)} nodules in {time.time()-t0:.1f}s",
                    flush=True,
                )

    e_fit = np.stack(fit_vecs, axis=0).astype(np.float32)
    e_fov = np.stack(fov_vecs, axis=0).astype(np.float32)
    g10_arr = np.stack(g10_list, axis=0).astype(np.float32)
    p6_arr = np.stack(p6_list, axis=0).astype(np.float32)

    cache_dir.mkdir(parents=True, exist_ok=True)
    np.save(fit_path, e_fit)
    np.save(fov_path, e_fov)
    np.save(g10_path, g10_arr)
    np.save(p6_path, p6_arr)
    rec_path.write_text(json.dumps(out_records, ensure_ascii=False), encoding="utf-8")
    print(f"Saved 3D Dual-FOV & HU physics pack ({len(out_records)} nodules) to {cache_dir}", flush=True)
    return out_records, e_fit, e_fov, g10_arr, p6_arr


def build_3d_channels(
    qi: int,
    gallery_idx: np.ndarray,
    e_scale3d: np.ndarray,
    e_fit: np.ndarray,
    e_fov: np.ndarray,
    geom16: np.ndarray,
    diams: np.ndarray,
    attrs: list[dict],
    attr_drop_rate: float = 0.0,
    rng: np.random.Generator | None = None,
) -> tuple[np.ndarray, np.ndarray, np.ndarray, dict[str, np.ndarray]]:
    """Build 6-channel similarity matrix: [scale3d, fit512, fov32_64, phys16, size_mm, attributes]."""
    n_gal = len(gallery_idx)
    raw = np.zeros((n_gal, 6), dtype=np.float32)
    avail = np.zeros((n_gal, 6), dtype=np.float32)

    s_sc3d = e_scale3d[gallery_idx] @ e_scale3d[qi]
    s_fit = e_fit[gallery_idx] @ e_fit[qi]
    s_fov = e_fov[gallery_idx] @ e_fov[qi]
    # Standardized 16-D physical similarity (geometry + HU density + shell contrast + pleura)
    s_phys16 = -np.linalg.norm(geom16[gallery_idx] - geom16[qi][None, :], axis=1)

    raw[:, 0], avail[:, 0] = s_sc3d, 1.0
    raw[:, 1], avail[:, 1] = s_fit, 1.0
    raw[:, 2], avail[:, 2] = s_fov, 1.0
    raw[:, 3], avail[:, 3] = s_phys16, 1.0

    q_d = diams[qi]
    g_d = diams[gallery_idx]
    if np.isfinite(q_d) and q_d > 0:
        valid_d = np.isfinite(g_d) & (g_d > 0)
        raw[valid_d, 4] = -np.abs(g_d[valid_d] - q_d)
        avail[valid_d, 4] = 1.0

    if attr_drop_rate >= 1.0:
        active_fields: tuple[str, ...] = ()
    elif attr_drop_rate > 0.0 and rng is not None:
        active_fields = tuple(f for f in ATTR_FIELDS if rng.random() >= attr_drop_rate)
    else:
        active_fields = ATTR_FIELDS

    g_attrs = [attrs[int(j)] for j in gallery_idx]
    s_attr, a_attr = attr_similarity(attrs[qi], g_attrs, active_fields=active_fields)
    raw[:, 5], avail[:, 5] = s_attr, a_attr

    z_scores = masked_channel_zscore(raw, avail)

    top2_sc = np.partition(s_sc3d, -2)[-2:]
    q_state = np.asarray(
        [
            float(np.max(s_sc3d)),
            float(top2_sc[-1] - top2_sc[-2]),
            float(np.max(s_fov)),
            float(geom16[qi, 4]),   # log equiv diameter
            float(geom16[qi, 11]),  # core HU median
            float(geom16[qi, 15]),  # log pleura distance
            float(len(active_fields) / len(ATTR_FIELDS)),
        ],
        dtype=np.float32,
    )
    raw_d = {
        "scale3d": s_sc3d,
        "fit512": s_fit,
        "fov32_64": s_fov,
        "phys16": s_phys16,
        "size_mm": raw[:, 4],
        "attributes": s_attr,
    }
    return z_scores, avail, q_state, raw_d


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--manifest",
        default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/aic-datasets/lidc-staging-300/candidate-manifest.json",
    )
    parser.add_argument(
        "--ct-root",
        default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/aic-datasets/lidc-idri-ct-300",
    )
    parser.add_argument(
        "--luna-dir",
        default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/external/luna16",
    )
    parser.add_argument(
        "--output-dir",
        default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-3d-dualfov-physics-300",
    )
    parser.add_argument("--folds", type=int, default=5)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    t_start = time.time()
    out_dir = Path(args.output_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    luna_dir = Path(args.luna_dir)
    seg_dir = luna_dir / "seg-lungs-LUNA16"
    if not seg_dir.is_dir() and (luna_dir / "seg-lungs-LUNA16.zip").is_file():
        with zipfile.ZipFile(luna_dir / "seg-lungs-LUNA16.zip", "r") as zf:
            zf.extractall(luna_dir)

    all_records, all_fit, all_fov, all_g10, all_p6 = extract_features_from_real_ct(
        Path(args.manifest), Path(args.ct_root), seg_dir, out_dir / "cache"
    )

    # Filter to definitively rated nodules (high=1, low=0)
    keep, lbls = [], []
    for i, r in enumerate(all_records):
        g = group(rating(r))
        if g in ("low", "high"):
            keep.append(i)
            lbls.append(1 if g == "high" else 0)

    records = [all_records[i] for i in keep]
    e_fit = all_fit[keep]
    e_fov = all_fov[keep]
    g10 = all_g10[keep]
    p6 = all_p6[keep]
    g16_raw = np.concatenate([g10, p6], axis=1).astype(np.float32)
    labels = np.asarray(lbls, dtype=np.int64)
    subjects = [r["subjectId"] for r in records]
    case_ids = [r["caseId"] for r in records]
    diams = np.asarray([float(diameter(r) or np.nan) for r in records], dtype=np.float32)
    attrs = [_annotation(r) for r in records]

    # Dual-FOV normalized average visual baseline
    e_dual_raw = 0.5 * e_fit + 0.5 * e_fov
    e_dual = (e_dual_raw / np.maximum(np.linalg.norm(e_dual_raw, axis=1, keepdims=True), 1e-8)).astype(np.float32)

    n_total = len(records)
    n_pats = len(set(subjects))
    print(f"Real-CT 3D benchmark: {n_total} rated nodules from {n_pats} patients (high={int(labels.sum())}, low={int((labels==0).sum())})", flush=True)

    folds = make_patient_folds(subjects, labels, n_folds=args.folds, seed=args.seed)
    methods = [
        "v2_fit512_baseline",
        "v3_fov32_64_baseline",
        "dual_fov_avg_visual",
        "static_masked_zscore",
        "scale_vis_box10_only",
        "scale_vis_3d_dualfov_hu16",
        "scale_gate_3d_zero_attr",
        "scale_gate_3d_full",
    ]
    oof = {
        m: {k: np.full(n_total, np.nan, dtype=np.float64) for k in ("p5", "p10", "ndcg5", "ap20", "sizeControlledP5", "top5HighProb", "error")}
        for m in methods
    }
    oof_cal_risk = np.full(n_total, np.nan, dtype=np.float64)
    oof_old_risk = np.full(n_total, np.nan, dtype=np.float64)
    oof_err = np.full(n_total, np.nan, dtype=np.float64)

    for fold in range(args.folds):
        val_fold = (fold + 1) % args.folds
        test_mask = folds == fold
        val_mask = folds == val_fold
        train_mask = (~test_mask) & (~val_mask)
        train_idx = np.where(train_mask)[0]
        val_idx = np.where(val_mask)[0]
        test_idx = np.where(test_mask)[0]

        # Standardize 16-D physical features strictly on train_idx
        g16_m = g16_raw[train_idx].mean(axis=0)
        g16_s = g16_raw[train_idx].std(axis=0)
        g16_s[g16_s < 1e-6] = 1.0
        g16_norm = ((g16_raw - g16_m) / g16_s).astype(np.float32)

        # Ablation A: fit-512 + 10-D box geometry only (zero HU physics, zero FOV)
        cfg10 = ScaleEncoderConfig(
            visual_dim=e_fit.shape[1], geom_dim=10, aux_visual_dim=0, seed=args.seed + fold,
        )
        m10, gm10, gs10 = train_scale_encoder(e_fit[train_idx], g10[train_idx], labels[train_idx], cfg=cfg10)
        e_sc10 = encode_scale_aware(m10, e_fit, g10, gm10, gs10)

        # Full Module 1: Dual-FOV (e_fit + e_fov) + 16-D 3D Geometry & Real HU/Pleura Physics
        cfg3d = ScaleEncoderConfig(
            visual_dim=e_fit.shape[1], geom_dim=16, aux_visual_dim=e_fov.shape[1], seed=args.seed + fold,
        )
        m3d, gm3d, gs3d = train_scale_encoder(
            e_fit[train_idx], g16_raw[train_idx], labels[train_idx], cfg=cfg3d, e_aux_train=e_fov[train_idx]
        )
        e_sc3d = encode_scale_aware(m3d, e_fit, g16_raw, gm3d, gs3d, e_aux=e_fov)

        # Train Module 2 (MN-GateFusion) on val_idx with Dual-Pass & Cross-Query AUC calibration
        val_pos_ratio = float(labels[val_idx].mean())
        w_pos = 0.5 / max(val_pos_ratio, 1e-3)
        w_neg = 0.5 / max(1.0 - val_pos_ratio, 1e-3)
        val_items = []
        gal_high = (labels[train_idx] == 1).astype(np.float32)
        for qi in val_idx:
            z_sc, av, qs, _ = build_3d_channels(qi, train_idx, e_sc3d, e_fit, e_fov, g16_norm, diams, attrs)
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
            num_channels=6,
            query_state_dim=7,
            mandatory_channels=(0, 1, 2, 3),
            attr_channel_idx=5,
            attr_state_idx=6,
            seed=args.seed + fold,
        )
        f_model, st_mean, st_std = train_mn_fusion(val_items, f_cfg)

        # Fit Module 3 (CalibratedEvidenceGate) on val_idx
        u_val_list, e_val_list = [], []
        for qi, it in zip(val_idx, val_items):
            fused_v, _ = predict_mn_fusion(f_model, it["scores"], it["avail"], it["query_state"], st_mean, st_std)
            mv = ranking_metrics_for_query(fused_v, labels[train_idx], int(labels[qi]), diams[train_idx], float(diams[qi]))
            ord_f = np.argsort(-fused_v, kind="stable")
            ch_r = {
                "visual": [case_ids[int(train_idx[j])] for j in np.argsort(-it["scores"][:, 0], kind="stable")[:10]],
                "fov": [case_ids[int(train_idx[j])] for j in np.argsort(-it["scores"][:, 2], kind="stable")[:10]],
                "phys16": [case_ids[int(train_idx[j])] for j in np.argsort(-it["scores"][:, 3], kind="stable")[:10]],
                "attr": [case_ids[int(train_idx[j])] for j in np.argsort(-it["scores"][:, 5], kind="stable")[:10]]
                if it["avail"][:, 5].sum() > 0 else [],
            }
            u_val_list.append(
                extract_uncertainty_features(
                    fused_v, ch_r, e_sc3d[train_idx[ord_f[:5]]], float(np.max(e_sc3d[train_idx] @ e_sc3d[qi])),
                    int(np.sum(it["avail"].mean(axis=0) > 0.1)), 6, reference_channel="visual",
                )
            )
            e_val_list.append(mv["error"])
        gate = CalibratedEvidenceGate(l2_reg=2.0).fit(np.stack(u_val_list, axis=0), np.asarray(e_val_list))

        # Test evaluation
        for qi in test_idx:
            z_sc, av, qs, raw_d = build_3d_channels(qi, train_idx, e_sc3d, e_fit, e_fov, g16_norm, diams, attrs)
            s_static_z = (z_sc[:, 1] + 0.5 * z_sc[:, 5] * av[:, 5] + 0.25 * z_sc[:, 4] * av[:, 4]) / np.maximum(
                1.0 + 0.5 * av[:, 5] + 0.25 * av[:, 4], 1e-8
            )
            s_dual = e_dual[train_idx] @ e_dual[qi]
            s_sc10 = e_sc10[train_idx] @ e_sc10[qi]
            s_sg_full, _ = predict_mn_fusion(f_model, z_sc, av, qs, st_mean, st_std)

            av_noattr = av.copy()
            av_noattr[:, 5] = 0.0
            qs_noattr = qs.copy()
            qs_noattr[6] = 0.0
            s_sg_noattr, _ = predict_mn_fusion(f_model, z_sc, av_noattr, qs_noattr, st_mean, st_std)

            s_map = {
                "v2_fit512_baseline": raw_d["fit512"],
                "v3_fov32_64_baseline": raw_d["fov32_64"],
                "dual_fov_avg_visual": s_dual,
                "static_masked_zscore": s_static_z,
                "scale_vis_box10_only": s_sc10,
                "scale_vis_3d_dualfov_hu16": raw_d["scale3d"],
                "scale_gate_3d_zero_attr": s_sg_noattr,
                "scale_gate_3d_full": s_sg_full,
            }
            for mn, sv in s_map.items():
                res = ranking_metrics_for_query(sv, labels[train_idx], int(labels[qi]), diams[train_idx], float(diams[qi]))
                for k, v in res.items():
                    oof[mn][k][qi] = v

            ord_f = np.argsort(-s_sg_full, kind="stable")
            ch_r = {
                "visual": [case_ids[int(train_idx[j])] for j in np.argsort(-z_sc[:, 0], kind="stable")[:10]],
                "fov": [case_ids[int(train_idx[j])] for j in np.argsort(-z_sc[:, 2], kind="stable")[:10]],
                "phys16": [case_ids[int(train_idx[j])] for j in np.argsort(-z_sc[:, 3], kind="stable")[:10]],
                "attr": [case_ids[int(train_idx[j])] for j in np.argsort(-z_sc[:, 5], kind="stable")[:10]]
                if av[:, 5].sum() > 0 else [],
            }
            top_s = float(np.max(raw_d["scale3d"]))
            u_t = extract_uncertainty_features(
                s_sg_full, ch_r, e_sc3d[train_idx[ord_f[:5]]], top_s,
                int(np.sum(av.mean(axis=0) > 0.1)), 6, reference_channel="visual",
            )
            oof_cal_risk[qi] = float(gate.predict_risk(u_t.reshape(1, -1))[0])
            oof_old_risk[qi] = heuristic_old_risk(s_sg_full, ch_r, top_s)
            oof_err[qi] = oof["scale_gate_3d_full"]["error"][qi]

        print(
            f"Fold {fold+1}/{args.folds} | fit512={np.nanmean(oof['v2_fit512_baseline']['p5'][test_idx]):.4f} | "
            f"fov32_64={np.nanmean(oof['v3_fov32_64_baseline']['p5'][test_idx]):.4f} | "
            f"scale3d={np.nanmean(oof['scale_vis_3d_dualfov_hu16']['p5'][test_idx]):.4f} | "
            f"SG3D-Full={np.nanmean(oof['scale_gate_3d_full']['p5'][test_idx]):.4f}",
            flush=True,
        )

    high_m, low_m = labels == 1, labels == 0
    summary = {}
    print("\n================ EXP 1b & 5: REAL 3D CT DUAL-FOV + 16-D HU PHYSICS (5-FOLD CV) ================")
    print(f"{'Method':28s} | {'P@5':>7s} | {'MacP@5':>7s} | {'HighP5':>7s} | {'nDCG@5':>7s} | {'MAP@20':>7s} | {'SizeCtrlP5':>10s} | {'RiskAUC':>7s}")
    print("-" * 104)
    for mn in methods:
        p5_h = float(np.nanmean(oof[mn]["p5"][high_m]))
        p5_l = float(np.nanmean(oof[mn]["p5"][low_m]))
        row = {
            "p5": float(np.nanmean(oof[mn]["p5"])),
            "macroP5": 0.5 * (p5_h + p5_l),
            "p5High": p5_h,
            "p5Low": p5_l,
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
    pairs = [
        ("v3_fov32_64_baseline", "v2_fit512_baseline"),
        ("dual_fov_avg_visual", "v2_fit512_baseline"),
        ("scale_vis_3d_dualfov_hu16", "v2_fit512_baseline"),
        ("scale_vis_3d_dualfov_hu16", "scale_vis_box10_only"),
        ("scale_gate_3d_zero_attr", "v2_fit512_baseline"),
        ("scale_gate_3d_full", "v2_fit512_baseline"),
        ("scale_gate_3d_full", "static_masked_zscore"),
    ]
    print("\n================ PAIRED BOOTSTRAP SIGNIFICANCE (REAL 3D CT) ================")
    for a, b in pairs:
        p5_b = patient_paired_bootstrap(oof[a]["p5"], oof[b]["p5"], subjects)
        sc_b = patient_paired_bootstrap(oof[a]["sizeControlledP5"], oof[b]["sizeControlledP5"], subjects)
        sigs[f"{a}_vs_{b}"] = {"p5": p5_b, "sizeControlledP5": sc_b}
        print(
            f"{a:26s} vs {b:20s} | dP@5={p5_b['diff']*100:+5.2f}pp CI=[{p5_b['ci95'][0]*100:+.2f},{p5_b['ci95'][1]*100:+.2f}] p={p5_b['pValue']:.4f} | "
            f"dSizeCtrl={sc_b['diff']*100:+5.2f}pp p={sc_b['pValue']:.4f}"
        )

    sel_cal = evaluate_selective_prediction(oof_cal_risk, oof_err)
    sel_old = evaluate_selective_prediction(oof_old_risk, oof_err)
    print("\n================ SELECTIVE PREDICTION ON REAL 3D CT ================")
    print(f"Legacy Gate     | AURC={sel_old['aurc']:.4f} | ECE={sel_old['ece']:.4f} | Acc@70%={sel_old['atCoverage']['cov_70']['selectiveAccuracy']*100:.2f}%")
    print(f"Calibrated Gate | AURC={sel_cal['aurc']:.4f} | ECE={sel_cal['ece']:.4f} | Acc@70%={sel_cal['atCoverage']['cov_70']['selectiveAccuracy']*100:.2f}%")

    report = {
        "schema": "jbhi-3d-dualfov-physics-300-v1",
        "nNodules": n_total,
        "nPatients": n_pats,
        "elapsedSeconds": round(time.time() - t_start, 2),
        "summary": summary,
        "significance": sigs,
        "selectivePrediction": {"calibrated": sel_cal, "legacy": sel_old},
    }
    report_path = out_dir / "jbhi_3d_dualfov_physics_report.json"
    report_path.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"\nSaved full 3D Dual-FOV + HU physics report to: {report_path}")


if __name__ == "__main__":
    main()
