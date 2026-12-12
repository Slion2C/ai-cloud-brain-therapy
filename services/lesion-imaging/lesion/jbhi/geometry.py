"""Deterministic 3D physical geometry and CT intensity features (zero manual text required)."""
from __future__ import annotations

import math
from typing import Sequence

import numpy as np

GEOMETRY_FEATURE_NAMES = (
    "log_dx_mm",
    "log_dy_mm",
    "log_dz_mm",
    "log_max_inplane_mm",
    "log_equiv_diam_mm",
    "log_volume_mm3",
    "inplane_aspect_ratio",
    "z_elongation",
    "compactness",
    "log_slice_thickness_mm",
)

VOLUME_PHYSICS_FEATURE_NAMES = (
    "hu_core_p10",
    "hu_core_p50",
    "hu_core_p90",
    "hu_core_p99",
    "hu_shell_contrast",
    "log_pleura_dist_mm",
)


def extract_box_geometry(
    box: Sequence[float],
    spacing: Sequence[float],
    voxel_count: int | float | None = None,
) -> np.ndarray:
    """Extract a 10-D deterministic 3D physical geometry vector from voxel box + spacing."""
    if len(box) != 6 or len(spacing) != 3:
        raise ValueError("box must have 6 coords and spacing must have 3 values")
    sp = [max(float(s), 1e-4) for s in spacing]
    dx = max(float(box[3]) - float(box[0]), 1.0) * sp[0]
    dy = max(float(box[4]) - float(box[1]), 1.0) * sp[1]
    dz = max(float(box[5]) - float(box[2]), 1.0) * sp[2]
    max_inplane = max(dx, dy)
    min_inplane = min(dx, dy)
    box_vol = max(dx * dy * dz, 1e-3)
    if voxel_count is not None and float(voxel_count) > 0:
        vol_mm3 = float(voxel_count) * sp[0] * sp[1] * sp[2]
        compactness = float(np.clip(vol_mm3 / box_vol, 0.0, 1.0))
    else:
        vol_mm3 = (math.pi / 6.0) * box_vol
        compactness = math.pi / 6.0
    equiv_diam = (6.0 * vol_mm3 / math.pi) ** (1.0 / 3.0)
    aspect_xy = min_inplane / max(max_inplane, 1e-4)
    z_elong = min(dz / max(max_inplane, 1e-4), 5.0)
    return np.asarray(
        [
            math.log1p(dx),
            math.log1p(dy),
            math.log1p(dz),
            math.log1p(max_inplane),
            math.log1p(equiv_diam),
            math.log1p(vol_mm3),
            aspect_xy,
            z_elong,
            compactness,
            math.log1p(sp[2]),
        ],
        dtype=np.float32,
    )


def extract_volume_physics(
    volume: np.ndarray,
    box: Sequence[float],
    spacing: Sequence[float],
    lung_mask: np.ndarray | None = None,
) -> np.ndarray:
    """Extract 6-D deterministic CT intensity (HU) and pleural proximity features."""
    shape = volume.shape
    lo = [max(0, min(shape[i] - 1, math.floor(box[i]))) for i in range(3)]
    hi = [max(lo[i] + 1, min(shape[i], math.ceil(box[i + 3]))) for i in range(3)]

    c_lo = [max(0, min(shape[i] - 1, math.floor(box[i] + (box[i + 3] - box[i]) * 0.25))) for i in range(3)]
    c_hi = [max(c_lo[i] + 1, min(shape[i], math.ceil(box[i + 3] - (box[i + 3] - box[i]) * 0.25))) for i in range(3)]
    core = np.asarray(volume[c_lo[0]:c_hi[0], c_lo[1]:c_hi[1], c_lo[2]:c_hi[2]], dtype=np.float32)

    def norm_hu(val: float) -> float:
        return float(np.clip((val + 1000.0) / 1400.0, 0.0, 1.5))

    p10, p50, p90, p99 = [norm_hu(float(q)) for q in np.percentile(core, [10, 50, 90, 99])]

    pad_vox = [max(1, int(round(4.0 / max(float(spacing[i]), 0.1)))) for i in range(3)]
    s_lo = [max(0, lo[i] - pad_vox[i]) for i in range(3)]
    s_hi = [min(shape[i], hi[i] + pad_vox[i]) for i in range(3)]
    ctx = np.asarray(volume[s_lo[0]:s_hi[0], s_lo[1]:s_hi[1], s_lo[2]:s_hi[2]], dtype=np.float32)
    shell_contrast = float(np.clip((float(np.median(core)) - float(np.median(ctx))) / 1000.0, -1.0, 1.5))

    pleura_mm = 20.0
    if lung_mask is not None and tuple(lung_mask.shape) == tuple(shape) and np.any(lung_mask):
        center = [(box[i] + box[i + 3]) / 2.0 for i in range(3)]
        radius_mm = 25.0
        rad = [max(1, math.ceil(radius_mm / max(float(s), 0.1))) for s in spacing]
        idx = [min(max(int(math.floor(center[i])), 0), shape[i] - 1) for i in range(3)]
        w_lo = [max(0, idx[i] - rad[i]) for i in range(3)]
        w_hi = [min(shape[i], idx[i] + rad[i] + 1) for i in range(3)]
        sub_mask = np.asarray(lung_mask[w_lo[0]:w_hi[0], w_lo[1]:w_hi[1], w_lo[2]:w_hi[2]], dtype=bool)
        outside = ~sub_mask
        if outside.any():
            pts = np.argwhere(outside) + np.asarray(w_lo) + 0.5 - np.asarray(center)
            pleura_mm = float(np.min(np.linalg.norm(pts * np.asarray(spacing, dtype=np.float32), axis=1)))
        else:
            pleura_mm = radius_mm
    return np.asarray(
        [p10, p50, p90, p99, shell_contrast, math.log1p(max(pleura_mm, 0.0))],
        dtype=np.float32,
    )


def physical_scale_similarity(g_query: np.ndarray, g_gallery: np.ndarray) -> np.ndarray:
    """Compute smooth physical scale & 3D shape compatibility (negative weighted L2 distance)."""
    q = np.asarray(g_query, dtype=np.float32).reshape(1, -1)
    G = np.asarray(g_gallery, dtype=np.float32)
    weights = np.ones(q.shape[1], dtype=np.float32)
    if q.shape[1] >= 10:
        weights = np.asarray([0.8, 0.8, 0.6, 1.5, 1.8, 1.4, 0.6, 0.4, 1.0, 0.2], dtype=np.float32)
    diff = (G - q) * weights[None, :]
    return -np.linalg.norm(diff, axis=1)
