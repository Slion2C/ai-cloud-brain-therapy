"""Chest anatomy from TotalSegmentator, returned on the original voxel XYZ grid.

Weights are installed by prepare_models.py and verified by digest; nothing downloads on request
and usage statistics are disabled before the package is imported.
"""
import json
import os
from pathlib import Path

import numpy as np

# Compact local label ids (stable across TotalSegmentator releases); 0 is background.
STRUCTURES = {
    1: ("lung_upper_lobe_right", "右肺上叶", "LUNG"),
    2: ("lung_middle_lobe_right", "右肺中叶", "LUNG"),
    3: ("lung_lower_lobe_right", "右肺下叶", "LUNG"),
    4: ("lung_upper_lobe_left", "左肺上叶", "LUNG"),
    5: ("lung_lower_lobe_left", "左肺下叶", "LUNG"),
    6: ("trachea", "气管", "AIRWAY"),
    7: ("heart", "心脏", "MEDIASTINUM"),
    8: ("aorta", "主动脉", "MEDIASTINUM"),
    9: ("esophagus", "食管", "MEDIASTINUM"),
    10: ("superior_vena_cava", "上腔静脉", "MEDIASTINUM"),
    11: ("pulmonary_vein", "肺静脉", "MEDIASTINUM"),
}
LUNG_LABELS = tuple(k for k, v in STRUCTURES.items() if v[2] == "LUNG")
WINDOWS = {"LUNG": (1500, -600), "AIRWAY": (1500, -600), "MEDIASTINUM": (400, 40)}
MIN_REGION_VOXELS = 500
# 297 = 3 mm crop model; 291 organs (lobes, trachea, esophagus); 293 cardiac (heart, great vessels).
# The other `total` parts contain none of STRUCTURES, so nnU-Net skips them under roi_subset.
REQUIRED_TASKS = (291, 293, 297)


def _configure(home):
    home.mkdir(parents=True, exist_ok=True)
    config = home/"config.json"
    data = json.loads(config.read_text(encoding="utf-8")) if config.is_file() else {}
    if data.get("send_usage_stats") is not False or not data.get("statistics_disclaimer_shown"):
        data.update(send_usage_stats=False, statistics_disclaimer_shown=True,
                    totalseg_id=data.get("totalseg_id", "cloudbrain-offline"),
                    prediction_counter=data.get("prediction_counter", 0))
        config.write_text(json.dumps(data), encoding="utf-8")
    os.environ["TOTALSEG_HOME_DIR"] = str(home)
    os.environ.pop("TOTALSEG_WEIGHTS_PATH", None)


def _offline_weights(root):
    """Replacement for TotalSegmentator's downloader: verifies local folders, never touches the network."""
    from totalsegmentator.libs import TASK_ID_WEIGHTS_CONFIGS

    def check(task_id):
        if task_id not in REQUIRED_TASKS:
            return   # not computed for our roi_subset; if nnU-Net did need it, it fails loudly on the missing folder
        folder = root/"nnunet/results"/TASK_ID_WEIGHTS_CONFIGS[task_id]["foldername"]
        if not folder.is_dir():
            raise ValueError(f"解剖分割权重 {task_id} 未安装；请求期间不在线下载")
    return check


def segment(volume, affine_lps, config):
    """Return (uint8 labels on the input grid, version). ``config`` is the manifest ``segmenter`` item."""
    import nibabel as nib
    from .models import verify_weights, release_gpu, unload_encoder
    root = verify_weights(config)
    _configure(root)
    from totalsegmentator import python_api
    python_api.download_pretrained_weights = _offline_weights(root)
    totalsegmentator = python_api.totalsegmentator
    unload_encoder()
    affine_ras = np.diag([-1., -1., 1., 1.]) @ np.asarray(affine_lps, dtype=float)
    image = nib.Nifti1Image(np.asarray(volume, dtype=np.float32), affine_ras)
    names = [v[0] for v in STRUCTURES.values()]
    with release_gpu():
        # robust_crop selects the 3 mm crop model (297) instead of the coarser 6 mm one (298).
        output = totalsegmentator(image, None, ml=True, roi_subset=names, device="gpu", quiet=True,
                                  robust_crop=True, nr_thr_resamp=4, nr_thr_saving=1)
        source = np.asarray(output.dataobj)
        if source.shape != tuple(volume.shape):
            raise ValueError("解剖分割输出与原始体数据尺寸不一致")
        del output
    from totalsegmentator.map_to_binary import class_map
    inverse = {name: index for index, name in class_map["total"].items()}
    labels = np.zeros(volume.shape, dtype=np.uint8)
    for local, (name, *_rest) in STRUCTURES.items():
        labels[source == inverse[name]] = local
    return labels, config["revision"]


def lung_mask(labels):
    return np.isin(labels, LUNG_LABELS)


def regions(labels, spacing):
    rows = []
    for local, (name, label, group) in STRUCTURES.items():
        coords = np.argwhere(labels == local)
        if len(coords) < MIN_REGION_VOXELS:
            continue
        lo, hi = coords.min(0), coords.max(0)+1
        width, center = WINDOWS[group]
        rows.append({"regionId": f"R{local}", "regionName": name, "label": label, "group": group,
                     "labelValue": local, "box": [float(v) for v in (*lo, *hi)],
                     "voxelCount": int(len(coords)),
                     "volumeMl": round(len(coords)*float(np.prod(spacing))/1000, 1),
                     "window": {"width": width, "center": center}})
    return rows
