"""LUNA16-protocol FROC for the raw MONAI detector vs. the anatomy-filtered scheme on one held-out fold.

Inputs are the public MONAI/nnDetection LUNA16 split files (world LPS centres and diameters, mm) and
the locally downloaded LIDC-IDRI DICOM. Every scan is processed from DICOM; failures are recorded
and counted as scans with no candidates, never skipped. Per-scan results are cached so the run is
resumable. Output is a technical evaluation, not a clinical claim.
"""
from __future__ import annotations

import argparse
import glob
import json
import time
from pathlib import Path

import numpy as np

from scripts.evaluate_froc import evaluate

# Cumulative ablation in the order the filter applies its rules (first matching rule is recorded).
STAGES = (("raw", ()), ("+lung", ("OUTSIDE_LUNG",)), ("+size", ("OUTSIDE_LUNG", "TOO_SMALL")),
          ("+air", ("OUTSIDE_LUNG", "TOO_SMALL", "AIR")),
          ("+nms (scheme)", ("OUTSIDE_LUNG", "TOO_SMALL", "AIR", "DUPLICATE")))


def find_series(ct_root, patient, series_uid):
    import pydicom
    for directory in sorted(glob.glob(f"{ct_root}/{patient}/CT/*/")):
        files = sorted(glob.glob(directory+"*.dcm"))
        if files and str(pydicom.dcmread(files[0], stop_before_pixels=True).SeriesInstanceUID) == series_uid:
            return directory, files
    return None, []


def world(affine, box):
    return (np.asarray(affine) @ [*[(box[i]+box[i+3])/2 for i in range(3)], 1])[:3].round(3).tolist()


def process(entry, series_uid, args):
    from lesion.anatomy import segment, lung_mask
    from lesion.detection_filter import filter_candidates
    from lesion.dicom import read_series, build_volume
    from lesion.models import detect, manifest, spacing_from_affine
    patient = entry["image"].split("/")[0]
    directory, files = find_series(args.ct_root, patient, series_uid)
    if not files:
        raise ValueError("本地未找到该序列")
    groups, _ = read_series(files)
    volume, meta = build_volume(groups[series_uid])
    affine = meta["affineLps"]
    spacing = spacing_from_affine(affine)
    started = time.monotonic()
    labels, _ = segment(volume, affine, manifest()["segmenter"])
    seg_seconds = time.monotonic()-started
    started = time.monotonic()
    raw = detect(volume, affine)
    det_seconds = time.monotonic()-started
    # Anatomy rules only (no score / rank cut) so the full FROC curve is available.
    filtered = filter_candidates(raw["lesions"], volume, spacing, lung_mask(labels), score_min=0,
                                 max_per_scan=max(1, len(raw["lesions"])))
    reasons = {row["lesionId"]: row["suppressionReason"] for row in filtered["suppressed"]}
    candidates = [{"lesionId": l["lesionId"], "center": world(affine, l["box"]),
                   "probability": float(l["confidence"]), "reason": reasons.get(l["lesionId"])}
                  for l in raw["lesions"]]
    refs = [{"center": b[:3], "diameterMm": float(b[3])} for b in entry["box"]]
    return {"status": "OK", "patient": patient, "seriesDir": directory, "shape": list(volume.shape),
            "spacing": spacing, "affineLps": affine, "lungMaskApplied": filtered["lungMaskApplied"],
            "ignored": ignored_references(args.staged_root, patient, affine, refs),
            "outputLimitReached": raw["outputLimitReached"], "candidates": candidates,
            "seconds": {"segmentation": seg_seconds, "detection": det_seconds}}


def ignored_references(staged_root, patient, affine, references):
    """LIDC nodules >= 3 mm marked by 1-2 readers are LUNA16 'irrelevant findings' (neither TP nor FP).

    Approximation of annotations_excluded.csv: reader SEG boxes whose centre is not within any LUNA16
    reference radius. Non-nodules and < 3 mm marks are not in the SEG export and are not covered.
    """
    path = Path(staged_root)/patient/"patient-result.json"
    if not path.is_file():
        return []
    rows = []
    for a in json.loads(path.read_text(encoding="utf-8"))["readerAnnotations"]:
        centre = world(affine, a["box"])
        if any(np.linalg.norm(np.subtract(centre, r["center"])) <= r["diameterMm"]/2 for r in references):
            continue
        size = [(a["box"][i+3]-a["box"][i]) for i in range(3)]
        rows.append({"referenceId": f"ignored-{a['annotationId']}", "center": centre, "ignored": True,
                     "diameterMm": max(3.0, float(np.max(np.asarray(size[:2])*np.linalg.norm(np.asarray(affine)[:3, :2], axis=0))))})
    return rows


def scans_for(cache, split, stage_reasons, working_point=None):
    scans = []
    for entry in split:
        row = cache[entry["image"]]
        refs = [{"referenceId": f"n{i}", "center": b[:3], "diameterMm": float(b[3])} for i, b in enumerate(entry["box"])]
        refs += row.get("ignored", [])
        candidates = [] if row["status"] != "OK" else [c for c in row["candidates"] if c["reason"] not in stage_reasons]
        if working_point:
            candidates = [c for c in sorted(candidates, key=lambda c: -c["probability"])
                          if c["probability"] >= working_point[0]][:working_point[1]]
        scans.append({"scanId": entry["image"], "references": refs,
                      "candidates": [{"center": c["center"], "probability": c["probability"]} for c in candidates]})
    return scans


def summary(result):
    s = result["sensitivityAtFalsePositivesPerScan"]
    last = result["points"][-1]
    return {"cpm": round(result["cpm"], 4), "confidenceInterval": result["confidenceInterval"],
            "sensitivityAt": {k: round(v, 4) for k, v in s.items()},
            "maxSensitivity": round(last["sensitivity"], 4), "fpPerScanAtMaxSensitivity": round(last["falsePositivesPerScan"], 2),
            "candidatesPerScan": round(result["candidateCount"]/result["scanCount"], 2)}


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--split-dicom", required=True, help="LUNA16_datasplit/dicom_original/dataset_foldN.json")
    p.add_argument("--split-mhd", required=True, help="同折 mhd_original 文件，用于取 SeriesInstanceUID")
    p.add_argument("--ct-root", required=True)
    p.add_argument("--staged-root", required=True)
    p.add_argument("--cache", required=True, type=Path)
    p.add_argument("--output", required=True, type=Path)
    p.add_argument("--bootstrap-samples", type=int, default=1000)
    p.add_argument("--score-min", type=float, default=.2)
    p.add_argument("--max-per-scan", type=int, default=10)
    args = p.parse_args()
    split = json.loads(Path(args.split_dicom).read_text())["validation"]
    uids = [Path(e["image"]).name.removesuffix(".mhd") for e in json.loads(Path(args.split_mhd).read_text())["validation"]]
    if [len(e["box"]) for e in split] != [len(e["box"]) for e in json.loads(Path(args.split_mhd).read_text())["validation"]]:
        raise SystemExit("dicom/mhd 划分不一致")
    args.cache.mkdir(parents=True, exist_ok=True)
    cache = {}
    for index, (entry, uid) in enumerate(zip(split, uids), 1):
        target = args.cache/(uid+".json")
        if target.is_file():
            cache[entry["image"]] = json.loads(target.read_text())
            continue
        try:
            row = process(entry, uid, args)
        except Exception as exc:          # recorded and scored as a scan with no candidates
            row = {"status": "FAILED", "patient": entry["image"].split("/")[0], "error": f"{type(exc).__name__}: {exc}"[:500]}
        target.write_text(json.dumps(row, ensure_ascii=False))
        cache[entry["image"]] = row
        print(f"[{index}/{len(split)}] {row['patient']} {row['status']} "
              f"{len(row.get('candidates', []))} cand {row.get('seconds', '')}", flush=True)
    failed = [r["patient"] for r in cache.values() if r["status"] != "OK"]
    report = {"schema": "luna16-fold-froc-comparison-v1", "technicalOnly": True, "clinicalEvaluation": False,
              "split": Path(args.split_dicom).name, "scans": len(split), "nodules": sum(len(e["box"]) for e in split),
              "failedScans": failed, "ignoredFindings": sum(len(r.get("ignored", [])) for r in cache.values()),
              "caveats": ["单折 67 例（仅含结节的扫描），FP/scan 分母不含无结节扫描，与官方 888 例十折不完全同口径",
                          "第 0 折是 MONAI 权重的验证折，可能参与了模型选择",
                          "irrelevant findings 由 LIDC SEG 近似，不含非结节和 <3 mm 标记",
                          "本地 FROC 实现不是 LUNA16 官方脚本"],
              "methods": {}}
    for name, reasons in STAGES:
        report["methods"][name] = summary(evaluate(scans_for(cache, split, reasons), bootstrap_samples=args.bootstrap_samples))
    point = evaluate(scans_for(cache, split, STAGES[-1][1], (args.score_min, args.max_per_scan)))
    last = point["points"][-1]
    report["workingPoint"] = {"scoreMin": args.score_min, "maxPerScan": args.max_per_scan,
                              "sensitivity": round(last["sensitivity"], 4), "fpPerScan": round(last["falsePositivesPerScan"], 3),
                              "candidatesPerScan": round(point["candidateCount"]/point["scanCount"], 2)}
    counts = {}
    for row in cache.values():
        for c in row.get("candidates", []):
            counts[c["reason"] or "KEPT"] = counts.get(c["reason"] or "KEPT", 0)+1
    report["candidateReasons"] = counts
    ok = [r for r in cache.values() if r["status"] == "OK"]
    report["seconds"] = {k: round(float(np.mean([r["seconds"][k] for r in ok])), 1) for k in ("segmentation", "detection")} if ok else {}
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, ensure_ascii=False, indent=2)+"\n", encoding="utf-8")
    print(json.dumps({k: report[k] for k in ("scans", "nodules", "failedScans", "workingPoint")}, ensure_ascii=False))
    for name, row in report["methods"].items():
        print(name, row["cpm"], row["sensitivityAt"], row["candidatesPerScan"])


if __name__ == "__main__":
    main()
