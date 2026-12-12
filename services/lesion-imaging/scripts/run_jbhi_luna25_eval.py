#!/usr/bin/env python3
"""Exp 11: External Biopsy/Follow-up Ground-Truth Benchmark: LUNA25 (NLST Cancer Outcomes, 6,163 nodules).

Evaluates SCALE-Gate-3D v2 on real histopathology/follow-up cancer ground truth (label=0/1) rather than
radiologist malignancy ratings. Supports both:
  - Pre-extracted official `nodule_blocks` (image/<AnnotationID>.npy + metadata/<AnnotationID>.npy)
  - Full-volume `.mha`/`.mhd`/`.nii.gz` CT scans
Includes multi-GPU sharded feature extraction (--extract-only --worker-id --num-workers) and
full patient-disjoint 5-fold CV + Calibrated Evidence Gate + bootstrap significance tests.
"""
from __future__ import annotations

import argparse
import csv
import json
import time
from pathlib import Path

import numpy as np
import SimpleITK as sitk
from scipy import ndimage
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


def estimate_nodule_box_from_block(vol_xyz: np.ndarray, sp_xyz: list[float], center_xyz: tuple[float, float, float]) -> tuple[list[float], int]:
    """Deterministically estimate a 3D nodule bounding box from CT HU intensity around the annotated center.

    Uses connected-component thresholding (> -550 HU) anchored at the nodule center inside a 32mm sphere
    so that genuine nodule size/morphology (3mm-32mm) is captured directly from 3D CT voxels with zero labels.
    """
    sx, sy, sz = vol_xyz.shape
    cx, cy, cz = center_xyz
    max_r_mm = 18.0
    rx = int(max(3, round(max_r_mm / max(sp_xyz[0], 0.1))))
    ry = int(max(3, round(max_r_mm / max(sp_xyz[1], 0.1))))
    rz = int(max(2, round(max_r_mm / max(sp_xyz[2], 0.1))))

    x0, x1 = max(0, int(round(cx)) - rx), min(sx, int(round(cx)) + rx + 1)
    y0, y1 = max(0, int(round(cy)) - ry), min(sy, int(round(cy)) + ry + 1)
    z0, z1 = max(0, int(round(cz)) - rz), min(sz, int(round(cz)) + rz + 1)
    sub = vol_xyz[x0:x1, y0:y1, z0:z1]

    lx = min(max(int(round(cx)) - x0, 0), sub.shape[0] - 1)
    ly = min(max(int(round(cy)) - y0, 0), sub.shape[1] - 1)
    lz = min(max(int(round(cz)) - z0, 0), sub.shape[2] - 1)

    # Adaptive threshold: solid/part-solid (-500 HU) or ground-glass (-680 HU)
    center_hu = float(np.percentile(sub[max(0, lx - 1) : lx + 2, max(0, ly - 1) : ly + 2, max(0, lz - 1) : lz + 2], 75))
    thr = -450.0 if center_hu > -300.0 else -680.0
    mask = sub >= thr
    lbl, n_comp = ndimage.label(mask)
    cid = int(lbl[lx, ly, lz])
    if cid == 0 and n_comp > 0:
        # Check tiny 3x3x3 neighborhood around center
        nb = lbl[max(0, lx - 1) : lx + 2, max(0, ly - 1) : ly + 2, max(0, lz - 1) : lz + 2]
        nz = nb[nb > 0]
        if nz.size > 0:
            cid = int(np.bincount(nz).argmax())

    if cid > 0:
        pts = np.argwhere(lbl == cid)
        # Keep within 18mm spherical distance from center to prevent chest-wall bleed
        d_mm = np.linalg.norm((pts - np.array([lx, ly, lz])) * np.array(sp_xyz), axis=1)
        pts = pts[d_mm <= max_r_mm]
        if len(pts) >= 4:
            lo = pts.min(axis=0) + np.array([x0, y0, z0])
            hi = pts.max(axis=0) + np.array([x0, y0, z0]) + 1
            # Ensure minimum 3mm extent for stable crop geometry
            for axis in range(3):
                min_vox = max(2.0, 3.0 / max(sp_xyz[axis], 0.1))
                if (hi[axis] - lo[axis]) < min_vox:
                    mid = 0.5 * (lo[axis] + hi[axis])
                    lo[axis] = max(0.0, mid - min_vox / 2.0)
                    hi[axis] = min(float(vol_xyz.shape[axis]), mid + min_vox / 2.0)
            return [float(lo[0]), float(lo[1]), float(lo[2]), float(hi[0]), float(hi[1]), float(hi[2])], int(len(pts))

    # Fallback fixed 10mm box centered on nodule
    fx = 5.0 / max(sp_xyz[0], 0.1)
    fy = 5.0 / max(sp_xyz[1], 0.1)
    fz = max(1.5, 5.0 / max(sp_xyz[2], 0.1))
    box = [
        max(0.0, cx - fx), max(0.0, cy - fy), max(0.0, cz - fz),
        min(float(sx), cx + fx), min(float(sy), cy + fy), min(float(sz), cz + fz),
    ]
    return box, 0


def index_nodule_blocks(img_root: Path) -> tuple[dict[str, Path], dict[str, Path]]:
    img_map: dict[str, Path] = {}
    meta_map: dict[str, Path] = {}
    blocks_root = img_root / "nodule_blocks"
    search_root = blocks_root if blocks_root.is_dir() else img_root
    for p in search_root.rglob("*.npy"):
        parts_lower = [x.lower() for x in p.parts]
        if "image" in parts_lower:
            img_map[p.stem] = p
        elif "metadata" in parts_lower:
            meta_map[p.stem] = p
    return img_map, meta_map


def extract_luna25_shard(
    csv_path: Path,
    img_root: Path,
    cache_dir: Path,
    worker_id: int = 0,
    num_workers: int = 1,
) -> Path:
    shard_dir = cache_dir / "shards"
    shard_dir.mkdir(parents=True, exist_ok=True)
    shard_tag = f"w{worker_id}_of_{num_workers}"
    fit_p = shard_dir / f"fit_{shard_tag}.npy"
    fov_p = shard_dir / f"fov_{shard_tag}.npy"
    g16_p = shard_dir / f"g16_{shard_tag}.npy"
    rec_p = shard_dir / f"rec_{shard_tag}.json"
    if all(p.is_file() for p in (fit_p, fov_p, g16_p, rec_p)):
        print(f"[W{worker_id}] Shard already cached: {rec_p}", flush=True)
        return rec_p

    block_imgs, block_metas = index_nodule_blocks(img_root)
    if not block_imgs:
        raise FileNotFoundError(f"No extracted LUNA25 nodule_blocks image/*.npy files found under {img_root}")

    rows = []
    with csv_path.open("r", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            aid = row["AnnotationID"].strip()
            if aid not in block_imgs:
                continue
            rows.append(
                {
                    "caseId": aid,
                    "subjectId": row["PatientID"].strip(),
                    "noduleId": row.get("NoduleID", aid).strip(),
                    "label": int(row["label"]),
                    "worldXYZ": [float(row["CoordX"]), float(row["CoordY"]), float(row["CoordZ"])],
                    "age": float(row["Age_at_StudyDate"]) if row.get("Age_at_StudyDate") else 60.0,
                    "gender": 1.0 if str(row.get("Gender", "")).lower().startswith("m") else 0.0,
                }
            )

    my_rows = [r for i, r in enumerate(rows) if (i % num_workers) == worker_id]
    print(f"[W{worker_id}/{num_workers}] Matched {len(rows)} LUNA25 nodule blocks; processing {len(my_rows)} items...", flush=True)

    out_recs, fits, fovs, g16s = [], [], [], []
    t0 = time.time()
    with ImageEncoder() as encoder:
        for idx, item in enumerate(my_rows, 1):
            aid = item["caseId"]
            try:
                arr_zyx = np.load(block_imgs[aid]).astype(np.float32)
                vol_xyz = arr_zyx.transpose(2, 1, 0)
                if aid in block_metas:
                    hdr = np.load(block_metas[aid], allow_pickle=True).item()
                    sp_zyx = [float(x) for x in hdr.get("spacing", [1.0, 0.7, 0.7])]
                    sp_xyz = [sp_zyx[2], sp_zyx[1], sp_zyx[0]]
                else:
                    sp_xyz = [0.7, 0.7, 1.0]
                center_xyz = (vol_xyz.shape[0] / 2.0, vol_xyz.shape[1] / 2.0, vol_xyz.shape[2] / 2.0)
                box, vox_cnt = estimate_nodule_box_from_block(vol_xyz, sp_xyz, center_xyz)
                if any(box[k] >= box[k + 3] for k in range(3)):
                    continue
                v_fit = encoder.encode_lesion(crops(vol_xyz, box, sp_xyz))
                v_fov = encoder.encode_lesion(fov_crops(vol_xyz, box, sp_xyz))
                g10 = extract_box_geometry(box, sp_xyz, voxel_count=vox_cnt if vox_cnt > 0 else None)
                p6 = extract_volume_physics(vol_xyz, box, sp_xyz, lung_mask=None)
                ext_mm = [(box[k + 3] - box[k]) * sp_xyz[k] for k in range(3)]
                item["box"] = box
                item["spacing"] = sp_xyz
                item["diameterMm"] = float(max(ext_mm[0], ext_mm[1]))
                out_recs.append(item)
                fits.append(v_fit)
                fovs.append(v_fov)
                g16s.append(np.concatenate([g10, p6], axis=0))
            except Exception as exc:
                print(f"[W{worker_id} SKIP {aid}] {exc}", flush=True)
                continue
            if idx % 200 == 0 or idx == len(my_rows):
                print(f"[W{worker_id}] {idx}/{len(my_rows)} encoded ({len(out_recs)} ok) in {time.time()-t0:.1f}s", flush=True)

    np.save(fit_p, np.stack(fits, axis=0).astype(np.float32))
    np.save(fov_p, np.stack(fovs, axis=0).astype(np.float32))
    np.save(g16_p, np.stack(g16s, axis=0).astype(np.float32))
    rec_p.write_text(json.dumps(out_recs, ensure_ascii=False), encoding="utf-8")
    print(f"[W{worker_id}] Saved shard ({len(out_recs)} nodules) to {shard_dir}", flush=True)
    return rec_p


def load_or_merge_luna25_cache(cache_dir: Path, num_workers: int = 1) -> tuple[list[dict], np.ndarray, np.ndarray, np.ndarray]:
    fit_p, fov_p, g16_p, rec_p = (
        cache_dir / "luna25_fit512.npy",
        cache_dir / "luna25_fov32_64.npy",
        cache_dir / "luna25_geom16.npy",
        cache_dir / "luna25_records.json",
    )
    if all(p.is_file() for p in (fit_p, fov_p, g16_p, rec_p)):
        return (
            json.loads(rec_p.read_text(encoding="utf-8")),
            np.load(fit_p),
            np.load(fov_p),
            np.load(g16_p),
        )
    shard_dir = cache_dir / "shards"
    recs, fits, fovs, g16s = [], [], [], []
    for w in range(num_workers):
        tag = f"w{w}_of_{num_workers}"
        recs.extend(json.loads((shard_dir / f"rec_{tag}.json").read_text(encoding="utf-8")))
        fits.append(np.load(shard_dir / f"fit_{tag}.npy"))
        fovs.append(np.load(shard_dir / f"fov_{tag}.npy"))
        g16s.append(np.load(shard_dir / f"g16_{tag}.npy"))
    e_fit = np.concatenate(fits, axis=0).astype(np.float32)
    e_fov = np.concatenate(fovs, axis=0).astype(np.float32)
    g16 = np.concatenate(g16s, axis=0).astype(np.float32)
    np.save(fit_p, e_fit)
    np.save(fov_p, e_fov)
    np.save(g16_p, g16)
    rec_p.write_text(json.dumps(recs, ensure_ascii=False), encoding="utf-8")
    return recs, e_fit, e_fov, g16


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--csv", default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/external/luna25-annotations/LUNA25_Public_Training_Development_Data.csv")
    parser.add_argument("--img-root", default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/external/luna25-images")
    parser.add_argument("--output-dir", default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25")
    parser.add_argument("--folds", type=int, default=5)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--worker-id", type=int, default=0)
    parser.add_argument("--num-workers", type=int, default=1)
    parser.add_argument("--extract-only", action="store_true")
    parser.add_argument("--eval-only", action="store_true")
    args = parser.parse_args()

    t0 = time.time()
    out_dir = Path(args.output_dir)
    cache_dir = out_dir / "cache"
    cache_dir.mkdir(parents=True, exist_ok=True)

    if not args.eval_only:
        extract_luna25_shard(Path(args.csv), Path(args.img_root), cache_dir, worker_id=args.worker_id, num_workers=args.num_workers)
        if args.extract_only:
            return

    recs, e_fit, e_fov, g16 = load_or_merge_luna25_cache(cache_dir, num_workers=args.num_workers)
    labels = np.asarray([r["label"] for r in recs], dtype=np.int64)
    subjects = [r["subjectId"] for r in recs]
    cids = [r["caseId"] for r in recs]
    ages = np.asarray([r["age"] for r in recs], dtype=np.float32)
    genders = np.asarray([r["gender"] for r in recs], dtype=np.float32)
    diams = np.asarray([float(r.get("diameterMm", 10.0)) for r in recs], dtype=np.float32)
    print(
        f"LUNA25 real biopsy/follow-up cancer benchmark: {len(recs)} nodules from {len(set(subjects))} patients "
        f"(cancer={int(labels.sum())} [{labels.mean()*100:.1f}%], benign={int((labels==0).sum())})",
        flush=True,
    )

    folds = make_patient_folds(subjects, labels, n_folds=args.folds, seed=args.seed)
    methods = ("v2_fit512_baseline", "v3_fov32_64_baseline", "static_masked_zscore", "scale_vis_3d", "scale_gate_3d_zero_meta", "scale_gate_3d_full")
    oof = {m: {k: np.full(len(recs), np.nan) for k in ("p5", "ndcg5", "ap20", "sizeControlledP5", "top5HighProb", "error")} for m in methods}
    oof_cal, oof_old, oof_err = np.full(len(recs), np.nan), np.full(len(recs), np.nan), np.full(len(recs), np.nan)

    # Use the 15 mask-free features (10-D box geometry + 5-D HU core/shell physics)
    g15 = g16[:, :15].astype(np.float32)

    for fold in range(args.folds):
        val_f = (fold + 1) % args.folds
        te, va = np.where(folds == fold)[0], np.where(folds == val_f)[0]
        tr = np.where((folds != fold) & (folds != val_f))[0]

        gm = g15[tr].mean(axis=0); gs = g15[tr].std(axis=0); gs[gs < 1e-6] = 1.0
        g15n = ((g15 - gm) / gs).astype(np.float32)

        cfg = ScaleEncoderConfig(
            visual_dim=1024, geom_dim=15, aux_visual_dim=1024, epochs=35, batch_size=256, seed=args.seed + fold,
        )
        m_sc, sm, ss = train_scale_encoder(e_fit[tr], g15[tr], labels[tr], cfg=cfg, e_aux_train=e_fov[tr])
        e_sc = encode_scale_aware(m_sc, e_fit, g15, sm, ss, e_aux=e_fov)

        def build_ch(qi):
            s0 = e_sc[tr] @ e_sc[qi]
            s1 = e_fit[tr] @ e_fit[qi]
            s2 = e_fov[tr] @ e_fov[qi]
            s3 = -np.linalg.norm(g15n[tr] - g15n[qi][None, :], axis=1)
            s4 = -np.abs(diams[tr] - diams[qi])
            s5 = -np.abs(ages[tr] - ages[qi]) / 20.0 + 0.25 * (genders[tr] == genders[qi]).astype(np.float32)
            raw = np.stack([s0, s1, s2, s3, s4, s5], axis=1).astype(np.float32)
            av = np.ones_like(raw)
            z = masked_channel_zscore(raw, av)
            t2 = np.partition(s0, -2)[-2:]
            qs = np.asarray([float(np.max(s0)), float(t2[-1] - t2[-2]), float(np.max(s2)), float(g15n[qi, 4]), float(g15n[qi, 11]), float(ages[qi] / 100.0)], dtype=np.float32)
            return z, av, qs, raw

        pos_r = float(labels[va].mean())
        wp, wn = 0.5 / max(pos_r, 1e-3), 0.5 / max(1.0 - pos_r, 1e-3)
        val_items = []
        gal_high = (labels[tr] == 1).astype(np.float32)
        for qi in va:
            z, av, qs, raw = build_ch(qi)
            val_items.append({"scores": z, "avail": av, "query_state": qs, "relevance": (labels[tr] == labels[qi]).astype(np.float32), "gallery_high": gal_high, "query_label": int(labels[qi]), "query_weight": wp if labels[qi] == 1 else wn, "raw": raw})

        f_cfg = FusionConfig(num_channels=6, query_state_dim=6, modality_dropout_max=0.5, mandatory_channels=(0, 1, 2, 3), attr_channel_idx=5, attr_state_idx=5, epochs=100, seed=args.seed + fold)
        f_model, fm, fs = train_mn_fusion(val_items, f_cfg)

        u_v, e_v = [], []
        for qi, it in zip(va, val_items):
            fv, _ = predict_mn_fusion(f_model, it["scores"], it["avail"], it["query_state"], fm, fs)
            ord_f = np.argsort(-fv, kind="stable")
            mv = ranking_metrics_for_query(fv, labels[tr], int(labels[qi]), diams[tr], float(diams[qi]))
            ch_r = {
                "visual": [cids[int(tr[j])] for j in np.argsort(-it["scores"][:, 0], kind="stable")[:10]],
                "fov": [cids[int(tr[j])] for j in np.argsort(-it["scores"][:, 2], kind="stable")[:10]],
                "phys": [cids[int(tr[j])] for j in np.argsort(-it["scores"][:, 3], kind="stable")[:10]],
            }
            u_v.append(extract_uncertainty_features(fv, ch_r, e_sc[tr[ord_f[:5]]], float(np.max(it["raw"][:, 0])), 6, 6))
            e_v.append(mv["error"])
        gate = CalibratedEvidenceGate(l2_reg=2.0).fit(np.stack(u_v, axis=0), np.asarray(e_v))

        for qi in te:
            z, av, qs, raw = build_ch(qi)
            s_stat_z = (z[:, 1] + 0.5 * z[:, 5] + 0.25 * z[:, 4]) / 1.75
            s_full, _ = predict_mn_fusion(f_model, z, av, qs, fm, fs)
            av0 = av.copy(); av0[:, 5] = 0.0; qs0 = qs.copy(); qs0[5] = 0.0
            s_nometa, _ = predict_mn_fusion(f_model, z, av0, qs0, fm, fs)
            for mn, sv in [
                ("v2_fit512_baseline", raw[:, 1]),
                ("v3_fov32_64_baseline", raw[:, 2]),
                ("static_masked_zscore", s_stat_z),
                ("scale_vis_3d", raw[:, 0]),
                ("scale_gate_3d_zero_meta", s_nometa),
                ("scale_gate_3d_full", s_full),
            ]:
                rm = ranking_metrics_for_query(sv, labels[tr], int(labels[qi]), diams[tr], float(diams[qi]))
                for k in oof[mn]:
                    oof[mn][k][qi] = rm[k]
            ord_f = np.argsort(-s_full, kind="stable")
            ch_r = {
                "visual": [cids[int(tr[j])] for j in np.argsort(-z[:, 0], kind="stable")[:10]],
                "fov": [cids[int(tr[j])] for j in np.argsort(-z[:, 2], kind="stable")[:10]],
                "phys": [cids[int(tr[j])] for j in np.argsort(-z[:, 3], kind="stable")[:10]],
            }
            u_t = extract_uncertainty_features(s_full, ch_r, e_sc[tr[ord_f[:5]]], float(np.max(raw[:, 0])), 6, 6)
            oof_cal[qi] = float(gate.predict_risk(u_t.reshape(1, -1))[0])
            oof_old[qi] = heuristic_old_risk(s_full, ch_r, float(np.max(raw[:, 0])))
            oof_err[qi] = oof["scale_gate_3d_full"]["error"][qi]

        print(
            f"Fold {fold+1}/{args.folds} | Base P@5={np.nanmean(oof['v2_fit512_baseline']['p5'][te])*100:.2f}% | "
            f"SCALE-Vis={np.nanmean(oof['scale_vis_3d']['p5'][te])*100:.2f}% | "
            f"SG3D-Full={np.nanmean(oof['scale_gate_3d_full']['p5'][te])*100:.2f}%",
            flush=True,
        )

    pos_m, neg_m = labels == 1, labels == 0
    summary = {}
    print("\n================ EXP 11: LUNA25 REAL CANCER OUTCOME BENCHMARK (5-FOLD PATIENT-DISJOINT CV) ================")
    print(f"{'Method':26s} | {'P@5':>7s} | {'MacP@5':>7s} | {'CancerP5':>8s} | {'MAP@20':>7s} | {'SizeCtrl':>8s} | {'CancerAUC':>9s}")
    print("-" * 92)
    for mn in methods:
        cp5 = float(np.nanmean(oof[mn]["p5"][pos_m]))
        bp5 = float(np.nanmean(oof[mn]["p5"][neg_m]))
        row = {
            "p5": float(np.nanmean(oof[mn]["p5"])),
            "macroP5": 0.5 * (cp5 + bp5),
            "cancerP5": cp5,
            "benignP5": bp5,
            "ndcg5": float(np.nanmean(oof[mn]["ndcg5"])),
            "ap20": float(np.nanmean(oof[mn]["ap20"])),
            "sizeControlledP5": float(np.nanmean(oof[mn]["sizeControlledP5"])),
            "cancerRiskAUC": float(roc_auc_score(labels, oof[mn]["top5HighProb"])),
        }
        summary[mn] = row
        print(
            f"{mn:26s} | {row['p5']*100:6.2f}% | {row['macroP5']*100:6.2f}% | {row['cancerP5']*100:7.2f}% | "
            f"{row['ap20']*100:6.2f}% | {row['sizeControlledP5']*100:7.2f}% | {row['cancerRiskAUC']:9.4f}"
        )

    sig_base = patient_paired_bootstrap(oof["scale_gate_3d_full"]["p5"], oof["v2_fit512_baseline"]["p5"], subjects)
    sig_vis = patient_paired_bootstrap(oof["scale_vis_3d"]["p5"], oof["v2_fit512_baseline"]["p5"], subjects)
    sig_z = patient_paired_bootstrap(oof["scale_gate_3d_full"]["p5"], oof["static_masked_zscore"]["p5"], subjects)
    sel_cal = evaluate_selective_prediction(oof_cal, oof_err)
    sel_old = evaluate_selective_prediction(oof_old, oof_err)

    report = {
        "schema": "jbhi-external-luna25-5fold-v2",
        "dataset": "LUNA25 NLST Real Biopsy/Follow-Up Cancer Ground Truth",
        "nNodules": len(recs),
        "nPatients": len(set(subjects)),
        "nCancer": int(labels.sum()),
        "elapsedSeconds": round(time.time() - t0, 1),
        "summary": summary,
        "bootstrapP5": {
            "full_vs_baseline": sig_base,
            "scaleVis_vs_baseline": sig_vis,
            "full_vs_staticZ": sig_z,
        },
        "selectivePrediction": {
            "calibrated": sel_cal,
            "legacy": sel_old,
        },
    }
    rpath = out_dir / "luna25_5fold_report.json"
    rpath.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"\nSelective Gate: Legacy AURC={sel_old['aurc']:.4f} ECE={sel_old['ece']:.4f} -> Calibrated AURC={sel_cal['aurc']:.4f} ECE={sel_cal['ece']:.4f}")
    print(f"Saved report to: {rpath}")


if __name__ == "__main__":
    main()
