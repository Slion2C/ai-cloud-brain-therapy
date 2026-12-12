#!/usr/bin/env python3
"""Exp 6: Zero-Shot Cross-Dataset External Pathology Validation (LIDC-IDRI -> IDC Lung-Fused-CT-Pathology & SPIE-AAPM).

Trains SCALE-Gate-3D strictly on LIDC-IDRI (zero external fine-tuning, zero external clinical text),
and evaluates zero-shot retrieval & OOD Calibrated Evidence Gating on 12 pathology/diagnosis-confirmed
external CT nodules:
  - IDC Lung-Fused-CT-Pathology: 6 histopathology-verified invasive adenocarcinomas (label=1)
  - SPIE-AAPM (LUNGx): 3 primary lung cancers (label=1) + 3 benign nodules (label=0)
"""
from __future__ import annotations

import json
import time
from pathlib import Path

import numpy as np
import pydicom
from sklearn.metrics import roc_auc_score

from lesion.algorithms import crops, fov_crops
from lesion.dicom import build_volume, read_series
from lesion.jbhi.calibrated_gate import (
    CalibratedEvidenceGate,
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
from lesion.models import ImageEncoder, spacing_from_affine
from scripts.evaluate_sr_proxy_ranking import group, rating


def _extract_idc_case(case_dir: Path) -> dict:
    rec = json.loads((case_dir / "source-record.json").read_text(encoding="utf-8"))
    ct_files = sorted((case_dir / "ct").glob("*.dcm"))
    groups, _ = read_series(ct_files)
    uid = next(iter(groups.keys()))
    items = groups[uid]
    volume, meta = build_volume(items)
    affine = np.asarray(meta["affineLps"], dtype=np.float64)
    spacing = spacing_from_affine(affine)

    # Sort CT items identically to build_volume to map z index by ImagePositionPatient
    first = items[0][0]
    direction = np.asarray(first.ImageOrientationPatient, dtype=float)
    normal = np.cross(direction[:3], direction[3:])
    sorted_ct = sorted(items, key=lambda pair: float(np.dot(np.asarray(pair[0].ImagePositionPatient, float), normal)))
    ct_z_pos = [float(np.dot(np.asarray(ds.ImagePositionPatient, float), normal)) for ds, _ in sorted_ct]

    # Map slice-wise SEG files onto nearest CT z-index and find foreground voxels
    xs, ys, zs = [], [], []
    voxel_count = 0
    for seg_p in sorted((case_dir / "seg").glob("*.dcm")):
        ds = pydicom.dcmread(seg_p)
        arr = ds.pixel_array
        if arr.ndim != 2:
            continue
        # Background is the most frequent value (0 or min)
        bg = int(np.min(arr))
        fg = arr > bg
        if not fg.any():
            continue
        pos = float(np.dot(np.asarray(ds.ImagePositionPatient, float), normal))
        z_idx = int(np.argmin(np.abs(np.asarray(ct_z_pos) - pos)))
        r_idx, c_idx = np.nonzero(fg)
        # DICOM pixel_array is (row=Y, col=X); volume is (X, Y, Z)
        xs.extend([int(c_idx.min()), int(c_idx.max()) + 1])
        ys.extend([int(r_idx.min()), int(r_idx.max()) + 1])
        zs.extend([z_idx, z_idx + 1])
        voxel_count += int(fg.sum())

    if not xs:
        raise ValueError(f"No foreground mask voxels found in {case_dir.name}")
    box = [float(min(xs)), float(min(ys)), float(min(zs)), float(max(xs)), float(max(ys)), float(max(zs))]
    return {
        "cohort": "IDC-Lung-Fused-CT-Pathology",
        "caseId": case_dir.name,
        "label": 1,  # All 6 cases are histopathology-confirmed invasive adenocarcinoma
        "diagnosis": "Invasive Adenocarcinoma (Histopathology)",
        "box": box,
        "voxelCount": voxel_count,
        "volume": volume,
        "spacing": spacing,
        "clinical": rec.get("clinical") or {},
    }


def _extract_spie_case(case_dir: Path) -> dict:
    rec = json.loads((case_dir / "source-record.json").read_text(encoding="utf-8"))
    clin = rec.get("clinical") or {}
    diag = str(clin.get("final_diagnosis", "")).strip()
    label = 1 if "cancer" in diag.lower() or "malignant" in diag.lower() else 0

    ct_files = sorted((case_dir / "ct").glob("*.dcm"))
    groups, _ = read_series(ct_files)
    uid = next(iter(groups.keys()))
    items = groups[uid]
    volume, meta = build_volume(items)
    affine = np.asarray(meta["affineLps"], dtype=np.float64)
    spacing = spacing_from_affine(affine)

    first = items[0][0]
    direction = np.asarray(first.ImageOrientationPatient, dtype=float)
    normal = np.cross(direction[:3], direction[3:])
    sorted_ct = sorted(items, key=lambda pair: float(np.dot(np.asarray(pair[0].ImagePositionPatient, float), normal)))
    sop_to_z = {str(ds.SOPInstanceUID): z for z, (ds, _) in enumerate(sorted_ct)}

    seg_p = next((case_dir / "seg").glob("*.dcm"))
    seg_ds = pydicom.dcmread(seg_p)
    seg_arr = seg_ds.pixel_array  # [num_frames, H, W]
    if seg_arr.ndim == 2:
        seg_arr = seg_arr[None, :, :]
    frames = seg_ds.get("PerFrameFunctionalGroupsSequence", [])

    # Prefer segment 2 (nodule) if present, else any non-empty segment
    seg_nums = [int(f.SegmentIdentificationSequence[0].ReferencedSegmentNumber) for f in frames]
    target_seg = 2 if 2 in seg_nums else seg_nums[0]

    # Build full 3D binary mask in (X, Y, Z) and isolate the connected component nearest clinical nodule center
    from scipy.ndimage import label as cc_label
    mask3d = np.zeros(volume.shape, dtype=bool)
    for f_idx, frame in enumerate(frames):
        snum = int(frame.SegmentIdentificationSequence[0].ReferencedSegmentNumber)
        if snum != target_seg:
            continue
        src_sop = str(frame.DerivationImageSequence[0].SourceImageSequence[0].ReferencedSOPInstanceUID)
        if src_sop not in sop_to_z:
            continue
        fg = seg_arr[f_idx] > 0
        if fg.any():
            # DICOM (row=Y, col=X) -> volume (X, Y, Z)
            mask3d[:, :, sop_to_z[src_sop]] |= fg.T

    # Parse clinical center (x, y, InstanceNumber -> z)
    xy_str = str(clin.get("nodule_center_xy_position", ""))
    cx, cy = [float(v.strip()) for v in xy_str.split(",")]
    inst_num = int(float(str(clin.get("nodule_center_image", "0")).strip()))
    inst_to_z = {int(ds.get("InstanceNumber", -1)): z for z, (ds, _) in enumerate(sorted_ct)}
    cz = float(inst_to_z.get(inst_num, max(0, min(volume.shape[2] - 1, inst_num - 1))))

    labeled, n_cc = cc_label(mask3d)
    best_mask = None
    best_dist = 1e9
    for cc_id in range(1, n_cc + 1):
        pts = np.argwhere(labeled == cc_id)
        if len(pts) < 5:
            continue
        # Min physical distance from component voxels to clinical center
        diff = (pts - np.asarray([[cx, cy, cz]])) * np.asarray(spacing)[None, :]
        d_mm = float(np.min(np.linalg.norm(diff, axis=1)))
        if d_mm < best_dist:
            best_dist = d_mm
            best_mask = pts

    if best_mask is not None and best_dist <= 20.0:
        lo = best_mask.min(axis=0)
        hi = best_mask.max(axis=0) + 1
        box = [float(lo[0]), float(lo[1]), float(lo[2]), float(hi[0]), float(hi[1]), float(hi[2])]
        voxel_count = int(len(best_mask))
    else:
        # Fallback: 16mm isotropic physical ROI centered on verified clinical coordinate
        rx, ry, rz = 8.0 / spacing[0], 8.0 / spacing[1], max(1.5, 8.0 / spacing[2])
        box = [
            max(0.0, cx - rx), max(0.0, cy - ry), max(0.0, cz - rz),
            min(float(volume.shape[0]), cx + rx), min(float(volume.shape[1]), cy + ry), min(float(volume.shape[2]), cz + rz),
        ]
        voxel_count = None
    return {
        "cohort": "SPIE-AAPM-LUNGx",
        "caseId": case_dir.name,
        "label": label,
        "diagnosis": diag,
        "box": box,
        "voxelCount": voxel_count,
        "volume": volume,
        "spacing": spacing,
        "clinical": clin,
    }


def main() -> None:
    t0 = time.time()
    base = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion")
    lidc_cache = base / "artifacts/jbhi-3d-dualfov-physics-300/cache"
    out_dir = base / "artifacts/jbhi-external-pathology-zeroshot"
    out_dir.mkdir(parents=True, exist_ok=True)

    # 1. Load LIDC-IDRI 3D gallery & split into 80% gallery/encoder-train + 20% calibration/fusion-train (strictly patient-disjoint)
    all_rec = json.loads((lidc_cache / "extracted_records.json").read_text(encoding="utf-8"))
    all_fit = np.load(lidc_cache / "e_fit512.npy")
    all_fov = np.load(lidc_cache / "e_fov32_64.npy")
    all_g10 = np.load(lidc_cache / "geom10.npy")
    all_p6 = np.load(lidc_cache / "phys6.npy")

    keep, lbls = [], []
    for i, r in enumerate(all_rec):
        g = group(rating(r))
        if g in ("low", "high"):
            keep.append(i)
            lbls.append(1 if g == "high" else 0)
    lidc_recs = [all_rec[i] for i in keep]
    lidc_fit = all_fit[keep]
    lidc_fov = all_fov[keep]
    lidc_g16 = np.concatenate([all_g10[keep], all_p6[keep]], axis=1).astype(np.float32)
    lidc_labels = np.asarray(lbls, dtype=np.int64)
    lidc_subjs = [r["subjectId"] for r in lidc_recs]
    lidc_cids = [r["caseId"] for r in lidc_recs]

    uniq_pats = sorted(set(lidc_subjs))
    rng = np.random.default_rng(42)
    perm_pats = list(uniq_pats)
    rng.shuffle(perm_pats)
    n_cal_pats = max(1, int(0.2 * len(perm_pats)))
    cal_pats = set(perm_pats[:n_cal_pats])
    tr_idx = np.asarray([i for i, s in enumerate(lidc_subjs) if s not in cal_pats], dtype=np.int64)
    cal_idx = np.asarray([i for i, s in enumerate(lidc_subjs) if s in cal_pats], dtype=np.int64)
    print(f"LIDC train gallery: {len(tr_idx)} nodules | LIDC cal split: {len(cal_idx)} nodules", flush=True)

    # 2. Extract and GPU-encode all 12 external pathology/diagnosis cases (ZERO text attributes!)
    ext_raw = []
    for pdir in sorted((base / "datasets/idc-lung-fused-ct-pathology-reviewed").iterdir()):
        if pdir.is_dir() and (pdir / "ct").is_dir():
            ext_raw.append(_extract_idc_case(pdir))
    for pdir in sorted((base / "datasets/spie-selected").iterdir()):
        if pdir.is_dir() and (pdir / "ct").is_dir():
            ext_raw.append(_extract_spie_case(pdir))
    print(f"Loaded {len(ext_raw)} external pathology/diagnosis cases (malignant={sum(x['label'] for x in ext_raw)}, benign={sum(1-x['label'] for x in ext_raw)})", flush=True)

    ext_fit_l, ext_fov_l, ext_g16_l = [], [], []
    with ImageEncoder() as encoder:
        for item in ext_raw:
            vol, box, sp = item["volume"], item["box"], item["spacing"]
            v_fit = encoder.encode_lesion(crops(vol, box, sp))
            v_fov = encoder.encode_lesion(fov_crops(vol, box, sp))
            g10 = extract_box_geometry(box, sp, voxel_count=item["voxelCount"])
            p6 = extract_volume_physics(vol, box, sp, lung_mask=None)
            ext_fit_l.append(v_fit)
            ext_fov_l.append(v_fov)
            ext_g16_l.append(np.concatenate([g10, p6], axis=0))
            del item["volume"]

    ext_fit = np.stack(ext_fit_l, axis=0).astype(np.float32)
    ext_fov = np.stack(ext_fov_l, axis=0).astype(np.float32)
    ext_g16 = np.stack(ext_g16_l, axis=0).astype(np.float32)
    ext_labels = np.asarray([x["label"] for x in ext_raw], dtype=np.int64)

    # 3. Train SCALE-Gate-3D strictly on LIDC train + cal (zero-attr 4-channel imaging+physics fusion)
    g_m = lidc_g16[tr_idx].mean(axis=0)
    g_s = lidc_g16[tr_idx].std(axis=0)
    g_s[g_s < 1e-6] = 1.0
    lidc_g16_norm = ((lidc_g16 - g_m) / g_s).astype(np.float32)
    ext_g16_norm = ((ext_g16 - g_m) / g_s).astype(np.float32)

    sc_cfg = ScaleEncoderConfig(
        visual_dim=1024, geom_dim=16, aux_visual_dim=0, seed=42,
    )
    sc_model, gm, gs = train_scale_encoder(lidc_fit[tr_idx], lidc_g16[tr_idx], lidc_labels[tr_idx], cfg=sc_cfg)
    lidc_sc = encode_scale_aware(sc_model, lidc_fit, lidc_g16, gm, gs)
    ext_sc = encode_scale_aware(sc_model, ext_fit, ext_g16, gm, gs)

    def make_4ch(q_sc, q_fit, q_fov, q_g16n, gal_idx):
        s0 = lidc_sc[gal_idx] @ q_sc
        s1 = lidc_fit[gal_idx] @ q_fit
        s2 = lidc_fov[gal_idx] @ q_fov
        s3 = -np.linalg.norm(lidc_g16_norm[gal_idx] - q_g16n[None, :], axis=1)
        raw = np.stack([s0, s1, s2, s3], axis=1).astype(np.float32)
        av = np.ones_like(raw, dtype=np.float32)
        z = masked_channel_zscore(raw, av)
        top2 = np.partition(s0, -2)[-2:]
        qs = np.asarray([float(np.max(s0)), float(top2[-1] - top2[-2]), float(np.max(s2)), float(q_g16n[4]), float(q_g16n[11])], dtype=np.float32)
        return z, av, qs, raw

    # Train 4-channel zero-attr MN-GateFusion + CalibratedEvidenceGate on LIDC cal split
    pos_r = float(lidc_labels[cal_idx].mean())
    w_pos, w_neg = 0.5 / max(pos_r, 1e-3), 0.5 / max(1.0 - pos_r, 1e-3)
    cal_items = []
    gal_high = (lidc_labels[tr_idx] == 1).astype(np.float32)
    for qi in cal_idx:
        z, av, qs, raw = make_4ch(lidc_sc[qi], lidc_fit[qi], lidc_fov[qi], lidc_g16_norm[qi], tr_idx)
        rel = (lidc_labels[tr_idx] == lidc_labels[qi]).astype(np.float32)
        cal_items.append({"scores": z, "avail": av, "query_state": qs, "relevance": rel, "gallery_high": gal_high, "query_label": int(lidc_labels[qi]), "query_weight": w_pos if lidc_labels[qi] == 1 else w_neg, "raw": raw})

    f_cfg = FusionConfig(
        num_channels=4, query_state_dim=5, modality_dropout_max=0.5, mandatory_channels=(0, 1), seed=42,
    )
    f_model, st_m, st_s = train_mn_fusion(cal_items, f_cfg)

    # Fit CalibratedEvidenceGate on LIDC cal split
    u_cal_list, e_cal_list = [], []
    for qi, it in zip(cal_idx, cal_items):
        fv, _ = predict_mn_fusion(f_model, it["scores"], it["avail"], it["query_state"], st_m, st_s)
        ord_f = np.argsort(-fv, kind="stable")
        p5 = float((lidc_labels[tr_idx[ord_f[:5]]] == lidc_labels[qi]).mean())
        ch_r = {
            "visual": [lidc_cids[int(tr_idx[j])] for j in np.argsort(-it["scores"][:, 0], kind="stable")[:10]],
            "fit": [lidc_cids[int(tr_idx[j])] for j in np.argsort(-it["scores"][:, 1], kind="stable")[:10]],
            "fov": [lidc_cids[int(tr_idx[j])] for j in np.argsort(-it["scores"][:, 2], kind="stable")[:10]],
            "phys": [lidc_cids[int(tr_idx[j])] for j in np.argsort(-it["scores"][:, 3], kind="stable")[:10]],
        }
        u_cal_list.append(
            extract_uncertainty_features(fv, ch_r, lidc_sc[tr_idx[ord_f[:5]]], float(np.max(it["raw"][:, 0])), 4, 4, reference_channel="visual")
        )
        e_cal_list.append(1.0 if p5 < 0.6 else 0.0)
    u_cal = np.stack(u_cal_list, axis=0)
    gate = CalibratedEvidenceGate(l2_reg=2.0).fit(u_cal, np.asarray(e_cal_list))
    in_dist_risks = gate.predict_risk(u_cal)
    in_dist_ood = u_cal[:, 4]

    # 4. Evaluate Zero-Shot on all 12 external pathology/diagnosis cases against LIDC gallery
    eval_methods = ("v2_fit512_baseline", "v3_fov32_64_baseline", "scale_vis_3d", "scale_gate_3d_zero_attr")
    per_case = []
    method_p5 = {m: [] for m in eval_methods}
    method_p10 = {m: [] for m in eval_methods}
    method_prob = {m: [] for m in eval_methods}
    ext_risks, ext_oods = [], []

    for i, item in enumerate(ext_raw):
        z, av, qs, raw = make_4ch(ext_sc[i], ext_fit[i], ext_fov[i], ext_g16_norm[i], tr_idx)
        fv, _ = predict_mn_fusion(f_model, z, av, qs, st_m, st_s)
        s_map = {
            "v2_fit512_baseline": raw[:, 1],
            "v3_fov32_64_baseline": raw[:, 2],
            "scale_vis_3d": raw[:, 0],
            "scale_gate_3d_zero_attr": fv,
        }
        row_out = {"cohort": item["cohort"], "caseId": item["caseId"], "label": int(item["label"]), "diagnosis": item["diagnosis"], "metrics": {}}
        for mn, sv in s_map.items():
            ord_s = np.argsort(-sv, kind="stable")
            rel = (lidc_labels[tr_idx[ord_s]] == item["label"]).astype(np.float64)
            p5 = float(rel[:5].mean())
            p10 = float(rel[:10].mean())
            top20 = ord_s[:20]
            ts = sv[top20] - np.max(sv[top20])
            tw = np.exp(ts / max(float(np.std(ts)), 0.1))
            prob = float(np.sum((lidc_labels[tr_idx[top20]] == 1) * tw) / np.sum(tw))
            method_p5[mn].append(p5)
            method_p10[mn].append(p10)
            method_prob[mn].append(prob)
            row_out["metrics"][mn] = {"p5": round(p5, 4), "p10": round(p10, 4), "maligProb": round(prob, 4)}

        ord_f = np.argsort(-fv, kind="stable")
        ch_r = {
            "visual": [lidc_cids[int(tr_idx[j])] for j in np.argsort(-z[:, 0], kind="stable")[:10]],
            "fit": [lidc_cids[int(tr_idx[j])] for j in np.argsort(-z[:, 1], kind="stable")[:10]],
            "fov": [lidc_cids[int(tr_idx[j])] for j in np.argsort(-z[:, 2], kind="stable")[:10]],
            "phys": [lidc_cids[int(tr_idx[j])] for j in np.argsort(-z[:, 3], kind="stable")[:10]],
        }
        u_ext = extract_uncertainty_features(fv, ch_r, lidc_sc[tr_idx[ord_f[:5]]], float(np.max(raw[:, 0])), 4, 4, reference_channel="visual")
        r_ext = float(gate.predict_risk(u_ext.reshape(1, -1))[0])
        ext_risks.append(r_ext)
        ext_oods.append(float(u_ext[4]))
        row_out["gateRisk"] = round(r_ext, 4)
        row_out["oodDistance"] = round(float(u_ext[4]), 4)
        per_case.append(row_out)

    print("\n================ EXP 6: EXTERNAL ZERO-SHOT PATHOLOGY VALIDATION (N=12: 6 IDC + 6 SPIE) ================")
    print(f"{'Method':26s} | {'All P@5':>8s} | {'All P@10':>8s} | {'IDC P@5':>8s} | {'SPIE P@5':>8s} | {'AUC':>7s}")
    print("-" * 82)
    summary = {}
    for mn in eval_methods:
        all_p5 = float(np.mean(method_p5[mn]))
        all_p10 = float(np.mean(method_p10[mn]))
        idc_p5 = float(np.mean(method_p5[mn][:6]))
        spie_p5 = float(np.mean(method_p5[mn][6:]))
        auc = float(roc_auc_score(ext_labels, method_prob[mn]))
        summary[mn] = {"allP5": all_p5, "allP10": all_p10, "idcP5": idc_p5, "spieP5": spie_p5, "auc": auc}
        print(f"{mn:26s} | {all_p5*100:7.2f}% | {all_p10*100:7.2f}% | {idc_p5*100:7.2f}% | {spie_p5*100:7.2f}% | {auc:7.4f}")

    print("\n================ PER-CASE EXTERNAL PATHOLOGY BREAKDOWN ================")
    for r in per_case:
        print(
            f"{r['caseId']:15s} ({r['diagnosis'][:22]:22s}) | BaseP5={r['metrics']['v2_fit512_baseline']['p5']*100:5.1f}% -> "
            f"SG3D P5={r['metrics']['scale_gate_3d_zero_attr']['p5']*100:5.1f}% | GateRisk={r['gateRisk']:.3f} | OOD={r['oodDistance']:.3f}"
        )

    ood_summary = {
        "inDistMeanRisk": round(float(np.mean(in_dist_risks)), 4),
        "externalMeanRisk": round(float(np.mean(ext_risks)), 4),
        "inDistMeanOOD": round(float(np.mean(in_dist_ood)), 4),
        "externalMeanOOD": round(float(np.mean(ext_oods)), 4),
    }
    print("\nOOD Shift Detection:", json.dumps(ood_summary))

    report = {
        "schema": "jbhi-external-pathology-zeroshot-v1",
        "elapsedSeconds": round(time.time() - t0, 2),
        "summary": summary,
        "oodShift": ood_summary,
        "cases": per_case,
    }
    rpath = out_dir / "external_pathology_zeroshot_report.json"
    rpath.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"Saved report to: {rpath}")


if __name__ == "__main__":
    main()
