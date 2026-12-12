#!/usr/bin/env python3
"""External European Multi-Center Benchmark: LNDb (1,234 nodules, Malignancy & Fleischner + Native Missingness).

Supports both:
  1. Zero-shot cross-continental transfer (SCALE-Gate trained on North American LIDC-IDRI -> evaluated on European LNDb)
  2. In-cohort patient-disjoint 5-fold CV on LNDb (testing native missingness + Fleischner clinical management)
"""
from __future__ import annotations

import argparse
import csv
import json
import math
import time
from pathlib import Path

import numpy as np
import SimpleITK as sitk
from sklearn.metrics import roc_auc_score

from lesion.algorithms import crops, fov_crops
from lesion.jbhi.calibrated_gate import (
    CalibratedEvidenceGate,
    evaluate_selective_prediction,
    extract_uncertainty_features,
)
from lesion.jbhi.geometry import extract_box_geometry, extract_volume_physics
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
from lesion.models import ImageEncoder
from scripts.run_jbhi_benchmark import (
    heuristic_old_risk,
    make_patient_folds,
    patient_paired_bootstrap,
    ranking_metrics_for_query,
)

LNDB_ATTR_FIELDS = ("Texture", "Calcification", "Lobulation", "Margin", "Sphericity", "Spiculation")


def _safe_float(val: str | None) -> float | None:
    if val is None or not str(val).strip():
        return None
    try:
        v = float(val)
        return v if math.isfinite(v) else None
    except ValueError:
        return None


def _bin_attr(val: float | None) -> str | None:
    if val is None:
        return None
    return str(int(round(val)))


def load_lndb_mhd_index(lndb_dir: Path) -> dict[int, Path]:
    mapping: dict[int, Path] = {}
    for p in lndb_dir.rglob("LNDb-*.mhd"):
        if "extracted_masks" in p.parts or "masks" in p.parts:
            continue
        stem = p.stem
        try:
            lid = int(stem.split("-")[1])
            mapping[lid] = p
        except Exception:
            continue
    return mapping


def world_to_box_xyz(img: sitk.Image, world_xyz: tuple[float, float, float], diam_mm: float) -> list[float]:
    idx = img.TransformPhysicalPointToContinuousIndex(world_xyz)
    sp = img.GetSpacing()
    sz = img.GetSize()
    r = max(diam_mm / 2.0, 3.0)
    rx, ry, rz = r / max(sp[0], 0.1), r / max(sp[1], 0.1), max(1.5, r / max(sp[2], 0.1))
    return [
        max(0.0, idx[0] - rx),
        max(0.0, idx[1] - ry),
        max(0.0, idx[2] - rz),
        min(float(sz[0]), idx[0] + rx),
        min(float(sz[1]), idx[1] + ry),
        min(float(sz[2]), idx[2] + rz),
    ]


def extract_lndb_features(lndb_dir: Path, cache_dir: Path) -> tuple[list[dict], np.ndarray, np.ndarray, np.ndarray]:
    fit_p, fov_p, g16_p, rec_p = (
        cache_dir / "lndb_fit512.npy",
        cache_dir / "lndb_fov32_64.npy",
        cache_dir / "lndb_geom16.npy",
        cache_dir / "lndb_records.json",
    )
    if all(p.is_file() for p in (fit_p, fov_p, g16_p, rec_p)):
        return (
            json.loads(rec_p.read_text(encoding="utf-8")),
            np.load(fit_p),
            np.load(fov_p),
            np.load(g16_p),
        )

    mhd_map = load_lndb_mhd_index(lndb_dir)
    if not mhd_map:
        raise FileNotFoundError(
            f"No extracted LNDb-*.mhd files found under {lndb_dir}. Extract data0..data5.rar first."
        )

    by_scan: dict[int, list[dict]] = {}
    with (lndb_dir / "allNods.csv").open("r", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            lid = int(float(row["LNDbID"]))
            if lid not in mhd_map:
                continue
            mal = _safe_float(row.get("Malignancy"))
            if mal is None or (2.5 <= mal <= 3.5):
                continue
            diam = _safe_float(row.get("DiamEq_Rad")) or _safe_float(row.get("Diam_Text")) or 6.0
            x, y, z = _safe_float(row.get("x")), _safe_float(row.get("y")), _safe_float(row.get("z"))
            if x is None or y is None or z is None:
                continue
            by_scan.setdefault(lid, []).append(
                {
                    "caseId": f"LNDb-{lid:04d}-F{row['FindingID']}",
                    "subjectId": f"LNDb-{lid:04d}",
                    "label": 1 if mal > 3.5 else 0,
                    "malignancy": mal,
                    "diameterMm": diam,
                    "worldXYZ": [x, y, z],
                    "attrs": {k: _bin_attr(_safe_float(row.get(k))) for k in LNDB_ATTR_FIELDS},
                }
            )

    out_recs, fits, fovs, g16s = [], [], [], []
    t0 = time.time()
    with ImageEncoder() as encoder:
        for idx, lid in enumerate(sorted(by_scan.keys()), 1):
            img = sitk.ReadImage(str(mhd_map[lid]))
            vol = sitk.GetArrayFromImage(img).transpose(2, 1, 0).astype(np.float32)
            sp = [float(s) for s in img.GetSpacing()]
            for item in by_scan[lid]:
                box = world_to_box_xyz(img, tuple(item["worldXYZ"]), item["diameterMm"])
                if any(box[i] >= box[i + 3] for i in range(3)):
                    continue
                v_fit = encoder.encode_lesion(crops(vol, box, sp))
                v_fov = encoder.encode_lesion(fov_crops(vol, box, sp))
                g10 = extract_box_geometry(box, sp)
                p6 = extract_volume_physics(vol, box, sp)
                item["box"] = box
                item["spacing"] = sp
                out_recs.append(item)
                fits.append(v_fit)
                fovs.append(v_fov)
                g16s.append(np.concatenate([g10, p6], axis=0))
            if idx % 25 == 0 or idx == len(by_scan):
                print(f"LNDb encoded {idx}/{len(by_scan)} scans -> {len(out_recs)} nodules in {time.time()-t0:.1f}s", flush=True)

    cache_dir.mkdir(parents=True, exist_ok=True)
    e_fit = np.stack(fits, axis=0).astype(np.float32)
    e_fov = np.stack(fovs, axis=0).astype(np.float32)
    g16 = np.stack(g16s, axis=0).astype(np.float32)
    np.save(fit_p, e_fit)
    np.save(fov_p, e_fov)
    np.save(g16_p, g16)
    rec_p.write_text(json.dumps(out_recs, ensure_ascii=False), encoding="utf-8")
    return out_recs, e_fit, e_fov, g16


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--lndb-dir", default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/external/lndb")
    parser.add_argument("--output-dir", default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-lndb")
    parser.add_argument("--folds", type=int, default=5)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    out_dir = Path(args.output_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    recs, e_fit, e_fov, g16 = extract_lndb_features(Path(args.lndb_dir), out_dir / "cache")
    labels = np.asarray([r["label"] for r in recs], dtype=np.int64)
    subjects = [r["subjectId"] for r in recs]
    diams = np.asarray([r["diameterMm"] for r in recs], dtype=np.float32)
    attrs = [r["attrs"] for r in recs]
    cids = [r["caseId"] for r in recs]
    print(f"LNDb benchmark ready: {len(recs)} rated nodules from {len(set(subjects))} patients (high={int(labels.sum())}, low={int((labels==0).sum())})", flush=True)

    folds = make_patient_folds(subjects, labels, n_folds=args.folds, seed=args.seed)
    methods = ("v2_fit512_baseline", "v3_fov32_64_baseline", "static_masked_zscore", "scale_vis_3d", "scale_gate_3d_zero_attr", "scale_gate_3d_full")
    oof = {m: {k: np.full(len(recs), np.nan) for k in ("p5", "ndcg5", "ap20", "sizeControlledP5", "top5HighProb", "error")} for m in methods}
    oof_cal, oof_old, oof_err = np.full(len(recs), np.nan), np.full(len(recs), np.nan), np.full(len(recs), np.nan)

    def attr_sim(qa, gal_as):
        vals = np.zeros(len(gal_as), dtype=np.float32)
        av = np.zeros(len(gal_as), dtype=np.float32)
        for j, ca in enumerate(gal_as):
            known = [f for f in LNDB_ATTR_FIELDS if qa.get(f) and ca.get(f)]
            if known:
                vals[j] = sum(qa[f] == ca[f] for f in known) / len(known)
                av[j] = 1.0
        return vals, av

    for fold in range(args.folds):
        val_f = (fold + 1) % args.folds
        te = np.where(folds == fold)[0]
        va = np.where(folds == val_f)[0]
        tr = np.where((folds != fold) & (folds != val_f))[0]

        gm = g16[tr].mean(axis=0)
        gs = g16[tr].std(axis=0)
        gs[gs < 1e-6] = 1.0
        g16n = ((g16 - gm) / gs).astype(np.float32)

        cfg = ScaleEncoderConfig(
            visual_dim=1024, geom_dim=16, aux_visual_dim=1024, seed=args.seed + fold,
        )
        m_sc, s_m, s_s = train_scale_encoder(e_fit[tr], g16[tr], labels[tr], cfg=cfg, e_aux_train=e_fov[tr])
        e_sc = encode_scale_aware(m_sc, e_fit, g16, s_m, s_s, e_aux=e_fov)

        def build_ch(qi):
            s0 = e_sc[tr] @ e_sc[qi]
            s1 = e_fit[tr] @ e_fit[qi]
            s2 = e_fov[tr] @ e_fov[qi]
            s3 = -np.linalg.norm(g16n[tr] - g16n[qi][None, :], axis=1)
            s4 = -np.abs(diams[tr] - diams[qi])
            s5, a5 = attr_sim(attrs[qi], [attrs[int(j)] for j in tr])
            raw = np.stack([s0, s1, s2, s3, s4, s5], axis=1).astype(np.float32)
            av = np.ones_like(raw)
            av[:, 5] = a5
            z = masked_channel_zscore(raw, av)
            t2 = np.partition(s0, -2)[-2:]
            qs = np.asarray([float(np.max(s0)), float(t2[-1] - t2[-2]), float(np.max(s2)), float(g16n[qi, 4]), float(g16n[qi, 11]), float(a5.mean())], dtype=np.float32)
            return z, av, qs, raw

        pos_r = float(labels[va].mean())
        wp, wn = 0.5 / max(pos_r, 1e-3), 0.5 / max(1.0 - pos_r, 1e-3)
        val_items = []
        gal_high = (labels[tr] == 1).astype(np.float32)
        for qi in va:
            z, av, qs, raw = build_ch(qi)
            val_items.append({"scores": z, "avail": av, "query_state": qs, "relevance": (labels[tr] == labels[qi]).astype(np.float32), "gallery_high": gal_high, "query_label": int(labels[qi]), "query_weight": wp if labels[qi] == 1 else wn, "raw": raw})

        f_cfg = FusionConfig(num_channels=6, query_state_dim=6, mandatory_channels=(0, 1, 2, 3), attr_channel_idx=5, attr_state_idx=5, seed=args.seed + fold)
        f_model, fm, fs = train_mn_fusion(val_items, f_cfg)

        u_v, e_v = [], []
        for qi, it in zip(va, val_items):
            fv, _ = predict_mn_fusion(f_model, it["scores"], it["avail"], it["query_state"], fm, fs)
            ord_f = np.argsort(-fv, kind="stable")
            mv = ranking_metrics_for_query(fv, labels[tr], int(labels[qi]), diams[tr], float(diams[qi]))
            ch_r = {
                "visual": [cids[int(tr[j])] for j in np.argsort(-it["scores"][:, 0], kind="stable")[:10]],
                "phys": [cids[int(tr[j])] for j in np.argsort(-it["scores"][:, 3], kind="stable")[:10]],
                "attr": [cids[int(tr[j])] for j in np.argsort(-it["scores"][:, 5], kind="stable")[:10]] if it["avail"][:, 5].sum() > 0 else [],
            }
            u_v.append(extract_uncertainty_features(fv, ch_r, e_sc[tr[ord_f[:5]]], float(np.max(it["raw"][:, 0])), int(np.sum(it["avail"].mean(axis=0) > 0.1)), 6))
            e_v.append(mv["error"])
        gate = CalibratedEvidenceGate(l2_reg=2.0).fit(np.stack(u_v, axis=0), np.asarray(e_v))

        for qi in te:
            z, av, qs, raw = build_ch(qi)
            s_stat_z = (z[:, 1] + 0.5 * z[:, 5] * av[:, 5] + 0.25 * z[:, 4] * av[:, 4]) / np.maximum(1.0 + 0.5 * av[:, 5] + 0.25 * av[:, 4], 1e-8)
            s_full, _ = predict_mn_fusion(f_model, z, av, qs, fm, fs)
            av0 = av.copy(); av0[:, 5] = 0.0; qs0 = qs.copy(); qs0[5] = 0.0
            s_noattr, _ = predict_mn_fusion(f_model, z, av0, qs0, fm, fs)
            for mn, sv in [
                ("v2_fit512_baseline", raw[:, 1]),
                ("v3_fov32_64_baseline", raw[:, 2]),
                ("static_masked_zscore", s_stat_z),
                ("scale_vis_3d", raw[:, 0]),
                ("scale_gate_3d_zero_attr", s_noattr),
                ("scale_gate_3d_full", s_full),
            ]:
                rm = ranking_metrics_for_query(sv, labels[tr], int(labels[qi]), diams[tr], float(diams[qi]))
                for k in oof[mn]:
                    oof[mn][k][qi] = rm[k]
            ord_f = np.argsort(-s_full, kind="stable")
            ch_r = {
                "visual": [cids[int(tr[j])] for j in np.argsort(-z[:, 0], kind="stable")[:10]],
                "phys": [cids[int(tr[j])] for j in np.argsort(-z[:, 3], kind="stable")[:10]],
                "attr": [cids[int(tr[j])] for j in np.argsort(-z[:, 5], kind="stable")[:10]] if av[:, 5].sum() > 0 else [],
            }
            u_t = extract_uncertainty_features(s_full, ch_r, e_sc[tr[ord_f[:5]]], float(np.max(raw[:, 0])), int(np.sum(av.mean(axis=0) > 0.1)), 6)
            oof_cal[qi] = float(gate.predict_risk(u_t.reshape(1, -1))[0])
            oof_old[qi] = heuristic_old_risk(s_full, ch_r, float(np.max(raw[:, 0])))
            oof_err[qi] = oof["scale_gate_3d_full"]["error"][qi]

    summary = {
        mn: {
            "p5": float(np.nanmean(oof[mn]["p5"])),
            "ndcg5": float(np.nanmean(oof[mn]["ndcg5"])),
            "ap20": float(np.nanmean(oof[mn]["ap20"])),
            "sizeControlledP5": float(np.nanmean(oof[mn]["sizeControlledP5"])),
            "riskAUC": float(roc_auc_score(labels, oof[mn]["top5HighProb"])),
        }
        for mn in methods
    }
    sig = patient_paired_bootstrap(oof["scale_gate_3d_full"]["p5"], oof["v2_fit512_baseline"]["p5"], subjects)
    sig_vs_z = patient_paired_bootstrap(oof["scale_gate_3d_full"]["p5"], oof["static_masked_zscore"]["p5"], subjects)

    # Zero-shot Cross-Continental Transfer: Train strictly on North American LIDC-IDRI 3D -> Retrieve on European LNDb
    zeroshot_transfer = None
    lidc_cache = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-3d-dualfov-physics-300/cache")
    if (lidc_cache / "extracted_records.json").is_file():
        from scripts.evaluate_sr_proxy_ranking import group as lidc_group, rating as lidc_rating
        from scripts.compare_crop_pipelines import diameter as lidc_diam
        l_recs_all = json.loads((lidc_cache / "extracted_records.json").read_text(encoding="utf-8"))
        l_fit_all = np.load(lidc_cache / "e_fit512.npy")
        l_fov_all = np.load(lidc_cache / "e_fov32_64.npy")
        l_g10_all = np.load(lidc_cache / "geom10.npy")
        l_p6_all = np.load(lidc_cache / "phys6.npy")
        l_keep, l_lbls = [], []
        for i, r in enumerate(l_recs_all):
            g = lidc_group(lidc_rating(r))
            if g in ("low", "high"):
                l_keep.append(i)
                l_lbls.append(1 if g == "high" else 0)
        l_fit, l_fov = l_fit_all[l_keep], l_fov_all[l_keep]
        l_g16 = np.concatenate([l_g10_all[l_keep], l_p6_all[l_keep]], axis=1).astype(np.float32)
        l_y = np.asarray(l_lbls, dtype=np.int64)
        l_diams = np.asarray([float(lidc_diam(l_recs_all[i]) or np.nan) for i in l_keep], dtype=np.float32)

        # Use the 15 domain-consistent features (10-D box geometry + 5-D core/shell HU physics;
        # excluding lung-mask-dependent pleura distance which is absent in mask-free zero-shot deployment)
        zs_cfg = ScaleEncoderConfig(visual_dim=1024, geom_dim=15, aux_visual_dim=1024, seed=args.seed)
        m_zs, zm_g, zs_g = train_scale_encoder(l_fit, l_g16[:, :15], l_y, cfg=zs_cfg, e_aux_train=l_fov)
        e_zs_lndb = encode_scale_aware(m_zs, e_fit, g16[:, :15], zm_g, zs_g, e_aux=e_fov)
        e_zs_lidc = encode_scale_aware(m_zs, l_fit, l_g16[:, :15], zm_g, zs_g, e_aux=l_fov)

        # Scenario A: Zero-Shot Encoder Transfer (LIDC-trained encoder, European LNDb leave-one-patient-out gallery -> 0% European training labels!)
        zs_methods = ("v2_fit512_baseline", "v3_fov32_64_baseline", "scale_vis_3d_zeroshot")
        zs_lopo = {m: {k: np.full(len(recs), np.nan) for k in ("p5", "ndcg5", "ap20", "sizeControlledP5", "top5HighProb")} for m in zs_methods}
        subjs_arr = np.asarray(subjects)
        for qi in range(len(recs)):
            gal = np.where(subjs_arr != subjs_arr[qi])[0]
            for mn, sv in [
                ("v2_fit512_baseline", e_fit[gal] @ e_fit[qi]),
                ("v3_fov32_64_baseline", e_fov[gal] @ e_fov[qi]),
                ("scale_vis_3d_zeroshot", e_zs_lndb[gal] @ e_zs_lndb[qi]),
            ]:
                rm = ranking_metrics_for_query(sv, labels[gal], int(labels[qi]), diams[gal], float(diams[qi]))
                for k in zs_lopo[mn]:
                    zs_lopo[mn][k][qi] = rm[k]

        # Scenario B: Cross-Gallery Zero-Shot (European LNDb query retrieving from North American LIDC-IDRI gallery)
        zs_xgal = {m: {k: np.full(len(recs), np.nan) for k in ("p5", "ndcg5", "ap20", "sizeControlledP5", "top5HighProb")} for m in zs_methods}
        for qi in range(len(recs)):
            for mn, sv in [
                ("v2_fit512_baseline", l_fit @ e_fit[qi]),
                ("v3_fov32_64_baseline", l_fov @ e_fov[qi]),
                ("scale_vis_3d_zeroshot", e_zs_lidc @ e_zs_lndb[qi]),
            ]:
                rm = ranking_metrics_for_query(sv, l_y, int(labels[qi]), l_diams, float(diams[qi]))
                for k in zs_xgal[mn]:
                    zs_xgal[mn][k][qi] = rm[k]

        def _summarize_zs(d):
            return {
                mn: {
                    "p5": float(np.nanmean(d[mn]["p5"])),
                    "macroP5": 0.5 * (float(np.nanmean(d[mn]["p5"][labels == 1])) + float(np.nanmean(d[mn]["p5"][labels == 0]))),
                    "highP5": float(np.nanmean(d[mn]["p5"][labels == 1])),
                    "lowP5": float(np.nanmean(d[mn]["p5"][labels == 0])),
                    "ndcg5": float(np.nanmean(d[mn]["ndcg5"])),
                    "ap20": float(np.nanmean(d[mn]["ap20"])),
                    "sizeControlledP5": float(np.nanmean(d[mn]["sizeControlledP5"])),
                    "riskAUC": float(roc_auc_score(labels, d[mn]["top5HighProb"])),
                }
                for mn in zs_methods
            }

        zeroshot_transfer = {
            "trainedOn": f"North America LIDC-IDRI ({len(l_y)} nodules, {l_y.mean()*100:.1f}% high-risk)",
            "evaluatedOn": f"Europe LNDb ({len(recs)} nodules, {labels.mean()*100:.1f}% high-risk, 0% European training)",
            "encoderTransfer_LNDb_LOPO_Gallery": _summarize_zs(zs_lopo),
            "encoderTransferBootstrapP5": patient_paired_bootstrap(zs_lopo["scale_vis_3d_zeroshot"]["p5"], zs_lopo["v2_fit512_baseline"]["p5"], subjects),
            "crossGallery_LIDC_Gallery": _summarize_zs(zs_xgal),
        }

    report = {
        "schema": "jbhi-external-lndb-5fold-v2",
        "nNodules": len(recs),
        "nPatients": len(set(subjects)),
        "summary": summary,
        "fullVsBaseBootstrapP5": sig,
        "fullVsStaticZBootstrapP5": sig_vs_z,
        "crossContinentalZeroShot_LIDC_to_LNDb": zeroshot_transfer,
        "selectivePrediction": {
            "calibrated": evaluate_selective_prediction(oof_cal, oof_err),
            "legacy": evaluate_selective_prediction(oof_old, oof_err),
        },
    }
    rpath = out_dir / "lndb_5fold_report.json"
    rpath.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    print(json.dumps(report, indent=2, ensure_ascii=False))


if __name__ == "__main__":
    main()
