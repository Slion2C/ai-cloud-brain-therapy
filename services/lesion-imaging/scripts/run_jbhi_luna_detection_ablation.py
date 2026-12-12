#!/usr/bin/env python3
"""Exp 4: Real 3D MONAI RetinaNet + 5-Rule Anatomy Filter Ablation on LUNA16-matched CT-300 scans.

Evaluates all LUNA16 scans present in lidc-idri-ct-300 (277 scans: 217 with 451 GT nodules + 60 negative scans)
using exact LUNA16 FROC / CPM protocol, official LUNA16 lung masks, and resumable per-scan JSON caching.
"""
from __future__ import annotations

import argparse
import csv
import json
import time
import zipfile
from pathlib import Path

import numpy as np
import pydicom
import SimpleITK as sitk

from lesion.detection_filter import filter_candidates
from lesion.dicom import build_volume, read_series
from lesion.models import detect, spacing_from_affine
from scripts.evaluate_froc import evaluate as eval_froc

STAGES = (
    ("raw_monai_3d", ()),
    ("+lung_5mm", ("OUTSIDE_LUNG",)),
    ("+size_3mm", ("OUTSIDE_LUNG", "TOO_SMALL")),
    ("+air_hu800", ("OUTSIDE_LUNG", "TOO_SMALL", "AIR")),
    ("+cnms_5mm_scheme", ("OUTSIDE_LUNG", "TOO_SMALL", "AIR", "DUPLICATE")),
)


def world_lps(affine_lps: np.ndarray, box: list[float]) -> list[float]:
    center = [(box[i] + box[i + 3]) / 2.0 for i in range(3)]
    pt = (np.asarray(affine_lps, dtype=np.float64) @ np.asarray([*center, 1.0]))[:3]
    return [round(float(v), 3) for v in pt]


def load_aligned_lung_mask(mhd_path: Path, vol_shape: tuple[int, int, int], affine_lps: list[list[float]]) -> np.ndarray:
    """Physically resample LUNA16 .mhd lung mask (LPS) onto the exact DICOM volume XYZ grid."""
    img = sitk.ReadImage(str(mhd_path))
    aff = np.asarray(affine_lps, dtype=np.float64)
    spacing = np.linalg.norm(aff[:3, :3], axis=0)
    direction_mat = aff[:3, :3] / spacing[None, :]
    origin = aff[:3, 3]

    ref = sitk.Image(int(vol_shape[0]), int(vol_shape[1]), int(vol_shape[2]), sitk.sitkUInt8)
    ref.SetSpacing(tuple(float(s) for s in spacing))
    ref.SetOrigin(tuple(float(o) for o in origin))
    # SimpleITK Direction is row-major 3x3 matrix mapping index(x,y,z) -> physical LPS
    ref.SetDirection(tuple(float(v) for v in direction_mat.reshape(-1)))

    resampler = sitk.ResampleImageFilter()
    resampler.SetReferenceImage(ref)
    resampler.SetInterpolator(sitk.sitkNearestNeighbor)
    resampler.SetDefaultPixelValue(0)
    aligned = resampler.Execute(img)
    # sitk.GetArrayFromImage returns (Z, Y, X) -> transpose to (X, Y, Z)
    arr_zyx = sitk.GetArrayFromImage(aligned)
    return (arr_zyx.transpose(2, 1, 0) > 0)


def build_series_index(ct_root: Path) -> dict[str, tuple[str, Path]]:
    series_map: dict[str, tuple[str, Path]] = {}
    for pat_dir in sorted(p for p in ct_root.iterdir() if p.is_dir()):
        dcm_dirs = sorted({d.parent for d in pat_dir.rglob("*.dcm")})
        for ddir in dcm_dirs:
            first = next(ddir.glob("*.dcm"), None)
            if first is None:
                continue
            try:
                ds = pydicom.dcmread(first, stop_before_pixels=True)
                suid = str(ds.get("SeriesInstanceUID", ""))
                if suid:
                    series_map[suid] = (pat_dir.name, ddir)
            except Exception:
                continue
    return series_map


def load_ignored_refs(staged_root: Path, patient: str, affine_lps: list[list[float]], refs: list[dict]) -> list[dict]:
    """Approximate LUNA16 irrelevant findings (<3-reader LIDC nodules) from staged reader annotations."""
    p = staged_root / patient / "patient-result.json"
    if not p.is_file():
        return []
    rows = []
    aff = np.asarray(affine_lps, dtype=np.float64)
    sp_xy = np.linalg.norm(aff[:3, :2], axis=0)
    try:
        data = json.loads(p.read_text(encoding="utf-8"))
    except Exception:
        return []
    for a in data.get("readerAnnotations", []):
        box = a.get("box")
        if not box or len(box) != 6:
            continue
        centre = world_lps(aff, box)
        if any(np.linalg.norm(np.subtract(centre, r["center"])) <= r["diameterMm"] / 2.0 for r in refs):
            continue
        size_xy = [float(box[3] - box[0]) * float(sp_xy[0]), float(box[4] - box[1]) * float(sp_xy[1])]
        rows.append(
            {
                "referenceId": f"ignored-{a.get('annotationId', len(rows))}",
                "center": centre,
                "diameterMm": max(3.0, float(max(size_xy))),
                "ignored": True,
            }
        )
    return rows


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument(
        "--ct-root",
        default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/aic-datasets/lidc-idri-ct-300",
    )
    parser.add_argument(
        "--staged-root",
        default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/aic-datasets/lidc-staging-300",
    )
    parser.add_argument(
        "--luna-dir",
        default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/external/luna16",
    )
    parser.add_argument(
        "--output-dir",
        default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-luna-ablation-277",
    )
    parser.add_argument("--bootstrap-samples", type=int, default=1000)
    parser.add_argument("--score-min", type=float, default=0.2)
    parser.add_argument("--max-per-scan", type=int, default=10)
    args = parser.parse_args()

    t0 = time.time()
    ct_root = Path(args.ct_root)
    staged_root = Path(args.staged_root)
    luna_dir = Path(args.luna_dir)
    out_dir = Path(args.output_dir)
    cache_dir = out_dir / "cache"
    cache_dir.mkdir(parents=True, exist_ok=True)

    # Ensure seg-lungs-LUNA16.zip is extracted
    seg_dir = luna_dir / "seg-lungs-LUNA16"
    if not seg_dir.is_dir() or len(list(seg_dir.glob("*.mhd"))) < 800:
        print(f"Extracting {luna_dir / 'seg-lungs-LUNA16.zip'} ...", flush=True)
        with zipfile.ZipFile(luna_dir / "seg-lungs-LUNA16.zip", "r") as zf:
            zf.extractall(luna_dir)
    seg_mhds = {p.stem: p for p in seg_dir.glob("*.mhd")}
    print(f"Available LUNA16 lung masks: {len(seg_mhds)}", flush=True)

    # Load official LUNA16 GT annotations
    gt_by_uid: dict[str, list[dict]] = {}
    with (luna_dir / "annotations.csv").open("r", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            uid = row["seriesuid"].strip()
            gt_by_uid.setdefault(uid, []).append(
                {
                    "referenceId": f"n{len(gt_by_uid.get(uid, []))}",
                    "center": [float(row["coordX"]), float(row["coordY"]), float(row["coordZ"])],
                    "diameterMm": float(row["diameter_mm"]),
                    "ignored": False,
                }
            )

    series_map = build_series_index(ct_root)
    # Official LUNA16 scans present in ct-300 = all series whose UID is in the 888 LUNA16 scans (seg_mhds)
    luna_uids = sorted(set(series_map.keys()) & set(seg_mhds.keys()))
    n_pos_scans = sum(1 for u in luna_uids if u in gt_by_uid)
    n_gt_nodules = sum(len(gt_by_uid.get(u, [])) for u in luna_uids)
    print(
        f"Matched official LUNA16 scans in CT-300: {len(luna_uids)} "
        f"(positive scans={n_pos_scans}, negative scans={len(luna_uids)-n_pos_scans}, GT nodules={n_gt_nodules})",
        flush=True,
    )

    cache: dict[str, dict] = {}
    ok_cnt = fail_cnt = 0
    for idx, uid in enumerate(luna_uids, 1):
        target = cache_dir / f"{uid}.json"
        if target.is_file():
            cache[uid] = json.loads(target.read_text(encoding="utf-8"))
            if cache[uid].get("status") == "OK":
                ok_cnt += 1
            else:
                fail_cnt += 1
            continue

        pat, ddir = series_map[uid]
        s_t0 = time.time()
        try:
            dcm_files = sorted(ddir.glob("*.dcm"))
            groups, _ = read_series(dcm_files)
            volume, meta = build_volume(groups[uid])
            affine = meta["affineLps"]
            spacing = spacing_from_affine(affine)
            lmask = load_aligned_lung_mask(seg_mhds[uid], volume.shape, affine)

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
            refs = gt_by_uid.get(uid, [])
            ignored = load_ignored_refs(staged_root, pat, affine, refs)
            rec = {
                "status": "OK",
                "uid": uid,
                "patient": pat,
                "shape": list(volume.shape),
                "spacing": spacing,
                "lungMaskVoxels": int(lmask.sum()),
                "lungMaskApplied": bool(filtered["lungMaskApplied"]),
                "rawCount": len(raw["lesions"]),
                "suppressionCounts": filtered["suppressionCounts"],
                "candidates": candidates,
                "ignored": ignored,
                "detSeconds": round(det_sec, 3),
                "totalSeconds": round(time.time() - s_t0, 3),
            }
            ok_cnt += 1
        except Exception as exc:
            rec = {"status": "FAILED", "uid": uid, "patient": pat, "error": str(exc), "candidates": [], "ignored": []}
            fail_cnt += 1
        target.write_text(json.dumps(rec), encoding="utf-8")
        cache[uid] = rec
        if idx % 20 == 0 or idx == len(luna_uids):
            print(
                f"Progress {idx}/{len(luna_uids)} | OK={ok_cnt}, FAIL={fail_cnt} | "
                f"last={pat} ({rec.get('status')}, raw={rec.get('rawCount', 0)}, {rec.get('totalSeconds', 0)}s) | "
                f"elapsed={time.time()-t0:.1f}s",
                flush=True,
            )

    def build_froc_scans(drop_reasons: tuple[str, ...], working_point: tuple[float, int] | None = None) -> list[dict]:
        scans = []
        for uid in luna_uids:
            row = cache[uid]
            refs = list(gt_by_uid.get(uid, [])) + list(row.get("ignored", []))
            cands = (
                []
                if row["status"] != "OK"
                else [c for c in row["candidates"] if c.get("reason") not in drop_reasons]
            )
            if working_point is not None:
                cands = [c for c in sorted(cands, key=lambda x: -x["probability"]) if c["probability"] >= working_point[0]][: working_point[1]]
            scans.append(
                {
                    "scanId": uid,
                    "references": refs,
                    "candidates": [{"center": c["center"], "probability": c["probability"]} for c in cands],
                }
            )
        return scans

    ablation_results = {}
    print("\n================ EXP 4: LUNA16 FROC & 5-RULE ANATOMY FILTER ABLATION ================")
    print(f"{'Stage':24s} | {'CPM':>7s} | {'95% CI':>17s} | {'Sens@1FP':>8s} | {'Sens@2FP':>8s} | {'Sens@4FP':>8s} | {'MaxSens':>7s} | {'Cand/Scan':>9s}")
    print("-" * 108)
    for name, drop_reasons in STAGES:
        scans = build_froc_scans(drop_reasons)
        res = eval_froc(scans, bootstrap_samples=args.bootstrap_samples, seed=42)
        s = {str(k): v for k, v in res["sensitivityAtFalsePositivesPerScan"].items()}
        last = res["points"][-1] if res["points"] else {"sensitivity": 0.0, "falsePositivesPerScan": 0.0}
        ci = res.get("confidenceInterval") or {}
        ci_lo = ci.get("lower", 0.0)
        ci_hi = ci.get("upper", 0.0)
        c_per_scan = res["candidateCount"] / max(res["scanCount"], 1)
        s1 = s.get("1.0", s.get("1", 0.0))
        s2 = s.get("2.0", s.get("2", 0.0))
        s4 = s.get("4.0", s.get("4", 0.0))
        ablation_results[name] = {
            "cpm": round(res["cpm"], 4),
            "ci95": [round(ci_lo, 4), round(ci_hi, 4)],
            "sensitivityAt": {k: round(v, 4) for k, v in s.items()},
            "maxSensitivity": round(last["sensitivity"], 4),
            "fpPerScanAtMaxSensitivity": round(last["falsePositivesPerScan"], 2),
            "candidatesPerScan": round(c_per_scan, 2),
        }
        print(
            f"{name:24s} | {res['cpm']:7.4f} | [{ci_lo:6.4f}, {ci_hi:6.4f}] | "
            f"{s1:8.4f} | {s2:8.4f} | {s4:8.4f} | {last['sensitivity']:7.4f} | {c_per_scan:9.2f}"
        )

    # Working point + Suppressed[] Recovery Audit
    wp_scans = build_froc_scans(("OUTSIDE_LUNG", "TOO_SMALL", "AIR", "DUPLICATE"), working_point=(args.score_min, args.max_per_scan))
    wp_res = eval_froc(wp_scans, bootstrap_samples=0)
    wp_last = wp_res["points"][-1] if wp_res["points"] else {"sensitivity": 0.0, "falsePositivesPerScan": 0.0}

    # Audit how many GT nodules missed by working point are still preserved in suppressed[]
    suppressed_gt_by_reason: dict[str, int] = {}
    total_gt = 0
    kept_gt = 0
    recoverable_gt = 0
    total_raw_cands = 0
    total_wp_cands = 0
    for uid in luna_uids:
        row = cache[uid]
        refs = gt_by_uid.get(uid, [])
        total_gt += len(refs)
        if row["status"] != "OK":
            continue
        all_cands = row["candidates"]
        total_raw_cands += len(all_cands)
        scheme_kept = [c for c in all_cands if c.get("reason") is None]
        wp_kept = [c for c in sorted(scheme_kept, key=lambda x: -x["probability"]) if c["probability"] >= args.score_min][: args.max_per_scan]
        total_wp_cands += len(wp_kept)
        wp_ids = {c["lesionId"] for c in wp_kept}
        sup_cands = [c for c in all_cands if c["lesionId"] not in wp_ids]

        for r in refs:
            hit_wp = any(np.linalg.norm(np.subtract(c["center"], r["center"])) <= r["diameterMm"] / 2.0 for c in wp_kept)
            if hit_wp:
                kept_gt += 1
            else:
                # Check if recoverable in suppressed[]
                hits_sup = [c for c in sup_cands if np.linalg.norm(np.subtract(c["center"], r["center"])) <= r["diameterMm"] / 2.0]
                if hits_sup:
                    recoverable_gt += 1
                    best_c = max(hits_sup, key=lambda x: x["probability"])
                    reason = best_c.get("reason") or ("LOW_SCORE" if best_c["probability"] < args.score_min else "RANK_LIMIT")
                    suppressed_gt_by_reason[reason] = suppressed_gt_by_reason.get(reason, 0) + 1

    wp_summary = {
        "scoreMin": args.score_min,
        "maxPerScan": args.max_per_scan,
        "sensitivity": round(wp_last["sensitivity"], 4),
        "fpPerScan": round(wp_last["falsePositivesPerScan"], 2),
        "candidatesPerScan": round(total_wp_cands / max(len(luna_uids), 1), 2),
        "rawCandidatesPerScan": round(total_raw_cands / max(len(luna_uids), 1), 2),
        "candidateReductionPct": round(100.0 * (1.0 - total_wp_cands / max(total_raw_cands, 1)), 2),
        "totalGTNodules": total_gt,
        "gtDetectedAtWorkingPoint": kept_gt,
        "gtRecoverableInSuppressed": recoverable_gt,
        "auditableRecallWithSuppressed": round((kept_gt + recoverable_gt) / max(total_gt, 1), 4),
        "suppressedGTByReason": suppressed_gt_by_reason,
    }
    print("\n================ WORKING POINT & SUPPRESSED[] RECOVERY AUDIT ================")
    print(json.dumps(wp_summary, indent=2, ensure_ascii=False))

    report = {
        "schema": "jbhi-luna16-ablation-277-v1",
        "scanCount": len(luna_uids),
        "okScans": ok_cnt,
        "failedScans": fail_cnt,
        "positiveScans": n_pos_scans,
        "gtNodules": n_gt_nodules,
        "elapsedSeconds": round(time.time() - t0, 2),
        "ablation": ablation_results,
        "workingPointAudit": wp_summary,
    }
    report_path = out_dir / "luna16_277_ablation_report.json"
    report_path.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"\nSaved full LUNA16 ablation report to: {report_path}")


if __name__ == "__main__":
    main()
