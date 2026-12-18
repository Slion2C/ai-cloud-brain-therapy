#!/usr/bin/env python3
"""Exp 10: Official Full 10-Fold LUNA16 (888 Scans, 1,186 GT Nodules) 3D Detection FROC + 5-Rule Anatomy Filter Ablation.

Supports multi-worker multi-GPU sharding (--worker-id / --num-workers) and reuses existing
per-scan caches from artifacts/jbhi-luna-ablation-277/cache/ when present.
"""
from __future__ import annotations

import argparse
import csv
import json
import time
from pathlib import Path

import numpy as np
import SimpleITK as sitk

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


def sitk_to_lps_affine(img: sitk.Image) -> np.ndarray:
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


def load_aligned_lung_mask(mhd_path: Path, ref_img: sitk.Image) -> np.ndarray:
    mask_img = sitk.ReadImage(str(mhd_path))
    if mask_img.GetSize() == ref_img.GetSize() and np.allclose(mask_img.GetSpacing(), ref_img.GetSpacing(), atol=1e-3):
        arr = sitk.GetArrayFromImage(mask_img)
        return arr.transpose(2, 1, 0) > 0
    resampler = sitk.ResampleImageFilter()
    resampler.SetReferenceImage(ref_img)
    resampler.SetInterpolator(sitk.sitkNearestNeighbor)
    resampler.SetDefaultPixelValue(0)
    aligned = resampler.Execute(mask_img)
    return sitk.GetArrayFromImage(aligned).transpose(2, 1, 0) > 0


def load_luna16_references(luna_dir: Path) -> tuple[dict[str, list[dict]], dict[str, list[dict]]]:
    gt_by_uid: dict[str, list[dict]] = {}
    with (luna_dir / "annotations.csv").open("r", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            uid = row["seriesuid"].strip()
            gt_by_uid.setdefault(uid, []).append(
                {
                    "referenceId": f"gt-{len(gt_by_uid.get(uid, []))}",
                    "center": [float(row["coordX"]), float(row["coordY"]), float(row["coordZ"])],
                    "diameterMm": float(row["diameter_mm"]),
                    "ignored": False,
                }
            )

    # Load official annotations_excluded.csv if extracted from evaluationScript.zip
    ign_by_uid: dict[str, list[dict]] = {}
    excl_candidates = list(luna_dir.rglob("annotations_excluded.csv"))
    if excl_candidates:
        with excl_candidates[0].open("r", encoding="utf-8") as f:
            for row in csv.DictReader(f):
                uid = row["seriesuid"].strip()
                d_val = float(row.get("diameter_mm", -1.0))
                ign_by_uid.setdefault(uid, []).append(
                    {
                        "referenceId": f"excl-{len(ign_by_uid.get(uid, []))}",
                        "center": [float(row["coordX"]), float(row["coordY"]), float(row["coordZ"])],
                        "diameterMm": max(3.0, d_val) if d_val > 0 else 10.0,
                        "ignored": True,
                    }
                )
    return gt_by_uid, ign_by_uid


def index_subset_mhds(luna_dir: Path) -> dict[str, Path]:
    mapping: dict[str, Path] = {}
    for sub in sorted(luna_dir.glob("subset*")):
        if not sub.is_dir():
            continue
        for p in sub.rglob("*.mhd"):
            mapping[p.stem] = p
    return mapping


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--luna-dir", default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/external/luna16")
    parser.add_argument("--reuse-cache-dir", default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-luna-ablation-277/cache")
    parser.add_argument("--output-dir", default="/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-luna-ablation-888")
    parser.add_argument("--bootstrap-samples", type=int, default=1000)
    parser.add_argument("--score-min", type=float, default=0.2)
    parser.add_argument("--max-per-scan", type=int, default=10)
    parser.add_argument("--worker-id", type=int, default=0)
    parser.add_argument("--num-workers", type=int, default=1)
    parser.add_argument("--eval-only", action="store_true")
    args = parser.parse_args()

    t0 = time.time()
    luna_dir = Path(args.luna_dir)
    out_dir = Path(args.output_dir)
    cache_dir = out_dir / "cache"
    cache_dir.mkdir(parents=True, exist_ok=True)
    reuse_dir = Path(args.reuse_cache_dir)

    seg_mhds = {p.stem: p for p in (luna_dir / "seg-lungs-LUNA16").glob("*.mhd")}
    ct_mhds = index_subset_mhds(luna_dir)
    gt_by_uid, ign_by_uid = load_luna16_references(luna_dir)

    all_uids = sorted(set(ct_mhds.keys()) & set(seg_mhds.keys()))
    print(
        f"Official LUNA16 Full-10-Fold: {len(all_uids)} scans | GT nodules={sum(len(gt_by_uid.get(u, [])) for u in all_uids)} | "
        f"Excluded findings={sum(len(ign_by_uid.get(u, [])) for u in all_uids)} | worker={args.worker_id}/{args.num_workers}",
        flush=True,
    )

    my_uids = [u for i, u in enumerate(all_uids) if (i % args.num_workers) == args.worker_id] if not args.eval_only else []

    ok_cnt = fail_cnt = reused_cnt = 0
    for idx, uid in enumerate(my_uids, 1):
        target = cache_dir / f"{uid}.json"
        if target.is_file():
            if json.loads(target.read_text(encoding="utf-8")).get("status") == "OK":
                ok_cnt += 1
                continue
        # Reuse already-computed 277-scan cache if OK
        old_target = reuse_dir / f"{uid}.json"
        if old_target.is_file():
            old_rec = json.loads(old_target.read_text(encoding="utf-8"))
            if old_rec.get("status") == "OK":
                target.write_text(json.dumps(old_rec), encoding="utf-8")
                ok_cnt += 1
                reused_cnt += 1
                continue

        s_t0 = time.time()
        try:
            img = sitk.ReadImage(str(ct_mhds[uid]))
            volume = sitk.GetArrayFromImage(img).transpose(2, 1, 0).astype(np.float32)
            affine = sitk_to_lps_affine(img)
            spacing = spacing_from_affine(affine)
            lmask = load_aligned_lung_mask(seg_mhds[uid], img)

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
                "uid": uid,
                "shape": list(volume.shape),
                "spacing": [round(float(x), 4) for x in spacing],
                "lungMaskVoxels": int(lmask.sum()),
                "lungMaskApplied": bool(filtered.get("lungMaskApplied", True)),
                "rawCount": len(candidates),
                "suppressionCounts": filtered.get("suppressionCounts", {}),
                "candidates": candidates,
                "detSeconds": round(det_sec, 2),
                "totalSeconds": round(time.time() - s_t0, 2),
            }
            target.write_text(json.dumps(rec), encoding="utf-8")
            ok_cnt += 1
        except Exception as exc:
            rec = {"status": "FAILED", "uid": uid, "error": str(exc), "candidates": []}
            target.write_text(json.dumps(rec), encoding="utf-8")
            fail_cnt += 1

        if idx % 15 == 0 or idx == len(my_uids):
            print(
                f"[W{args.worker_id} {idx}/{len(my_uids)}] ok={ok_cnt} (reused={reused_cnt}) fail={fail_cnt} "
                f"elapsed={time.time()-t0:.0f}s",
                flush=True,
            )

    if args.num_workers > 1 and not args.eval_only:
        print(f"[W{args.worker_id}] Shard complete (ok={ok_cnt}, reused={reused_cnt}, fail={fail_cnt}).", flush=True)
        return

    full_cache: dict[str, dict] = {}
    for uid in all_uids:
        target = cache_dir / f"{uid}.json"
        if target.is_file():
            full_cache[uid] = json.loads(target.read_text(encoding="utf-8"))
    ok_uids = [u for u in all_uids if full_cache.get(u, {}).get("status") == "OK"]

    def build_froc_scans(drop_reasons: tuple[str, ...], working_point: tuple[float, int] | None = None) -> list[dict]:
        drop_set = set(drop_reasons)
        scans = []
        for uid in ok_uids:
            refs = list(gt_by_uid.get(uid, [])) + list(ign_by_uid.get(uid, []))
            cands = [c for c in full_cache[uid]["candidates"] if c.get("reason") not in drop_set]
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
    print("\n================ EXP 10: OFFICIAL LUNA16 FULL 888-SCAN FROC & 5-RULE ABLATION ================")
    print(f"{'Stage':22s} | {'CPM':>7s} | {'95% CI':>17s} | {'@0.5FP':>7s} | {'@1FP':>7s} | {'@2FP':>7s} | {'@4FP':>7s} | {'MaxSens':>7s} | {'Cand/Scan':>9s}")
    print("-" * 114)
    for name, drop_reasons in STAGES:
        scans = build_froc_scans(drop_reasons)
        res = eval_froc(scans, bootstrap_samples=args.bootstrap_samples, seed=42)
        sat = {str(k): float(v) for k, v in res["sensitivityAtFalsePositivesPerScan"].items()}
        ci = res.get("confidenceInterval") or {}
        last = res["points"][-1] if res.get("points") else {"sensitivity": 0.0, "falsePositivesPerScan": 0.0}
        c_per_scan = res["candidateCount"] / max(res["scanCount"], 1)
        ablation_results[name] = {
            "cpm": float(res["cpm"]),
            "cpmCi95": [float(ci.get("lower", 0.0)), float(ci.get("upper", 0.0))],
            "sensitivityAt": sat,
            "maxSensitivity": float(last["sensitivity"]),
            "maxFpPerScan": float(last["falsePositivesPerScan"]),
            "candidateCount": int(res["candidateCount"]),
            "candidatesPerScan": round(c_per_scan, 3),
        }
        s05 = sat.get("0.5", 0.0)
        s1 = sat.get("1.0", sat.get("1", 0.0))
        s2 = sat.get("2.0", sat.get("2", 0.0))
        s4 = sat.get("4.0", sat.get("4", 0.0))
        print(
            f"{name:22s} | {res['cpm']:7.4f} | [{ci.get('lower',0):.4f}, {ci.get('upper',0):.4f}] | "
            f"{s05*100:6.2f}% | {s1*100:6.2f}% | {s2*100:6.2f}% | {s4*100:6.2f}% | {last['sensitivity']*100:6.2f}% | {c_per_scan:9.2f}"
        )

    drop_scheme = ("OUTSIDE_LUNG", "TOO_SMALL", "AIR", "DUPLICATE")
    wp_scans = build_froc_scans(drop_scheme, working_point=(args.score_min, args.max_per_scan))
    wp_res = eval_froc(wp_scans, bootstrap_samples=0, seed=42)
    wp_last = wp_res["points"][-1] if wp_res.get("points") else {"sensitivity": 0.0, "falsePositivesPerScan": 0.0}
    raw_cands = ablation_results["raw_monai_3d"]["candidateCount"]
    wp_cands = int(wp_res["candidateCount"])
    red_pct = (1.0 - wp_cands / max(raw_cands, 1)) * 100.0

    report = {
        "schema": "jbhi-luna16-full888-froc-ablation-v1",
        "scanCount": len(ok_uids),
        "failedScans": len(all_uids) - len(ok_uids),
        "gtNodules": sum(len(gt_by_uid.get(u, [])) for u in ok_uids),
        "excludedFindings": sum(len(ign_by_uid.get(u, [])) for u in ok_uids),
        "elapsedSeconds": round(time.time() - t0, 1),
        "ablation": ablation_results,
        "workingPoint": {
            "scoreMin": args.score_min,
            "maxPerScan": args.max_per_scan,
            "candidateCount": wp_cands,
            "candidatesPerScan": round(wp_cands / max(len(ok_uids), 1), 3),
            "candidateReductionVsRawPct": round(red_pct, 2),
            "sensitivity": float(wp_last["sensitivity"]),
            "fpPerScan": float(wp_last["falsePositivesPerScan"]),
            "rawMaxSensitivity": float(ablation_results["raw_monai_3d"]["maxSensitivity"]),
        },
    }
    rpath = out_dir / "luna16_888_ablation_report.json"
    rpath.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")
    print(
        f"Working Point (s>={args.score_min}, Top-{args.max_per_scan}): {wp_cands} cands ({wp_cands/max(len(ok_uids),1):.2f}/scan, "
        f"-{red_pct:.2f}% vs raw) | Sens={wp_last['sensitivity']*100:.2f}% @ {wp_last['falsePositivesPerScan']:.2f} FP/scan | "
        f"Raw MaxSens={ablation_results['raw_monai_3d']['maxSensitivity']*100:.2f}%"
    )
    print(f"Saved report to: {rpath}")


if __name__ == "__main__":
    main()
