#!/usr/bin/env python3
"""Exp 9b: Independent Cross-Center Zero-Shot 3D Detection FROC + 5-Rule Anatomy Filter Ablation on European LNDb.

Evaluates the North American LUNA16-pretrained MONAI 3D RetinaNet + 5-Rule Auditable Filter
100% ZERO-SHOT on the independent European clinical cohort LNDb (CHUSJ, Porto, Portugal; zero overlap with LIDC/LUNA16).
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
from scipy import ndimage

from lesion.detection_filter import filter_candidates
from lesion.models import detect, spacing_from_affine
from scripts.evaluate_froc import evaluate as eval_froc

STAGES = (
    ("raw_monai_3d", ()),
    ("+lung_5mm", ("OUTSIDE_LUNG",)),
    ("+size_3mm", ("OUTSIDE_LUNG", "TOO_SMALL")),
    ("+air_hu800", ("OUTSIDE_LUNG", "TOO_SMALL", "AIR")),
    ("+cnms_5mm_scheme", ("OUTSIDE_LUNG", "TOO_SMALL", "AIR", "DUPLICATE")),
)


def _safe_float(val: str | None) -> float | None:
    if val is None or not str(val).strip():
        return None
    try:
        v = float(val)
        return v if math.isfinite(v) else None
    except ValueError:
        return None


def sitk_to_lps_affine(img: sitk.Image) -> np.ndarray:
    """Build 4x4 affine mapping volume index (x, y, z) -> physical LPS coordinates (mm)."""
    sp = np.asarray(img.GetSpacing(), dtype=np.float64)
    origin = np.asarray(img.GetOrigin(), dtype=np.float64)
    direction = np.asarray(img.GetDirection(), dtype=np.float64).reshape(3, 3)
    aff = np.eye(4, dtype=np.float64)
    aff[:3, :3] = direction * sp[None, :]
    aff[:3, 3] = origin
    return aff


def world_lps(affine_lps: np.ndarray, box: list[float]) -> list[float]:
    center = [(box[i] + box[i + 3]) / 2.0 for i in range(3)]
    pt = (np.asarray(affine_lps, dtype=np.float64) @ np.asarray([*center, 1.0]))[:3]
    return [round(float(v), 3) for v in pt]


def fast_thoracic_lung_mask(vol_xyz: np.ndarray, spacing_xyz: list[float]) -> np.ndarray:
    """Fast deterministic 3D Hounsfield lung mask for CT volumes (XYZ order, HU units).

    Downsamples by 2x in-plane for speed (~0.35s/scan), removes exterior background air connected
    to image borders, retains internal thoracic air cavities (1-2 largest components), fills
    internal vessels/nodules via slice-wise hole filling, and upsamples back to exact XYZ shape.
    """
    sx, sy, sz = vol_xyz.shape
    ds = vol_xyz[::2, ::2, :]
    air = ds < -320.0
    # Mark exterior air touching XY borders of each axial slice
    border = np.zeros_like(air, dtype=bool)
    border[0, :, :] = True
    border[-1, :, :] = True
    border[:, 0, :] = True
    border[:, -1, :] = True
    labeled, n_comp = ndimage.label(air)
    if n_comp == 0:
        return np.ones(vol_xyz.shape, dtype=bool)
    ext_labels = set(np.unique(labeled[border & air]).tolist())
    internal = air & (~np.isin(labeled, list(ext_labels)))

    # Keep the largest 1-2 thoracic lung components (> 50 mL each)
    ilbl, ni = ndimage.label(internal)
    if ni == 0:
        return np.ones(vol_xyz.shape, dtype=bool)
    vox_ml = (spacing_xyz[0] * 2.0) * (spacing_xyz[1] * 2.0) * spacing_xyz[2] / 1000.0
    counts = np.bincount(ilbl.ravel())
    counts[0] = 0
    order = np.argsort(-counts)
    keep = [int(c) for c in order[:3] if counts[c] * vox_ml >= 80.0]
    if not keep:
        keep = [int(order[0])]
    lung_ds = np.isin(ilbl, keep)

    # Fill internal vessels and solid/pleural nodules slice-by-slice + mild closing
    for z in range(lung_ds.shape[2]):
        if lung_ds[:, :, z].any():
            lung_ds[:, :, z] = ndimage.binary_fill_holes(lung_ds[:, :, z])
    lung_ds = ndimage.binary_dilation(lung_ds, iterations=2)

    # Nearest-neighbor upsample back to exact (sx, sy, sz)
    ix = np.minimum(np.arange(sx) // 2, lung_ds.shape[0] - 1)
    iy = np.minimum(np.arange(sy) // 2, lung_ds.shape[1] - 1)
    return lung_ds[ix][:, iy, :]


def load_lndb_mhd_index(lndb_dir: Path) -> dict[int, Path]:
    mapping: dict[int, Path] = {}
    for p in lndb_dir.rglob("LNDb-*.mhd"):
        if "extracted_masks" in p.parts or "masks" in p.parts:
            continue
        try:
            lid = int(p.stem.split("-")[1])
            mapping[lid] = p
        except Exception:
            continue
    return mapping


def load_lndb_gt_references(lndb_dir: Path) -> dict[int, list[dict]]:
    """Parse allNods.csv following official LNDb FROC protocol:
    - Multi-reader consensus nodules (>=2 radiologists agreed Nodule==1 and diameter >= 3mm) -> GT positive
    - Single-reader nodules or <3mm nodules -> ignored=True (standard LNDb/LUNA16 irrelevant findings)
    """
    gt_by_scan: dict[int, list[dict]] = {}
    with (lndb_dir / "allNods.csv").open("r", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            lid = int(float(row["LNDbID"]))
            x, y, z = _safe_float(row.get("x")), _safe_float(row.get("y")), _safe_float(row.get("z"))
            if x is None or y is None or z is None:
                continue
            nod_tokens = [t.strip() for t in str(row.get("Nodule", "")).split(",") if t.strip()]
            n_nod_readers = sum(1 for t in nod_tokens if t == "1")
            diam = _safe_float(row.get("DiamEq_Rad")) or _safe_float(row.get("Diam_Text")) or 3.0
            is_consensus = (n_nod_readers >= 2) and (diam >= 3.0)
            gt_by_scan.setdefault(lid, []).append(
                {
                    "referenceId": f"LNDb-{lid:04d}-F{row['FindingID']}",
                    "center": [float(x), float(y), float(z)],
                    "diameterMm": max(3.0, float(diam)),
                    "ignored": not is_consensus,
                    "nReaders": n_nod_readers,
                }
            )
    return gt_by_scan


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--lndb-dir", default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/external/lndb")
    parser.add_argument("--output-dir", default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-lndb-detection-froc")
    parser.add_argument("--bootstrap-samples", type=int, default=1000)
    parser.add_argument("--score-min", type=float, default=0.2)
    parser.add_argument("--max-per-scan", type=int, default=10)
    parser.add_argument("--worker-id", type=int, default=0)
    parser.add_argument("--num-workers", type=int, default=1)
    parser.add_argument("--eval-only", action="store_true")
    args = parser.parse_args()

    t0 = time.time()
    lndb_dir = Path(args.lndb_dir)
    out_dir = Path(args.output_dir)
    cache_dir = out_dir / "cache"
    cache_dir.mkdir(parents=True, exist_ok=True)

    mhd_map = load_lndb_mhd_index(lndb_dir)
    gt_by_scan = load_lndb_gt_references(lndb_dir)
    scan_ids = sorted(set(mhd_map.keys()) & set(gt_by_scan.keys()))
    n_consensus = sum(sum(1 for r in gt_by_scan[s] if not r["ignored"]) for s in scan_ids)
    n_ignored = sum(sum(1 for r in gt_by_scan[s] if r["ignored"]) for s in scan_ids)
    print(
        f"European LNDb Zero-Shot 3D Detection FROC: {len(scan_ids)} scans | "
        f"Consensus GT nodules (>=2 readers, >=3mm)={n_consensus} | Ignored (<2 readers or <3mm)={n_ignored} | "
        f"worker={args.worker_id}/{args.num_workers}",
        flush=True,
    )

    my_scan_ids = [lid for i, lid in enumerate(scan_ids) if (i % args.num_workers) == args.worker_id] if not args.eval_only else []

    cache: dict[int, dict] = {}
    ok_cnt = fail_cnt = 0
    for idx, lid in enumerate(my_scan_ids, 1):
        target = cache_dir / f"LNDb-{lid:04d}.json"
        if target.is_file():
            rec_old = json.loads(target.read_text(encoding="utf-8"))
            if rec_old.get("status") == "OK":
                cache[lid] = rec_old
                ok_cnt += 1
                continue

        s_t0 = time.time()
        try:
            img = sitk.ReadImage(str(mhd_map[lid]))
            volume = sitk.GetArrayFromImage(img).transpose(2, 1, 0).astype(np.float32)
            affine = sitk_to_lps_affine(img)
            spacing = spacing_from_affine(affine)
            lmask = fast_thoracic_lung_mask(volume, spacing)

            det_t0 = time.time()
            raw = detect(volume, affine)
            det_sec = time.time() - det_t0

            filtered = filter_candidates(
                raw["lesions"],
                volume,
                spacing,
                lmask,
                score_min=0.0,
                max_per_scan=max(1, len(raw["lesions"])),
            )
            reasons = {row["lesionId"]: row["suppressionReason"] for row in filtered["suppressed"]}
            candidates = [
                {
                    "lesionId": l["lesionId"],
                    "center": world_lps(affine, l["box"]),
                    "probability": float(l["confidence"]),
                    "reason": reasons.get(l["lesionId"]),
                }
                for l in raw["lesions"]
            ]
            rec = {
                "status": "OK",
                "lndbId": lid,
                "seriesUid": f"LNDb-{lid:04d}",
                "shape": list(volume.shape),
                "spacing": [round(float(x), 4) for x in spacing],
                "lungMaskVoxels": int(lmask.sum()),
                "lungMaskApplied": bool(filtered.get("lungMaskApplied", True)),
                "detectSeconds": round(det_sec, 2),
                "totalSeconds": round(time.time() - s_t0, 2),
                "rawCount": len(candidates),
                "suppressionCounts": filtered.get("suppressionCounts", {}),
                "candidates": candidates,
            }
            target.write_text(json.dumps(rec, ensure_ascii=False), encoding="utf-8")
            cache[lid] = rec
            ok_cnt += 1
        except Exception as exc:
            rec = {"status": "ERROR", "lndbId": lid, "error": str(exc)}
            target.write_text(json.dumps(rec, ensure_ascii=False), encoding="utf-8")
            cache[lid] = rec
            fail_cnt += 1

        if idx % 10 == 0 or idx == len(my_scan_ids):
            print(
                f"[W{args.worker_id} {idx}/{len(my_scan_ids)}] ok={ok_cnt} fail={fail_cnt} last=LNDb-{lid:04d} "
                f"raw={cache[lid].get('rawCount', '-')} dt={cache[lid].get('totalSeconds', '-')}s elapsed={time.time()-t0:.0f}s",
                flush=True,
            )

    if args.num_workers > 1 and not args.eval_only:
        print(f"[W{args.worker_id}] Shard complete (ok={ok_cnt}, fail={fail_cnt}). Run with --eval-only to aggregate.", flush=True)
        return

    full_cache: dict[int, dict] = {}
    for lid in scan_ids:
        target = cache_dir / f"LNDb-{lid:04d}.json"
        if target.is_file():
            full_cache[lid] = json.loads(target.read_text(encoding="utf-8"))
    ok_ids = [lid for lid in scan_ids if full_cache.get(lid, {}).get("status") == "OK"]
    fail_ids = [lid for lid in scan_ids if lid not in set(ok_ids)]

    def build_froc_scans(drop_reasons: tuple[str, ...], working_point: tuple[float, int] | None = None) -> list[dict]:
        drop_set = set(drop_reasons)
        scans = []
        for lid in ok_ids:
            cands = [c for c in full_cache[lid]["candidates"] if c.get("reason") not in drop_set]
            if working_point is not None:
                cands = [c for c in sorted(cands, key=lambda x: -x["probability"]) if c["probability"] >= working_point[0]][: working_point[1]]
            scans.append(
                {
                    "scanId": f"LNDb-{lid:04d}",
                    "references": gt_by_scan[lid],
                    "candidates": [{"center": c["center"], "probability": c["probability"]} for c in cands],
                }
            )
        return scans

    stage_results = {}
    for stage_name, drop_reasons in STAGES:
        scans = build_froc_scans(drop_reasons)
        ev = eval_froc(scans, bootstrap_samples=args.bootstrap_samples, seed=42)
        sat = {str(k): float(v) for k, v in ev["sensitivityAtFalsePositivesPerScan"].items()}
        ci = ev.get("confidenceInterval") or {}
        last = ev["points"][-1] if ev.get("points") else {"sensitivity": 0.0, "falsePositivesPerScan": 0.0}
        stage_results[stage_name] = {
            "cpm": float(ev["cpm"]),
            "cpmCi95": [float(ci.get("lower", 0.0)), float(ci.get("upper", 0.0))],
            "sensitivityAtFpPerScan": sat,
            "maxSensitivity": float(last["sensitivity"]),
            "maxFpPerScan": float(last["falsePositivesPerScan"]),
            "totalCandidates": int(ev["candidateCount"]),
            "avgCandidatesPerScan": round(ev["candidateCount"] / max(len(ok_ids), 1), 3),
        }

    drop_scheme = ("OUTSIDE_LUNG", "TOO_SMALL", "AIR", "DUPLICATE")
    wp_scans = build_froc_scans(drop_scheme, working_point=(args.score_min, args.max_per_scan))
    wp_ev = eval_froc(wp_scans, bootstrap_samples=0, seed=42)
    wp_last = wp_ev["points"][-1] if wp_ev.get("points") else {"sensitivity": 0.0, "falsePositivesPerScan": 0.0}

    raw_cands = stage_results["raw_monai_3d"]["totalCandidates"]
    wp_cands = int(wp_ev["candidateCount"])
    cand_reduction_pct = (1.0 - wp_cands / max(raw_cands, 1)) * 100.0

    report = {
        "schema": "jbhi-lndb-zeroshot-detection-froc-v1",
        "cohort": "European LNDb (CHUSJ, Porto, Portugal; 100% Zero-Shot Cross-Center Transfer from North America LUNA16 MONAI weights)",
        "nScansEvaluated": len(ok_ids),
        "nFailedScans": len(fail_ids),
        "nConsensusGTNodules": sum(sum(1 for r in gt_by_scan[lid] if not r["ignored"]) for lid in ok_ids),
        "nIgnoredFindings": sum(sum(1 for r in gt_by_scan[lid] if r["ignored"]) for lid in ok_ids),
        "elapsedSeconds": round(time.time() - t0, 1),
        "stages": stage_results,
        "workingPoint": {
            "scoreMin": args.score_min,
            "maxPerScan": args.max_per_scan,
            "totalCandidates": wp_cands,
            "avgCandidatesPerScan": round(wp_cands / max(len(ok_ids), 1), 3),
            "candidateReductionVsRawPct": round(cand_reduction_pct, 2),
            "sensitivity": float(wp_last["sensitivity"]),
            "fpPerScan": float(wp_last["falsePositivesPerScan"]),
            "rawMaxSensitivity": float(stage_results["raw_monai_3d"]["maxSensitivity"]),
        },
    }

    rpath = out_dir / "lndb_zeroshot_froc_ablation_report.json"
    rpath.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")

    print("\n================ EXP 9b: EUROPEAN LNDB ZERO-SHOT 3D DETECTION FROC ABLATION ================")
    print(f"{'Stage':20s} | {'Cands/Scan':>10s} | {'CPM':>7s} | {'95% CI':>17s} | {'@0.5FP':>7s} | {'@1FP':>7s} | {'@2FP':>7s} | {'@4FP':>7s} | {'MaxSens':>7s}")
    print("-" * 112)
    for st_name, _ in STAGES:
        ev = stage_results[st_name]
        sens = ev["sensitivityAtFpPerScan"]
        ci = ev["cpmCi95"]
        s05 = sens.get("0.5", 0.0)
        s1 = sens.get("1", sens.get("1.0", 0.0))
        s2 = sens.get("2", sens.get("2.0", 0.0))
        s4 = sens.get("4", sens.get("4.0", 0.0))
        print(
            f"{st_name:20s} | {ev['avgCandidatesPerScan']:10.2f} | {ev['cpm']:7.4f} | "
            f"[{ci[0]:.4f}, {ci[1]:.4f}] | {s05*100:6.2f}% | {s1*100:6.2f}% | {s2*100:6.2f}% | {s4*100:6.2f}% | {ev['maxSensitivity']*100:6.2f}%"
        )
    print(
        f"Working Point (s>={args.score_min}, Top-{args.max_per_scan}): {wp_cands} cands ({wp_cands/max(len(ok_ids),1):.2f}/scan, "
        f"-{cand_reduction_pct:.2f}% vs raw) | Sens={wp_last['sensitivity']*100:.2f}% @ {wp_last['falsePositivesPerScan']:.2f} FP/scan | "
        f"Raw MaxSens={stage_results['raw_monai_3d']['maxSensitivity']*100:.2f}% (100% auditable in suppressed[])"
    )
    print(f"Saved report to: {rpath}")


if __name__ == "__main__":
    main()
