#!/usr/bin/env python3
"""v3c: one evaluation protocol for the models already trained on LUNA25.

Models are trained once per fold on the original patient-disjoint split.
Protocols A-D only change the query set, the gallery, and the Top-K filter.
They do not retrain.

Primary endpoints, fixed before the run:
  Cancer P@5 and PR-AUC of the Top-20 similarity-weighted cancer score.
Primary family, Holm-adjusted, protocol A only:
  visual_only vs fit512, visual_only vs scale_vis,
  visual_only vs identity_masked, scale_vis vs gate_full,
  each on both primary endpoints.

Does not write into v2, v3a, or v3b artifact directories.
Trace files store integer codes, not raw patient identifiers.
"""
from __future__ import annotations

import json
import time
from pathlib import Path

import numpy as np
import torch
from sklearn.metrics import average_precision_score, roc_auc_score, roc_curve

from lesion.jbhi.mn_fusion import FusionConfig, predict_mn_fusion, train_mn_fusion
from lesion.jbhi.scale_encoder import ScaleEncoderConfig, encode_scale_aware, train_scale_encoder
from lesion.jbhi.visual_only_v3 import encode_visual_only, train_visual_only
from scripts.run_jbhi_benchmark import make_patient_folds

CACHE = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25/cache")
CSV = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/datasets/external/luna25-annotations/LUNA25_Public_Training_Development_Data.csv")
OUT = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/v3c-protocol-evaluation")
N_BOOT = 5000
KS = (1, 5, 10, 20)


def used_mib(index: int = 0) -> int:
    free, total = torch.cuda.mem_get_info(index)
    return int((total - free) / (1024 ** 2))


def holm(pvals: dict[str, float]) -> dict[str, float]:
    items = sorted(pvals.items(), key=lambda kv: kv[1])
    m = len(items)
    out: dict[str, float] = {}
    running = 0.0
    for i, (name, p) in enumerate(items):
        running = max(running, min(1.0, (m - i) * float(p)))
        out[name] = running
    return out


def load_dates() -> dict[str, tuple[int, int, str, str]]:
    import csv

    out = {}
    with CSV.open(newline="", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            out[row["AnnotationID"].strip()] = (
                int(row["StudyDate"]),
                int(row["label"]),
                row["PatientID"].strip(),
                row["NoduleID"].strip(),
            )
    return out


def pairwise_l2(a: np.ndarray, b: np.ndarray) -> np.ndarray:
    bb = np.sum(b * b, axis=1, dtype=np.float32)
    out = np.empty((len(a), len(b)), dtype=np.float32)
    for i in range(0, len(a), 256):
        aa = a[i : i + 256]
        d2 = np.sum(aa * aa, axis=1, keepdims=True) + bb[None, :] - 2.0 * (aa @ b.T)
        out[i : i + 256] = np.sqrt(np.maximum(d2, 0.0))
    return out


def zscore_cube(raw: np.ndarray) -> np.ndarray:
    """Match masked_channel_zscore when every candidate is available.

    Mean and std are taken over the gallery axis. A channel whose std is
    <= 1e-6 is set to 0, which is what the v2 helper does.
    """
    x = np.asarray(raw, dtype=np.float64)
    mu = x.mean(axis=1, keepdims=True)
    sd = x.std(axis=1, keepdims=True)
    ok = sd > 1e-6
    out = np.where(ok, (x - mu) / np.where(ok, sd, 1.0), 0.0)
    return out.astype(np.float32)


def query_state(s0: np.ndarray, s2: np.ndarray, g15n: np.ndarray, ages: np.ndarray, qi: np.ndarray) -> np.ndarray:
    part = np.partition(s0, -2, axis=1)
    margin = part[:, -1] - part[:, -2]
    return np.stack(
        [s0.max(axis=1), margin, s2.max(axis=1), g15n[qi, 4], g15n[qi, 11], ages[qi] / 100.0],
        axis=1,
    ).astype(np.float32)


def build_raw(sc, fit, fov, g15n, diams, ages, genders, gallery, queries) -> np.ndarray:
    s0 = sc[queries] @ sc[gallery].T
    s1 = fit[queries] @ fit[gallery].T
    s2 = fov[queries] @ fov[gallery].T
    s3 = -pairwise_l2(g15n[queries], g15n[gallery])
    s4 = -np.abs(diams[queries, None] - diams[gallery][None, :]).astype(np.float32)
    s5 = (
        -np.abs(ages[queries, None] - ages[gallery][None, :]) / 20.0
        + 0.25 * (genders[queries, None] == genders[gallery][None, :]).astype(np.float32)
    ).astype(np.float32)
    return np.stack([s0, s1, s2, s3, s4, s5], axis=-1).astype(np.float32)


def rank_from_scores(scores: np.ndarray, gal_labels: np.ndarray, q_labels: np.ndarray, gal_patients: np.ndarray, unique_patient: bool) -> dict[str, np.ndarray]:
    n_q, n_gal = scores.shape
    if n_gal < 2:
        raise RuntimeError(f"gallery shorter than 2: {n_gal}")
    order = np.argsort(-scores, axis=1, kind="stable")
    top = np.full((n_q, 20), -1, dtype=np.int64)
    if not unique_patient:
        take = min(20, n_gal)
        top[:, :take] = order[:, :take]
    else:
        for i in range(n_q):
            seen: set[int] = set()
            filled = 0
            for j in order[i]:
                p = int(gal_patients[j])
                if p in seen:
                    continue
                seen.add(p)
                top[i, filled] = int(j)
                filled += 1
                if filled == 20:
                    break
    top_lab = np.zeros((n_q, 20), dtype=np.int64)
    top_score = np.zeros((n_q, 20), dtype=np.float32)
    valid = top >= 0
    top_lab[valid] = gal_labels[top[valid]]
    rows, cols = np.where(valid)
    top_score[rows, cols] = scores[rows, top[rows, cols]]
    rel = np.zeros((n_q, 20), dtype=np.float64)
    rel[valid] = (top_lab[valid] == q_labels[rows]).astype(np.float64)
    n_rel = (gal_labels[None, :] == q_labels[:, None]).sum(axis=1).astype(np.float64)
    out: dict[str, np.ndarray] = {"nRelevant": n_rel, "topIndex": top, "topScore": top_score}
    for k in KS:
        kk = rel[:, :k]
        kk_valid = valid[:, :k]
        hits = (kk * kk_valid).sum(axis=1)
        out[f"p{k}"] = hits / k
        out[f"recall{k}"] = hits / np.maximum(n_rel, 1.0)
    out["hit5"] = ((rel[:, :5] * valid[:, :5]).sum(axis=1) > 0).astype(np.float64)
    discounts = 1.0 / np.log2(np.arange(2, 7))
    dcg = (rel[:, :5] * discounts[None, :]).sum(axis=1)
    idcg = np.array([discounts[: min(5, int(n))].sum() if n > 0 else 1.0 for n in n_rel])
    out["ndcg5"] = dcg / np.maximum(idcg, 1e-8)
    prec = np.cumsum(rel[:, :20], axis=1) / np.arange(1, 21)[None, :]
    out["ap20"] = (prec * rel[:, :20]).sum(axis=1) / np.minimum(20.0, np.maximum(n_rel, 1.0))
    # repeated-patient diagnostic uses the raw order, before the unique-patient filter
    raw_take = min(5, n_gal)
    raw_top = order[:, :raw_take]
    raw_pat = gal_patients[raw_top]
    out["uniquePatientsInRawTop5"] = np.array([len(set(raw_pat[i].tolist())) for i in range(n_q)], dtype=np.float64)
    work = np.where(valid, top_score, np.nan)
    mx = np.nanmax(work, axis=1, keepdims=True)
    scale = np.nanstd(work, axis=1, keepdims=True)
    scale = np.where(np.isfinite(scale), scale, 0.1)
    scale = np.maximum(scale, 0.1)
    shifted = np.where(valid, top_score - mx, 0.0)
    weight = np.exp(shifted / scale) * valid
    cancer = (top_lab == 1) & valid
    out["knnCancerScore"] = (weight * cancer).sum(axis=1) / np.maximum(weight.sum(axis=1), 1e-8)
    second = np.where(valid[:, 1], top_score[:, 1], top_score[:, 0])
    out["uncertainty"] = -(top_score[:, 0] - second)
    return out


def class_summary(score: np.ndarray, labels: np.ndarray, mask: np.ndarray) -> dict:
    y = labels[mask]
    s = score[mask]
    pos = y == 1
    neg = y == 0
    row = {
        "n": int(mask.sum()),
        "nCancer": int(pos.sum()),
        "nBenign": int(neg.sum()),
        "rocAuc": float(roc_auc_score(y, s)) if pos.any() and neg.any() else None,
        "prAuc": float(average_precision_score(y, s)) if pos.any() and neg.any() else None,
        "brier": float(np.mean((s - y) ** 2)),
    }
    if pos.any() and neg.any():
        fpr, tpr, _thr = roc_curve(y, s)
        spec = 1.0 - fpr
        row["sensAt90Spec"] = float(tpr[spec >= 0.90].max()) if np.any(spec >= 0.90) else None
        row["sensAt95Spec"] = float(tpr[spec >= 0.95].max()) if np.any(spec >= 0.95) else None
        row["specAt90Sens"] = float(spec[tpr >= 0.90].max()) if np.any(tpr >= 0.90) else None
    return row


def ece_score(score: np.ndarray, y: np.ndarray, n_bins: int = 15) -> float:
    edges = np.linspace(0.0, 1.0, n_bins + 1)
    total = 0.0
    n = len(y)
    for lo, hi in zip(edges[:-1], edges[1:]):
        m = (score >= lo) & (score < hi if hi < 1 else score <= hi)
        if not np.any(m):
            continue
        total += m.sum() * abs(float(y[m].mean()) - float(score[m].mean()))
    return float(total / max(n, 1))


def selective_curve(uncertainty: np.ndarray, error: np.ndarray, cancer_mask: np.ndarray) -> dict:
    order = np.argsort(uncertainty, kind="stable")
    err = error[order].astype(np.float64)
    n = len(err)
    risks = np.cumsum(err) / np.arange(1, n + 1)
    n_err = int(np.sum(error > 0.5))
    oracle = np.concatenate([np.zeros(n - n_err), np.ones(n_err)])
    oracle_risks = np.cumsum(oracle) / np.arange(1, n + 1)
    aurc = float(risks.mean())
    keep = max(1, int(round(0.70 * n)))
    retained = order[:keep]
    cancer_m = cancer_mask.astype(bool)
    return {
        "aurc": aurc,
        "oracleAurc": float(oracle_risks.mean()),
        "eAurc": float(aurc - float(oracle_risks.mean())),
        "riskAtFull": float(error.mean()) if n else None,
        "riskAt70Coverage": float(error[order][:keep].mean()) if n else None,
        "cancerShareOfRetained70": float(cancer_m[retained].mean()) if n else None,
        "cancerRetention70": float(cancer_m[retained].sum() / max(int(cancer_m.sum()), 1)),
        "n": int(n),
        "nRetained70": int(keep),
    }


def operating_point(y: np.ndarray, s: np.ndarray) -> float:
    # F1-maximizing threshold on this set. Caller must pass validation rows only.
    best_thr, best_f1 = 0.5, -1.0
    for thr in np.unique(np.round(s, 4)):
        pred = s >= thr
        tp = np.sum(pred & (y == 1))
        fp = np.sum(pred & (y == 0))
        fn = np.sum(~pred & (y == 1))
        prec = tp / max(tp + fp, 1)
        rec = tp / max(tp + fn, 1)
        f1 = 0.0 if prec + rec == 0 else 2 * prec * rec / (prec + rec)
        if f1 > best_f1:
            best_f1 = f1
            best_thr = float(thr)
    return best_thr


def confusion_at(y: np.ndarray, s: np.ndarray, thr: float) -> dict:
    pred = s >= thr
    tp = int(np.sum(pred & (y == 1)))
    tn = int(np.sum(~pred & (y == 0)))
    fp = int(np.sum(pred & (y == 0)))
    fn = int(np.sum(~pred & (y == 1)))
    sens = tp / max(tp + fn, 1)
    spec = tn / max(tn + fp, 1)
    prec = tp / max(tp + fp, 1)
    f1 = 0.0 if prec + sens == 0 else 2 * prec * sens / (prec + sens)
    return {
        "threshold": thr,
        "f1": float(f1),
        "balancedAccuracy": float(0.5 * (sens + spec)),
        "sensitivity": float(sens),
        "specificity": float(spec),
    }


def retrieval_row(p5: np.ndarray, labels: np.ndarray, extra: dict[str, np.ndarray]) -> dict:
    pos = labels == 1
    neg = labels == 0
    cp5 = float(np.nanmean(p5[pos]))
    bp5 = float(np.nanmean(p5[neg]))
    row = {
        "p5": float(np.nanmean(p5)),
        "macroP5": 0.5 * (cp5 + bp5),
        "cancerP5": cp5,
        "benignP5": bp5,
        "nCancer": int(np.isfinite(p5[pos]).sum()),
        "nBenign": int(np.isfinite(p5[neg]).sum()),
    }
    for key, arr in extra.items():
        if key.startswith("cancer"):
            row[key] = float(np.nanmean(arr[pos]))
        elif key.startswith("benign"):
            row[key] = float(np.nanmean(arr[neg]))
        else:
            row[key] = float(np.nanmean(arr))
    return row


def boot_metric(values: np.ndarray, labels: np.ndarray, subjects: list[str], kind: str) -> dict:
    valid = np.isfinite(values)
    groups: dict[str, list[int]] = {}
    for i, s in enumerate(subjects):
        if valid[i]:
            groups.setdefault(s, []).append(i)
    pats = sorted(groups)
    rng = np.random.default_rng(42)
    obs = _reduce(values, labels, valid, kind)
    boots = []
    for _ in range(N_BOOT):
        pick = rng.integers(0, len(pats), size=len(pats))
        idx = [i for j in pick for i in groups[pats[j]]]
        if kind in {"rocAuc", "prAuc"}:
            y = labels[idx]
            if len(np.unique(y)) < 2:
                continue
        boots.append(_reduce(values, labels, np.array(idx), kind, indexed=True))
    arr = np.asarray(boots, dtype=np.float64)
    return {
        "estimate": obs,
        "ci95": [float(np.percentile(arr, 2.5)), float(np.percentile(arr, 97.5))] if len(arr) else None,
        "nEffective": int(len(arr)),
    }


def _reduce(values, labels, sel, kind: str, indexed: bool = False) -> float:
    if indexed:
        v = values[sel]
        y = labels[sel]
    else:
        v = values[sel]
        y = labels[sel]
    if kind == "cancerP5":
        return float(np.mean(v[y == 1]))
    if kind == "macroP5":
        return float(0.5 * (np.mean(v[y == 1]) + np.mean(v[y == 0])))
    if kind == "rocAuc":
        return float(roc_auc_score(y, v))
    if kind == "prAuc":
        return float(average_precision_score(y, v))
    raise ValueError(kind)


def paired_boot(a, b, labels, subjects, kind: str) -> dict:
    valid = np.isfinite(a) & np.isfinite(b)
    groups: dict[str, list[int]] = {}
    for i, s in enumerate(subjects):
        if valid[i]:
            groups.setdefault(s, []).append(i)
    pats = sorted(groups)
    rng = np.random.default_rng(42)
    obs = _reduce(a, labels, valid, kind) - _reduce(b, labels, valid, kind)
    boots = []
    for _ in range(N_BOOT):
        pick = rng.integers(0, len(pats), size=len(pats))
        idx = [i for j in pick for i in groups[pats[j]]]
        y = labels[idx]
        if kind in {"rocAuc", "prAuc"} and len(np.unique(y)) < 2:
            continue
        if kind in {"cancerP5", "macroP5"} and ((y == 1).sum() == 0 or (y == 0).sum() == 0):
            continue
        boots.append(_reduce(a, labels, np.array(idx), kind, True) - _reduce(b, labels, np.array(idx), kind, True))
    arr = np.asarray(boots, dtype=np.float64)
    lo, hi = float(np.percentile(arr, 2.5)), float(np.percentile(arr, 97.5))
    p_le = float(np.mean(arr <= 0.0))
    p_ge = float(np.mean(arr >= 0.0))
    pval = float(min(1.0, 2.0 * min(p_le, p_ge)))
    return {"diff": obs, "ci95": [lo, hi], "pValue": pval, "nEffective": int(len(arr)), "significantUnadjusted": bool(lo > 0.0 or hi < 0.0)}


def main() -> None:
    if not torch.cuda.is_available():
        raise RuntimeError("CUDA is not available")
    if used_mib(0) > 2048:
        raise RuntimeError(f"GPU 0 occupied: {used_mib(0)} MiB")
    torch.backends.cudnn.benchmark = False
    t0 = time.time()
    recs = json.loads((CACHE / "luna25_records.json").read_text(encoding="utf-8"))
    dates = load_dates()
    e_fit = np.load(CACHE / "luna25_fit512.npy").astype(np.float32)
    e_fov = np.load(CACHE / "luna25_fov32_64.npy").astype(np.float32)
    g15 = np.load(CACHE / "luna25_geom16.npy")[:, :15].astype(np.float32)
    n = len(recs)
    labels = np.asarray([int(r["label"]) for r in recs], dtype=np.int64)
    subjects = [str(r["subjectId"]) for r in recs]
    nodules = [str(r["noduleId"]) for r in recs]
    case_ids = [str(r["caseId"]) for r in recs]
    diams = np.asarray([float(r["diameterMm"]) for r in recs], dtype=np.float64)
    ages = np.asarray([float(r["age"]) for r in recs], dtype=np.float64)
    genders = np.asarray([float(r["gender"]) for r in recs], dtype=np.float64)
    missing = [c for c in case_ids if c not in dates]
    if missing:
        raise RuntimeError(f"{len(missing)} cache records have no CSV row")
    csv_label_mismatch = sum(int(dates[c][1] != int(lb)) for c, lb in zip(case_ids, labels))
    study_date = np.asarray([dates[c][0] for c in case_ids], dtype=np.int64)
    folds = make_patient_folds(subjects, labels, n_folds=5, seed=42)
    patient_code = {p: i for i, p in enumerate(sorted(set(subjects)))}
    nodule_code = {p: i for i, p in enumerate(sorted(set(nodules)))}
    pcode = np.asarray([patient_code[s] for s in subjects], dtype=np.int64)
    ncode = np.asarray([nodule_code[s] for s in nodules], dtype=np.int64)
    by_nod: dict[str, list[int]] = {}
    by_pat: dict[str, list[int]] = {}
    for i, (nd, pt) in enumerate(zip(nodules, subjects)):
        by_nod.setdefault(nd, []).append(i)
        by_pat.setdefault(pt, []).append(i)
    conflict_nodules = 0
    for idxs in by_nod.values():
        if len(set(int(labels[i]) for i in idxs)) > 1:
            conflict_nodules += 1
    first_nodule = np.zeros(n, dtype=bool)
    for idxs in by_nod.values():
        pick = sorted(idxs, key=lambda i: (int(study_date[i]), case_ids[i]))[0]
        first_nodule[pick] = True
    one_patient = np.zeros(n, dtype=bool)
    for idxs in by_pat.values():
        pick = sorted(idxs, key=lambda i: (int(study_date[i]), case_ids[i]))[0]
        one_patient[pick] = True
    first_is_one = int(np.sum(first_nodule & one_patient))

    methods = (
        "fit512", "fov32_64", "geometry_l2", "diameter", "age_sex",
        "scale_vis", "visual_only", "identity_masked", "static_z", "gate_zero_meta", "gate_full",
    )
    protocols = ("A_all_records", "B_first_per_nodule", "C_one_query_per_patient", "D_unique_patient_topk")
    store = {
        proto: {m: {k: np.full(n, np.nan) for k in ("p1", "p5", "p10", "p20", "recall5", "recall20", "hit5", "ndcg5", "ap20", "knn", "uncertainty", "uniqueTop5")} for m in methods}
        for proto in protocols
    }
    topk_idx = {proto: {m: np.full((n, 20), -1, dtype=np.int32) for m in methods} for proto in protocols}
    topk_score = {proto: {m: np.full((n, 20), np.nan, dtype=np.float32) for m in methods} for proto in protocols}
    thr_f1 = {m: np.full(5, np.nan) for m in methods}

    for fold in range(5):
        val_f = (fold + 1) % 5
        te_all = np.where(folds == fold)[0]
        va_all = np.where(folds == val_f)[0]
        tr_all = np.where((folds != fold) & (folds != val_f))[0]
        gm = g15[tr_all].mean(axis=0)
        gs = g15[tr_all].std(axis=0)
        gs[gs < 1e-6] = 1.0
        g15n = ((g15 - gm) / gs).astype(np.float32)
        cfg = ScaleEncoderConfig(visual_dim=1024, geom_dim=15, aux_visual_dim=1024, epochs=35, batch_size=256, seed=42 + fold)
        print(f"fold {fold} train scale_vis", flush=True)
        model, sm, ss = train_scale_encoder(e_fit[tr_all], g15[tr_all], labels[tr_all], cfg=cfg, e_aux_train=e_fov[tr_all], device="cuda:0")
        z_sc = encode_scale_aware(model, e_fit, g15, sm, ss, e_aux=e_fov)
        del model
        torch.cuda.empty_cache()
        print(f"fold {fold} train visual_only and identity_masked", flush=True)
        vonly = train_visual_only(e_fit[tr_all], labels[tr_all], cfg, e_aux_train=e_fov[tr_all], device="cuda:0")
        z_vo = encode_visual_only(vonly, e_fit, e_fov)
        del vonly
        info: dict = {}
        masked = train_visual_only(
            e_fit[tr_all], labels[tr_all], cfg, e_aux_train=e_fov[tr_all], device="cuda:0",
            nodule_ids=ncode[tr_all], pair_stats=info,
        )
        z_id = encode_visual_only(masked, e_fit, e_fov)
        del masked
        torch.cuda.empty_cache()

        raw_va = build_raw(z_sc, e_fit, e_fov, g15n, diams, ages, genders, tr_all, va_all)
        z_va = zscore_cube(raw_va)
        qs_va = query_state(raw_va[:, :, 0], raw_va[:, :, 2], g15n, ages, va_all)
        avail = np.ones(z_va.shape, dtype=np.float32)
        pos_rate = float(labels[va_all].mean())
        wp, wn = 0.5 / max(pos_rate, 1e-3), 0.5 / max(1.0 - pos_rate, 1e-3)
        gal_high = (labels[tr_all] == 1).astype(np.float32)
        items = []
        for i in range(len(va_all)):
            items.append({
                "scores": z_va[i],
                "avail": avail[i],
                "query_state": qs_va[i],
                "relevance": (labels[tr_all] == labels[va_all[i]]).astype(np.float32),
                "gallery_high": gal_high,
                "query_label": int(labels[va_all[i]]),
                "query_weight": wp if labels[va_all[i]] == 1 else wn,
            })
        print(f"fold {fold} train fusion", flush=True)
        f_model, f_mean, f_std = train_mn_fusion(
            items,
            FusionConfig(
                num_channels=6, query_state_dim=6, modality_dropout_max=0.5,
                mandatory_channels=(0, 1, 2, 3), attr_channel_idx=5, attr_state_idx=5,
                epochs=100, seed=42 + fold,
            ),
            device="cuda:0",
        )

        def score_pack(gallery: np.ndarray, queries: np.ndarray) -> dict[str, np.ndarray]:
            raw = build_raw(z_sc, e_fit, e_fov, g15n, diams, ages, genders, gallery, queries)
            zz = zscore_cube(raw)
            qs = query_state(raw[:, :, 0], raw[:, :, 2], g15n, ages, queries)
            av = np.ones_like(zz)
            fused, _ = predict_mn_fusion(f_model, zz, av, qs, f_mean, f_std)
            av0 = av.copy()
            av0[:, :, 5] = 0.0
            qs0 = qs.copy()
            qs0[:, 5] = 0.0
            nometa, _ = predict_mn_fusion(f_model, zz, av0, qs0, f_mean, f_std)
            static = (zz[:, :, 1] + 0.5 * zz[:, :, 5] + 0.25 * zz[:, :, 4]) / 1.75
            return {
                "fit512": raw[:, :, 1],
                "fov32_64": raw[:, :, 2],
                "geometry_l2": raw[:, :, 3],
                "diameter": raw[:, :, 4],
                "age_sex": raw[:, :, 5],
                "scale_vis": raw[:, :, 0],
                "visual_only": z_vo[queries] @ z_vo[gallery].T,
                "identity_masked": z_id[queries] @ z_id[gallery].T,
                "static_z": static,
                "gate_zero_meta": nometa,
                "gate_full": fused,
            }

        # Validation thresholds use the original gallery, not a protocol-specific retraining.
        pack_va = score_pack(tr_all, va_all)
        for name, mat in pack_va.items():
            ranked = rank_from_scores(mat, labels[tr_all], labels[va_all], pcode[tr_all], unique_patient=False)
            thr_f1[name][fold] = operating_point(labels[va_all], ranked["knnCancerScore"])

        specs = {
            "A_all_records": (te_all, tr_all, False),
            "B_first_per_nodule": (te_all[first_nodule[te_all]], tr_all[first_nodule[tr_all]], False),
            "C_one_query_per_patient": (te_all[one_patient[te_all]], tr_all[first_nodule[tr_all]], False),
            "D_unique_patient_topk": (te_all, tr_all, True),
        }
        for proto, (queries, gallery, unique) in specs.items():
            pack = score_pack(gallery, queries)
            for name, mat in pack.items():
                ranked = rank_from_scores(mat, labels[gallery], labels[queries], pcode[gallery], unique)
                slot = store[proto][name]
                for key, dest in (
                    ("p1", "p1"), ("p5", "p5"), ("p10", "p10"), ("p20", "p20"),
                    ("recall5", "recall5"), ("recall20", "recall20"), ("hit5", "hit5"),
                    ("ndcg5", "ndcg5"), ("ap20", "ap20"), ("knnCancerScore", "knn"),
                    ("uncertainty", "uncertainty"), ("uniquePatientsInRawTop5", "uniqueTop5"),
                ):
                    slot[dest][queries] = ranked[key]
                local = ranked["topIndex"]
                glob = np.full(local.shape, -1, dtype=np.int32)
                ok = local >= 0
                glob[ok] = gallery[local[ok]].astype(np.int32)
                topk_idx[proto][name][queries] = glob
                topk_score[proto][name][queries] = ranked["topScore"]
        del f_model
        torch.cuda.empty_cache()
        te_p5 = store["A_all_records"]["fit512"]["p5"][te_all]
        print(f"fold {fold} done fit512_p5={float(np.nanmean(te_p5)):.6f}", flush=True)

    # Protocol summaries and checks.
    summaries = {}
    pred_pos = {proto: {} for proto in protocols}
    for proto in protocols:
        summaries[proto] = {}
        for name in methods:
            p5 = store[proto][name]["p5"]
            mask = np.isfinite(p5)
            extra = {}
            for k in (1, 10, 20):
                extra[f"p{k}"] = store[proto][name][f"p{k}"]
                extra[f"cancerP{k}"] = store[proto][name][f"p{k}"]
                extra[f"benignP{k}"] = store[proto][name][f"p{k}"]
            extra["recall5"] = store[proto][name]["recall5"]
            extra["recall20"] = store[proto][name]["recall20"]
            extra["cancerRecall5"] = store[proto][name]["recall5"]
            extra["cancerRecall20"] = store[proto][name]["recall20"]
            extra["cancerHit5"] = store[proto][name]["hit5"]
            extra["ndcg5"] = store[proto][name]["ndcg5"]
            extra["cancerNdcg5"] = store[proto][name]["ndcg5"]
            extra["ap20"] = store[proto][name]["ap20"]
            extra["cancerAp20"] = store[proto][name]["ap20"]
            extra["uniquePatientsInRawTop5"] = store[proto][name]["uniqueTop5"]
            summaries[proto][name] = retrieval_row(p5, labels, extra)
            knn = store[proto][name]["knn"]
            summaries[proto][name]["classification"] = class_summary(knn, labels, mask)
            y = labels[mask]
            s = knn[mask]
            pred_thr = np.full(n, np.nan)
            for fold in range(5):
                q = np.where((folds == fold) & mask)[0]
                pred_thr[q] = thr_f1[name][fold]
            pred = s >= pred_thr[mask]
            yy = y
            tp = int(np.sum(pred & (yy == 1)))
            tn = int(np.sum(~pred & (yy == 0)))
            fp = int(np.sum(pred & (yy == 0)))
            fn = int(np.sum(~pred & (yy == 1)))
            sens = tp / max(tp + fn, 1)
            spec = tn / max(tn + fp, 1)
            prec = tp / max(tp + fp, 1)
            f1 = 0.0 if prec + sens == 0 else 2 * prec * sens / (prec + sens)
            summaries[proto][name]["atValThreshold"] = {
                "f1": float(f1),
                "balancedAccuracy": float(0.5 * (sens + spec)),
                "sensitivity": float(sens),
                "specificity": float(spec),
                "thresholdNote": "F1 threshold is chosen on the validation fold and applied to that fold's test queries. It is not the v2 risk gate.",
            }
            called = np.full(n, -1, dtype=np.int8)
            called[mask] = pred.astype(np.int8)
            pred_pos[proto][name] = called
            summaries[proto][name]["ece"] = ece_score(s, yy.astype(np.float64))
            unc = store[proto][name]["uncertainty"][mask]
            cancer_m = yy == 1
            summaries[proto][name]["selectiveClassification"] = selective_curve(
                unc, (pred != cancer_m).astype(np.float64), cancer_m
            )
            summaries[proto][name]["selectiveClassification"]["note"] = (
                "Error is a wrong cancer call at the validation F1 threshold. "
                "Uncertainty is the negative gap between the first and second retained score. "
                "This is not the v2 six-dimensional gate."
            )
            summaries[proto][name]["selectiveRetrieval"] = selective_curve(
                unc, (p5[mask] < 0.6).astype(np.float64), cancer_m
            )
            summaries[proto][name]["selectiveRetrieval"]["note"] = (
                "Error is P@5 < 0.6, the v2 retrieval-error definition. "
                "Uncertainty is the score gap, not the v2 six-dimensional gate. "
                "Do not compare this AURC with the published gate AURC."
            )

    subjects_arr = subjects
    family = {}
    a = "A_all_records"
    pairs = (
        ("visual_only_minus_fit512", "visual_only", "fit512"),
        ("visual_only_minus_scale_vis", "visual_only", "scale_vis"),
        ("visual_only_minus_identity_masked", "visual_only", "identity_masked"),
        ("scale_vis_minus_gate_full", "scale_vis", "gate_full"),
    )
    for metric, key in (("cancerP5", "p5"), ("prAuc", "knn")):
        for cname, left, right in pairs:
            if metric == "cancerP5":
                family[f"{cname}_{metric}"] = paired_boot(
                    store[a][left][key], store[a][right][key], labels, subjects_arr, "cancerP5"
                )
            else:
                family[f"{cname}_{metric}"] = paired_boot(
                    store[a][left][key], store[a][right][key], labels, subjects_arr, "prAuc"
                )
    adj = holm({k: v["pValue"] for k, v in family.items()})
    for k in family:
        family[k]["pHolm"] = adj[k]

    secondary = {}
    for proto in protocols:
        secondary[proto] = {
            "visual_only_minus_fit512_cancerP5": paired_boot(
                store[proto]["visual_only"]["p5"], store[proto]["fit512"]["p5"], labels, subjects_arr, "cancerP5"
            ),
            "scale_vis_minus_gate_full_cancerP5": paired_boot(
                store[proto]["scale_vis"]["p5"], store[proto]["gate_full"]["p5"], labels, subjects_arr, "cancerP5"
            ),
            "visual_only_macroP5": boot_metric(store[proto]["visual_only"]["p5"], labels, subjects_arr, "macroP5"),
            "visual_only_rocAuc": boot_metric(store[proto]["visual_only"]["knn"], labels, subjects_arr, "rocAuc"),
        }

    published_fit = 0.8797987992860621
    published_vis_cancer = 0.36396396396396397
    published_visual_only_cancer = 0.36936936936936937
    published_identity_cancer = 0.3686486486486487
    chance = np.full(n, np.nan)
    for fold in range(5):
        te = np.where(folds == fold)[0]
        tr = np.where((folds != fold) & (folds != (fold + 1) % 5))[0]
        chance[te] = (labels[te, None] == labels[tr][None, :]).mean(axis=1)
    chance_row = {
        "overall": float(np.mean(chance)),
        "cancer": float(np.mean(chance[labels == 1])),
        "benign": float(np.mean(chance[labels == 0])),
        "note": "Expected precision of a random ranking under protocol A. This is not a trained method.",
    }
    proxy_bins = {
        "proxyDiam_le_15": diams <= 15.0,
        "proxyDiam_15_to_30": (diams > 15.0) & (diams < 30.0),
        "proxyDiam_ge_30": diams >= 30.0,
    }
    strata = {}
    for name in ("fit512", "scale_vis", "visual_only", "identity_masked", "gate_full"):
        strata[name] = {}
        p5 = store[a][name]["p5"]
        for bname, bmask in proxy_bins.items():
            m = bmask & (labels == 1) & np.isfinite(p5)
            strata[name][bname] = {
                "n": int(m.sum()),
                "cancerP5": float(np.mean(p5[m])) if np.any(m) else None,
            }
    repeated = {}
    for name in ("fit512", "visual_only", "scale_vis", "gate_full"):
        u = store[a][name]["uniqueTop5"]
        repeated[name] = {
            "meanUniquePatientsInRawTop5": float(np.nanmean(u)),
            "fractionOfQueriesWithARepeatedPatientInRawTop5": float(np.nanmean(u < 5.0)),
        }
    report = {
        "schema": "v3c-protocol-evaluation",
        "elapsedSeconds": round(time.time() - t0, 1),
        "gpu": torch.cuda.get_device_name(0),
        "bootstrapDraws": N_BOOT,
        "primaryEndpoints": ["cancerP5", "prAuc"],
        "holmFamily": "protocol A, four contrasts, two primary endpoints",
        "labelAudit": {
            "csvLabelMismatches": int(csv_label_mismatch),
            "nodulesWithConflictingLabelsAcrossTime": int(conflict_nodules),
            "nFirstPerNodule": int(first_nodule.sum()),
            "nOneQueryPerPatient": int(one_patient.sum()),
            "nPatientsWhoseFirstRecordIsAlsoANoduleFirst": first_is_one,
            "studyDateUsedOnlyToOrderRecords": True,
            "modelInputsDoNotIncludeAnotherTimepoint": True,
        },
        "chanceSameLabel": chance_row,
        "allBenignClassificationAccuracy": float(np.mean(labels == 0)),
        "proxyDiameterStrataProtocolA": strata,
        "proxyDiameterNote": "diameterMm is the cached automatic estimate. The search radius caps it near 36 mm. The >=30 mm bin is not a clinical large-nodule stratum.",
        "repeatedPatientInRawTop5": repeated,
        "reproduction": {
            "fit512_p5_delta_vs_published": float(summaries[a]["fit512"]["p5"] - published_fit),
            "scale_vis_cancerP5_delta_vs_published": float(summaries[a]["scale_vis"]["cancerP5"] - published_vis_cancer),
            "visual_only_cancerP5_delta_vs_v3a": float(summaries[a]["visual_only"]["cancerP5"] - published_visual_only_cancer),
            "identity_masked_cancerP5_delta_vs_v3b": float(summaries[a]["identity_masked"]["cancerP5"] - published_identity_cancer),
        },
        "valF1Thresholds": {m: [None if not np.isfinite(x) else float(x) for x in thr_f1[m]] for m in methods},
        "oofSchema": {
            "topIdx": "Global row index into the 6163-record cache, or -1 if that query is outside the protocol or the slot is empty. Not a raw patient identifier.",
            "topScore": "Score used to rank that slot. Scales differ across methods.",
            "calledPositive": "1 if the kNN cancer score is at least the validation F1 threshold, 0 otherwise, -1 if the record is not a query in that protocol.",
            "identifiers": "Only anonymous integer codes are stored.",
        },
        "summaries": summaries,
        "primaryFamily": family,
        "secondary": secondary,
        "protocols": {
            "A_all_records": "All records. Gallery is the three training folds.",
            "B_first_per_nodule": "Earliest StudyDate per nodule, tie-break AnnotationID. Same rule for queries and gallery.",
            "C_one_query_per_patient": "Query is the patient's earliest record. Gallery is the earliest record of each nodule in the training folds.",
            "D_unique_patient_topk": "Same queries and gallery as A. Top-K keeps at most one candidate per patient.",
        },
    }
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "report.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    np.savez_compressed(
        OUT / "oof_scores.npz",
        labels=labels,
        folds=folds,
        anon_patient=pcode,
        anon_nodule=ncode,
        study_date=study_date,
        proxy_diameter_mm=diams.astype(np.float32),
        first_nodule=first_nodule,
        one_patient=one_patient,
        **{f"{proto}__{name}__p5": store[proto][name]["p5"] for proto in protocols for name in methods},
        **{f"{proto}__{name}__knn": store[proto][name]["knn"] for proto in protocols for name in methods},
        **{f"{proto}__{name}__uncertainty": store[proto][name]["uncertainty"] for proto in protocols for name in methods},
        **{f"{proto}__{name}__topIdx": topk_idx[proto][name] for proto in protocols for name in methods},
        **{f"{proto}__{name}__topScore": topk_score[proto][name] for proto in protocols for name in methods},
        **{f"{proto}__{name}__calledPositive": pred_pos[proto][name] for proto in protocols for name in methods},
    )
    if abs(report["reproduction"]["fit512_p5_delta_vs_published"]) > 1e-6:
        raise RuntimeError(f"Fit-512 P@5 did not reproduce: {report['reproduction']}")
    print(json.dumps({
        "elapsed": report["elapsedSeconds"],
        "reproduction": report["reproduction"],
        "labelAudit": report["labelAudit"],
        "A_cancerP5": {m: summaries[a][m]["cancerP5"] for m in methods},
        "A_prAuc": {m: summaries[a][m]["classification"]["prAuc"] for m in ("fit512", "scale_vis", "visual_only", "identity_masked", "gate_full")},
        "primary": {k: {"diff": family[k]["diff"], "ci95": family[k]["ci95"], "p": family[k]["pValue"], "pHolm": family[k]["pHolm"]} for k in family},
    }, indent=2))


if __name__ == "__main__":
    main()
