#!/usr/bin/env python3
"""v3b: drop same-nodule pairs from the geometry-free Gram loss and NCA.

One factor relative to v3a visual_only. Same head, same seeds, same folds.
Same-nodule off-diagonal pairs are removed from the Gram MSE and from both
the numerator and the denominator of soft-kNN NCA. They are not used as negatives.

Primary contrast, fixed before training:
cancer P@5 of identity-masked visual_only minus the saved v3a visual_only,
over all cancer records.

The <=15 mm estimated-diameter band is secondary. Diameters remain the capped
connected-component estimates, not official LUNA25 diameters.

Does not write into v2 or v3a artifact directories.
"""
from __future__ import annotations

import json
import time
from pathlib import Path

import numpy as np
import torch

from lesion.jbhi.scale_encoder import ScaleEncoderConfig
from lesion.jbhi.visual_only_v3 import encode_visual_only, train_visual_only
from scripts.run_jbhi_benchmark import make_patient_folds, patient_paired_bootstrap, ranking_metrics_for_query

CACHE = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25/cache")
PREV = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-luna25-v3a-geom-ablation/oof_p5.npz")
OUT = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-luna25-v3b-identity-mask")
PRIMARY = "identity_masked_minus_visual_only_cancerP5_all"


def used_mib(index: int = 0) -> int:
    free, total = torch.cuda.mem_get_info(index)
    return int((total - free) / (1024 ** 2))


def fill_p5(scores_tr_by_te, te, tr, labels, diams, dest):
    gal_labels = labels[tr]
    gal_diams = diams[tr]
    for col, qi in enumerate(te):
        rm = ranking_metrics_for_query(
            scores_tr_by_te[:, col], gal_labels, int(labels[qi]), gal_diams, float(diams[qi])
        )
        dest[qi] = rm["p5"]


def paired(a, b, labels, subjects, mask) -> dict:
    sel = np.where(mask & (labels == 1) & np.isfinite(a) & np.isfinite(b))[0]
    stats = patient_paired_bootstrap(a[sel], b[sel], [subjects[i] for i in sel])
    stats["nRecords"] = int(len(sel))
    stats["nPatients"] = len(set(subjects[i] for i in sel))
    stats["cancerP5_a"] = float(np.mean(a[sel]))
    stats["cancerP5_b"] = float(np.mean(b[sel]))
    return stats


def main() -> None:
    if not torch.cuda.is_available():
        raise RuntimeError("CUDA is not available")
    if used_mib(0) > 2048:
        raise RuntimeError(f"GPU 0 is occupied ({used_mib(0)} MiB used)")
    torch.backends.cudnn.benchmark = False
    recs = json.loads((CACHE / "luna25_records.json").read_text(encoding="utf-8"))
    e_fit = np.load(CACHE / "luna25_fit512.npy")
    e_fov = np.load(CACHE / "luna25_fov32_64.npy")
    labels = np.asarray([int(r["label"]) for r in recs], dtype=np.int64)
    subjects = [str(r["subjectId"]) for r in recs]
    diams = np.asarray([float(r["diameterMm"]) for r in recs], dtype=np.float64)
    nodule_names = [str(r["noduleId"]) for r in recs]
    codes: dict[str, int] = {}
    nodule_ids = np.empty(len(recs), dtype=np.int64)
    for i, name in enumerate(nodule_names):
        if name not in codes:
            codes[name] = len(codes)
        nodule_ids[i] = codes[name]
    folds = make_patient_folds(subjects, labels, n_folds=5, seed=42)
    prev = np.load(PREV)
    if not (np.array_equal(prev["labels"], labels) and np.array_equal(prev["folds"], folds) and np.allclose(prev["diams"], diams)):
        raise RuntimeError("v3a score file does not match the current cache order")
    ref = {
        "visual_only": prev["p5_visual_only"].astype(np.float64),
        "fit512": prev["p5_fit512"].astype(np.float64),
        "geometry_l2": prev["p5_geometry_l2"].astype(np.float64),
        "scale_vis_repro": prev["p5_scale_vis_repro"].astype(np.float64),
    }
    masked = np.full(len(recs), np.nan)
    stats_folds = []
    t0 = time.time()
    for fold in range(5):
        val_f = (fold + 1) % 5
        te = np.where(folds == fold)[0]
        tr = np.where((folds != fold) & (folds != val_f))[0]
        cfg = ScaleEncoderConfig(
            visual_dim=1024,
            geom_dim=15,
            aux_visual_dim=1024,
            epochs=35,
            batch_size=256,
            seed=42 + fold,
        )
        info: dict = {}
        print(f"fold {fold} train identity_masked", flush=True)
        model = train_visual_only(
            e_fit[tr],
            labels[tr],
            cfg,
            e_aux_train=e_fov[tr],
            device="cuda:0",
            nodule_ids=nodule_ids[tr],
            pair_stats=info,
        )
        z = encode_visual_only(model, e_fit, e_fov)
        fill_p5(z[tr] @ z[te].T, te, tr, labels, diams, masked)
        del model
        torch.cuda.empty_cache()
        info["fold"] = fold
        info["testCancerP5"] = float(np.nanmean(masked[te][labels[te] == 1]))
        stats_folds.append(info)
        print(
            f"fold {fold} cancerP5 masked={info['testCancerP5']:.4f} "
            f"excludedFraction={info['excludedFraction']:.6f}",
            flush=True,
        )

    le15 = diams <= 15.0
    ge30 = diams >= 30.0
    allm = np.ones(len(recs), dtype=bool)
    pos = labels == 1
    contrasts = {}
    for subset_name, mask in (("all", allm), ("diam_le_15", le15), ("diam_ge_30", ge30)):
        contrasts[subset_name] = {
            "identity_masked_minus_visual_only": paired(masked, ref["visual_only"], labels, subjects, mask),
            "identity_masked_minus_fit512": paired(masked, ref["fit512"], labels, subjects, mask),
            "identity_masked_minus_geometry": paired(masked, ref["geometry_l2"], labels, subjects, mask),
            "identity_masked_minus_scale_vis": paired(masked, ref["scale_vis_repro"], labels, subjects, mask),
        }
    report = {
        "schema": "jbhi-luna25-v3b-identity-mask",
        "primaryContrast": PRIMARY,
        "primaryResult": contrasts["all"]["identity_masked_minus_visual_only"],
        "elapsedSeconds": round(time.time() - t0, 1),
        "gpu": torch.cuda.get_device_name(0),
        "cancerP5": {
            "identity_masked": float(np.nanmean(masked[pos])),
            "visual_only": float(np.nanmean(ref["visual_only"][pos])),
            "scale_vis_repro": float(np.nanmean(ref["scale_vis_repro"][pos])),
            "fit512": float(np.nanmean(ref["fit512"][pos])),
            "geometry_l2": float(np.nanmean(ref["geometry_l2"][pos])),
        },
        "contrasts": contrasts,
        "trainingPairStats": stats_folds,
        "mask": "Same-nodule off-diagonal pairs are omitted from Gram MSE and from NCA numerator and denominator.",
    }
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    np.savez_compressed(OUT / "oof_p5.npz", p5_identity_masked=masked, labels=labels, diams=diams, folds=folds)
    print(json.dumps({"primary": PRIMARY, "result": report["primaryResult"], "cancerP5": report["cancerP5"]}, indent=2))


if __name__ == "__main__":
    main()
