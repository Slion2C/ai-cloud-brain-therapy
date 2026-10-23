"""Anatomy-aware false-positive suppression for detector candidates. Coordinates are voxel XYZ.

Nothing is silently dropped: every removed candidate is returned in ``suppressed`` with a reason
so a doctor can review or restore it.
"""
import math

import numpy as np

FILTER_VERSION = "lung-near5mm-inplane3mm-air800-cnms5mm-topk-v1"
LUNG_MARGIN_MM = 5.0      # keeps juxtapleural nodules whose centre sits on the pleura
MIN_INPLANE_MM = 3.0      # LUNA16 excludes nodules < 3 mm; z is ignored because of thick slices
MASS_MM = 30.0            # > 3 cm is a mass by Fleischner terminology, kept as a focal lesion
AIR_HU = -800.0           # no voxel denser than this inside the box core means empty airspace
NMS_MM = 5.0
DEFAULT_SCORE_MIN = 0.2
DEFAULT_MAX_PER_SCAN = 10


def extent_mm(box, spacing):
    return [(box[i+3]-box[i])*float(spacing[i]) for i in range(3)]


def center(box):
    return [(box[i]+box[i+3])/2 for i in range(3)]


def near_mask(mask, point, spacing, margin_mm):
    """True if any mask voxel lies within ``margin_mm`` of ``point`` (voxel XYZ)."""
    radius = [max(1, math.ceil(margin_mm/float(s))) for s in spacing]
    idx = [min(max(int(math.floor(p)), 0), n-1) for p, n in zip(point, mask.shape)]
    lo = [max(0, c-r) for c, r in zip(idx, radius)]
    hi = [min(n, c+r+1) for c, r, n in zip(idx, radius, mask.shape)]
    window = mask[lo[0]:hi[0], lo[1]:hi[1], lo[2]:hi[2]]
    if not window.any():
        return False
    offsets = np.argwhere(window) + np.asarray(lo) + .5 - np.asarray(point)
    return bool(np.min(np.linalg.norm(offsets*np.asarray(spacing, float), axis=1)) <= margin_mm)


def core_density(volume, box):
    """99th percentile HU inside the central half of the box; robust to one noisy voxel."""
    lo = [math.floor(box[i]+(box[i+3]-box[i])/4) for i in range(3)]
    hi = [max(lo[i]+1, math.ceil(box[i+3]-(box[i+3]-box[i])/4)) for i in range(3)]
    lo = [min(max(v, 0), n-1) for v, n in zip(lo, volume.shape)]
    hi = [min(max(v, l+1), n) for v, l, n in zip(hi, lo, volume.shape)]
    return float(np.percentile(np.asarray(volume[lo[0]:hi[0], lo[1]:hi[1], lo[2]:hi[2]]), 99))


def filter_candidates(lesions, volume, spacing, lung_mask=None, *,
                      score_min=DEFAULT_SCORE_MIN, max_per_scan=DEFAULT_MAX_PER_SCAN):
    if not 0 <= score_min <= 1 or max_per_scan < 1:
        raise ValueError("检测工作点参数无效")
    spacing = [float(s) for s in spacing]
    if len(spacing) != 3 or not all(math.isfinite(s) and s > 0 for s in spacing):
        raise ValueError("体素间距无效")
    warnings = []
    use_lung = lung_mask is not None and bool(np.any(lung_mask))
    if lung_mask is not None and tuple(lung_mask.shape) != tuple(volume.shape):
        raise ValueError("肺野掩膜与体数据尺寸不一致")
    if not use_lung:
        # An empty or missing mask must never suppress every candidate.
        warnings.append("未获得有效肺野分割，未执行肺野外候选过滤")
    kept, suppressed = [], []

    def suppress(lesion, reason, **extra):
        suppressed.append({**lesion, "suppressionReason": reason, **extra})

    for lesion in sorted(lesions, key=lambda l: -float(l["confidence"])):
        box = lesion["box"]
        size = extent_mm(box, spacing)
        row = {**lesion, "extentMm": [round(v, 2) for v in size],
               "lesionType": "MASS" if max(size) > MASS_MM else "NODULE"}
        if row["lesionType"] == "MASS":
            row["description"] = "疑似肺部肿块，待医生核对"
        point = center(box)
        if use_lung and not near_mask(lung_mask, point, spacing, LUNG_MARGIN_MM):
            suppress(row, "OUTSIDE_LUNG")
        elif max(size[0], size[1]) < MIN_INPLANE_MM:
            suppress(row, "TOO_SMALL")
        elif core_density(volume, box) < AIR_HU:
            suppress(row, "AIR")
        else:
            duplicate = None
            for other in kept:
                limit = max(NMS_MM, min(max(size), max(other["extentMm"]))/2)
                gap = math.dist([p*s for p, s in zip(point, spacing)],
                                [p*s for p, s in zip(center(other["box"]), spacing)])
                if gap < limit:
                    duplicate = other["lesionId"]
                    break
            if duplicate:
                suppress(row, "DUPLICATE", duplicateOf=duplicate)
            elif float(row["confidence"]) < score_min:
                suppress(row, "LOW_SCORE")
            elif len(kept) >= max_per_scan:
                suppress(row, "RANK_LIMIT")
            else:
                kept.append(row)
    counts = {}
    for row in suppressed:
        counts[row["suppressionReason"]] = counts.get(row["suppressionReason"], 0)+1
    return {"lesions": kept, "suppressed": suppressed, "suppressionCounts": counts,
            "filterVersion": FILTER_VERSION, "workingPoint": {"scoreMin": score_min, "maxPerScan": max_per_scan},
            "lungMaskApplied": use_lung, "warnings": warnings}
