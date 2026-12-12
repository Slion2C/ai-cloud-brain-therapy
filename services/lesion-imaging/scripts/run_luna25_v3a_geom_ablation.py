#!/usr/bin/env python3
"""v3a: one-factor ablation of geometry inside SCALE-Vis on LUNA25.

Pre-specified primary contrast, fixed before looking at training outputs:
cancer P@5 of the geometry-free visual projection minus 15-D geometry L2,
on cancer records whose estimated diameter is <= 15 mm.

The 15 mm cut is the band below the connected-component radius cap
(max radius 18 mm, so estimated diameter piles up near 36 mm).
Records above 30 mm are reported as a saturated-box stratum, not as the primary.

Does not write into jbhi-external-luna25. Does not modify v2 source files.
Uses one GPU. Aborts if that GPU already holds more than 2 GiB.
"""
from __future__ import annotations

import json
import time
from pathlib import Path

import numpy as np
import torch

from lesion.jbhi.scale_encoder import ScaleEncoderConfig, encode_scale_aware, train_scale_encoder
from lesion.jbhi.visual_only_v3 import encode_visual_only, train_visual_only
from scripts.run_jbhi_benchmark import make_patient_folds, patient_paired_bootstrap, ranking_metrics_for_query

CACHE = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25/cache")
OUT = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-luna25-v3a-geom-ablation")
PRIMARY = "visual_only_minus_geometry_cancerP5_diam_le_15"


def gpu_free_mib(index: int = 0) -> int:
    free, _total = torch.cuda.mem_get_info(index)
    return int(free / (1024 ** 2))


def used_mib(index: int = 0) -> int:
    free, total = torch.cuda.mem_get_info(index)
    return int((total - free) / (1024 ** 2))


def metrics_block(scores_tr_by_te: np.ndarray, te: np.ndarray, tr: np.ndarray, labels, diams, dest_p5, dest_top):
    gal_labels = labels[tr]
    gal_diams = diams[tr]
    for col, qi in enumerate(te):
        rm = ranking_metrics_for_query(
            scores_tr_by_te[:, col], gal_labels, int(labels[qi]), gal_diams, float(diams[qi])
        )
        dest_p5[qi] = rm["p5"]
        dest_top[qi] = rm["top5HighProb"]


def cancer_row(p5: np.ndarray, labels: np.ndarray, mask: np.ndarray) -> dict:
    sel = mask & (labels == 1) & np.isfinite(p5)
    return {"n": int(sel.sum()), "cancerP5": float(np.nanmean(p5[sel])) if sel.any() else None}


def paired(a: np.ndarray, b: np.ndarray, labels, subjects, mask) -> dict:
    sel = np.where(mask & (labels == 1) & np.isfinite(a) & np.isfinite(b))[0]
    if len(sel) == 0:
        return {"n": 0}
    stats = patient_paired_bootstrap(a[sel], b[sel], [subjects[i] for i in sel])
    stats["nRecords"] = int(len(sel))
    stats["nPatients"] = len(set(subjects[i] for i in sel))
    return stats


def main() -> None:
    if not torch.cuda.is_available():
        raise RuntimeError("CUDA is not available; refusing to train v3a on CPU")
    if used_mib(0) > 2048:
        raise RuntimeError(f"GPU 0 is occupied ({used_mib(0)} MiB used); not starting")
    torch.backends.cudnn.benchmark = False
    recs = json.loads((CACHE / "luna25_records.json").read_text(encoding="utf-8"))
    e_fit = np.load(CACHE / "luna25_fit512.npy")
    e_fov = np.load(CACHE / "luna25_fov32_64.npy")
    g16 = np.load(CACHE / "luna25_geom16.npy")
    labels = np.asarray([int(r["label"]) for r in recs], dtype=np.int64)
    subjects = [str(r["subjectId"]) for r in recs]
    diams = np.asarray([float(r["diameterMm"]) for r in recs], dtype=np.float64)
    g15 = g16[:, :15].astype(np.float32)
    folds = make_patient_folds(subjects, labels, n_folds=5, seed=42)
    names = ("fit512", "geometry_l2", "scale_vis_repro", "visual_only")
    p5 = {m: np.full(len(recs), np.nan) for m in names}
    top = {m: np.full(len(recs), np.nan) for m in names}
    t0 = time.time()
    for fold in range(5):
        val_f = (fold + 1) % 5
        te = np.where(folds == fold)[0]
        tr = np.where((folds != fold) & (folds != val_f))[0]
        # fit512 and geometry do not train
        metrics_block(e_fit[tr] @ e_fit[te].T, te, tr, labels, diams, p5["fit512"], top["fit512"])
        gm = g15[tr].mean(axis=0)
        gs = g15[tr].std(axis=0)
        gs[gs < 1e-6] = 1.0
        g15n = (g15 - gm) / gs
        dgeo = np.stack([-np.linalg.norm(g15n[tr] - g15n[qi][None, :], axis=1) for qi in te], axis=1)
        metrics_block(dgeo, te, tr, labels, diams, p5["geometry_l2"], top["geometry_l2"])

        cfg = ScaleEncoderConfig(
            visual_dim=1024,
            geom_dim=15,
            aux_visual_dim=1024,
            epochs=35,
            batch_size=256,
            seed=42 + fold,
        )
        print(f"fold {fold} train scale_vis_repro", flush=True)
        model, sm, ss = train_scale_encoder(
            e_fit[tr], g15[tr], labels[tr], cfg=cfg, e_aux_train=e_fov[tr], device="cuda:0"
        )
        z = encode_scale_aware(model, e_fit, g15, sm, ss, e_aux=e_fov)
        metrics_block(z[tr] @ z[te].T, te, tr, labels, diams, p5["scale_vis_repro"], top["scale_vis_repro"])
        del model
        torch.cuda.empty_cache()

        print(f"fold {fold} train visual_only", flush=True)
        vonly = train_visual_only(e_fit[tr], labels[tr], cfg, e_aux_train=e_fov[tr], device="cuda:0")
        zv = encode_visual_only(vonly, e_fit, e_fov)
        metrics_block(zv[tr] @ zv[te].T, te, tr, labels, diams, p5["visual_only"], top["visual_only"])
        del vonly
        torch.cuda.empty_cache()
        print(
            f"fold {fold} cancerP5 repro={np.nanmean(p5['scale_vis_repro'][te][labels[te]==1]):.4f} "
            f"visual_only={np.nanmean(p5['visual_only'][te][labels[te]==1]):.4f}",
            flush=True,
        )

    le15 = diams <= 15.0
    ge30 = diams >= 30.0
    allm = np.ones(len(recs), dtype=bool)
    summary = {}
    for name in names:
        pos = labels == 1
        neg = labels == 0
        cp5 = float(np.nanmean(p5[name][pos]))
        bp5 = float(np.nanmean(p5[name][neg]))
        summary[name] = {
            "p5": float(np.nanmean(p5[name])),
            "macroP5": 0.5 * (cp5 + bp5),
            "cancerP5": cp5,
            "benignP5": bp5,
            "cancerP5_diam_le_15": cancer_row(p5[name], labels, le15),
            "cancerP5_diam_ge_30": cancer_row(p5[name], labels, ge30),
        }
    contrasts = {}
    for subset_name, mask in (("all", allm), ("diam_le_15", le15), ("diam_ge_30", ge30)):
        contrasts[subset_name] = {
            "visual_only_minus_geometry": paired(p5["visual_only"], p5["geometry_l2"], labels, subjects, mask),
            "visual_only_minus_fit512": paired(p5["visual_only"], p5["fit512"], labels, subjects, mask),
            "scale_vis_repro_minus_visual_only": paired(p5["scale_vis_repro"], p5["visual_only"], labels, subjects, mask),
            "scale_vis_repro_minus_fit512": paired(p5["scale_vis_repro"], p5["fit512"], labels, subjects, mask),
            "scale_vis_repro_minus_geometry": paired(p5["scale_vis_repro"], p5["geometry_l2"], labels, subjects, mask),
        }
    report = {
        "schema": "jbhi-luna25-v3a-geom-ablation",
        "primaryContrast": PRIMARY,
        "primaryResult": contrasts["diam_le_15"]["visual_only_minus_geometry"],
        "elapsedSeconds": round(time.time() - t0, 1),
        "gpu": torch.cuda.get_device_name(0),
        "summary": summary,
        "contrasts": contrasts,
        "diameterNote": "diameterMm is the connected-component box, capped by an 18 mm search radius (about 36 mm diameter). It is not an official LUNA25 diameter.",
    }
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    np.savez_compressed(OUT / "oof_p5.npz", **{f"p5_{k}": v for k, v in p5.items()}, diams=diams, labels=labels, folds=folds)
    print(json.dumps({"primary": PRIMARY, "result": report["primaryResult"], "summaryCancerP5": {k: summary[k]["cancerP5"] for k in names}}, indent=2))


if __name__ == "__main__":
    main()
