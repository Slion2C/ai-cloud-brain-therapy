#!/usr/bin/env python3
"""Read-only LUNA25 protocol audit.

Uses the cached v2 embeddings and records. Does not train, and does not write
into the v2 artifact directory. Patient identifiers are not included in the output.
"""
from __future__ import annotations

import json
from collections import Counter
from pathlib import Path

import numpy as np

from experiments.run_jbhi_benchmark import make_patient_folds, patient_paired_bootstrap, ranking_metrics_for_query


CACHE = Path(
    "/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25/cache"
)
OUT = Path(
    "/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-luna25-protocol-audit-v3"
)
REPORT = Path(
    "/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-external-luna25/luna25_5fold_report.json"
)


def summarize(name: str, p5: np.ndarray, labels: np.ndarray, top20: np.ndarray | None, subjects: list[str]) -> dict:
    pos = labels == 1
    neg = labels == 0
    cp5 = float(np.nanmean(p5[pos]))
    bp5 = float(np.nanmean(p5[neg]))
    row = {
        "p5": float(np.nanmean(p5)),
        "macroP5": 0.5 * (cp5 + bp5),
        "cancerP5": cp5,
        "benignP5": bp5,
        "nCancerScored": int(np.isfinite(p5[pos]).sum()),
        "nBenignScored": int(np.isfinite(p5[neg]).sum()),
    }
    if top20 is not None and np.isfinite(top20).all():
        from sklearn.metrics import roc_auc_score

        row["cancerRiskAUC"] = float(roc_auc_score(labels, top20))
    return row


def size_bin(diam: float) -> str:
    if diam < 6.0:
        return "lt6"
    if diam <= 15.0:
        return "mm6to15"
    return "gt15"


def main() -> None:
    recs = json.loads((CACHE / "luna25_records.json").read_text(encoding="utf-8"))
    e_fit = np.load(CACHE / "luna25_fit512.npy")
    e_fov = np.load(CACHE / "luna25_fov32_64.npy")
    g16 = np.load(CACHE / "luna25_geom16.npy")
    if not (len(recs) == len(e_fit) == len(e_fov) == len(g16)):
        raise RuntimeError("cache lengths differ")

    labels = np.asarray([int(r["label"]) for r in recs], dtype=np.int64)
    subjects = [str(r["subjectId"]) for r in recs]
    nodules = [str(r["noduleId"]) for r in recs]
    diams = np.asarray([float(r["diameterMm"]) for r in recs], dtype=np.float64)
    ages = np.asarray([float(r["age"]) for r in recs], dtype=np.float64)
    genders = np.asarray([float(r["gender"]) for r in recs], dtype=np.float64)
    g15 = g16[:, :15].astype(np.float64)
    folds = make_patient_folds(subjects, labels, n_folds=5, seed=42)

    # Multiplicity. Identifiers stay on the server; only counts leave.
    by_patient: dict[str, list[int]] = {}
    by_nodule: dict[str, list[int]] = {}
    for i, (s, n) in enumerate(zip(subjects, nodules)):
        by_patient.setdefault(s, []).append(i)
        by_nodule.setdefault(n, []).append(i)
    nodule_patients = {n: {subjects[i] for i in idxs} for n, idxs in by_nodule.items()}
    cross_patient_nodules = sum(1 for pats in nodule_patients.values() if len(pats) > 1)
    ann_per_nodule = np.asarray([len(v) for v in by_nodule.values()])
    pos_nodules = {n for n, idxs in by_nodule.items() if any(labels[i] == 1 for i in idxs)}
    pos_patients = {s for s, idxs in by_patient.items() if any(labels[i] == 1 for i in idxs)}
    cancer_followup_queries = 0
    for i in np.where(labels == 1)[0]:
        others = [j for j in by_nodule[nodules[i]] if j != i]
        if others:
            cancer_followup_queries += 1

    methods = ("fit512", "fov32_64", "diameter", "geometry_l2", "age_sex")
    store = {
        m: {
            "p5": np.full(len(recs), np.nan),
            "top20": np.full(len(recs), np.nan),
            "sizeControlledP5": np.full(len(recs), np.nan),
        }
        for m in methods
    }
    overlap = []
    random_same = np.full(len(recs), np.nan)
    gallery_same_nodule_hits = 0
    gallery_same_patient_hits = 0
    checked_pairs = 0

    fit_norm = e_fit / np.maximum(np.linalg.norm(e_fit, axis=1, keepdims=True), 1e-8)
    fov_norm = e_fov / np.maximum(np.linalg.norm(e_fov, axis=1, keepdims=True), 1e-8)
    # The v2 evaluator uses the raw dot product, not a second normalization.
    raw_fit_norm = np.linalg.norm(e_fit, axis=1)

    for fold in range(5):
        val_f = (fold + 1) % 5
        te = np.where(folds == fold)[0]
        va = np.where(folds == val_f)[0]
        tr = np.where((folds != fold) & (folds != val_f))[0]
        te_p, tr_p = set(subjects[i] for i in te), set(subjects[i] for i in tr)
        va_p = set(subjects[i] for i in va)
        overlap.append(
            {
                "fold": fold,
                "nTest": int(len(te)),
                "nVal": int(len(va)),
                "nGallery": int(len(tr)),
                "testGalleryPatientOverlap": len(te_p & tr_p),
                "testValPatientOverlap": len(te_p & va_p),
                "valGalleryPatientOverlap": len(va_p & tr_p),
            }
        )
        te_nod = set(nodules[i] for i in te)
        tr_nod = set(nodules[i] for i in tr)
        gallery_same_nodule_hits += len(te_nod & tr_nod)
        gallery_same_patient_hits += len(te_p & tr_p)
        checked_pairs += 1

        gm = g15[tr].mean(axis=0)
        gs = g15[tr].std(axis=0)
        gs[gs < 1e-6] = 1.0
        g15n = (g15 - gm) / gs
        gal_labels = labels[tr]
        gal_diams = diams[tr]
        same_rate = np.array([(gal_labels == int(labels[qi])).mean() for qi in te])
        random_same[te] = same_rate

        dots_fit = e_fit[tr] @ e_fit[te].T
        dots_fov = e_fov[tr] @ e_fov[te].T
        for col, qi in enumerate(te):
            d_diam = -np.abs(gal_diams - diams[qi])
            d_geom = -np.linalg.norm(g15n[tr] - g15n[qi][None, :], axis=1)
            d_demo = -np.abs(ages[tr] - ages[qi]) / 20.0 + 0.25 * (genders[tr] == genders[qi])
            packed = {
                "fit512": dots_fit[:, col],
                "fov32_64": dots_fov[:, col],
                "diameter": d_diam,
                "geometry_l2": d_geom,
                "age_sex": d_demo,
            }
            for name, scores in packed.items():
                rm = ranking_metrics_for_query(scores, gal_labels, int(labels[qi]), gal_diams, float(diams[qi]))
                store[name]["p5"][qi] = rm["p5"]
                store[name]["top20"][qi] = rm["top5HighProb"]
                store[name]["sizeControlledP5"][qi] = rm["sizeControlledP5"]

    published = json.loads(REPORT.read_text(encoding="utf-8"))["summary"]
    summary = {}
    for name in methods:
        summary[name] = summarize(name, store[name]["p5"], labels, store[name]["top20"], subjects)
        sc = store[name]["sizeControlledP5"]
        summary[name]["sizeControlledP5"] = float(np.nanmean(sc))
        summary[name]["sizeControlledCoverage"] = float(np.isfinite(sc).mean())

    def boot_cancer(a_name: str, b_name: str) -> dict:
        pos = labels == 1
        return patient_paired_bootstrap(
            store[a_name]["p5"][pos],
            store[b_name]["p5"][pos],
            [subjects[i] for i in np.where(pos)[0]],
        )

    bins = ("lt6", "mm6to15", "gt15")
    by_size = {}
    cancer_idx = np.where(labels == 1)[0]
    bin_of = np.asarray([size_bin(diams[i]) for i in range(len(recs))])
    for b in bins:
        mask = bin_of == b
        cmask = mask & (labels == 1)
        by_size[b] = {
            "nRecords": int(mask.sum()),
            "nCancer": int(cmask.sum()),
            "cancerPrevalence": float(labels[mask].mean()) if mask.any() else None,
            "medianDiameterMm": float(np.median(diams[mask])) if mask.any() else None,
        }
        for name in ("fit512", "diameter", "geometry_l2"):
            by_size[b][name + "CancerP5"] = float(np.nanmean(store[name]["p5"][cmask])) if cmask.any() else None

    # Training-fold same-nodule neighbors. Test gallery excludes them; this only describes the training shortcut.
    same_nodule_in_train = {"cancer": [], "benign": []}
    for fold in range(5):
        val_f = (fold + 1) % 5
        tr = np.where((folds != fold) & (folds != val_f))[0]
        tr_set = set(int(i) for i in tr)
        for i in tr:
            mates = [j for j in by_nodule[nodules[i]] if j != i and j in tr_set]
            bucket = "cancer" if labels[i] == 1 else "benign"
            same_nodule_in_train[bucket].append(len(mates))

    out = {
        "schema": "jbhi-luna25-protocol-audit-v3",
        "note": "Recomputed from v2 cache with the v2 patient folds and ranking function. SCALE-Vis and SCALE-Gate scores were not saved, so they are not recomputed here.",
        "nRecords": len(recs),
        "nPatients": len(by_patient),
        "nNoduleIds": len(by_nodule),
        "nCancerRecords": int(labels.sum()),
        "nCancerNoduleIds": len(pos_nodules),
        "nCancerPatients": len(pos_patients),
        "noduleIdsSharedAcrossPatients": int(cross_patient_nodules),
        "annotationsPerNodule": {
            "mean": float(ann_per_nodule.mean()),
            "max": int(ann_per_nodule.max()),
            "fractionNodulesWithMultipleAnnotations": float((ann_per_nodule > 1).mean()),
            "histogram": {str(k): int(v) for k, v in sorted(Counter(ann_per_nodule.tolist()).items())},
        },
        "cancerQueriesWithAnotherAnnotationOfSameNodule": int(cancer_followup_queries),
        "embeddingL2": {
            "fit512Median": float(np.median(raw_fit_norm)),
            "fit512Min": float(raw_fit_norm.min()),
            "fit512Max": float(raw_fit_norm.max()),
            "meanAbsCosineMinusDot": float(np.mean(np.abs((fit_norm @ fit_norm[0]) - (e_fit @ e_fit[0]) / max(raw_fit_norm[0], 1e-8)))),
        },
        "patientDisjoint": {
            "foldsChecked": checked_pairs,
            "sumTestGalleryPatientOverlaps": int(gallery_same_patient_hits),
            "sumTestGalleryNoduleOverlaps": int(gallery_same_nodule_hits),
            "folds": overlap,
        },
        "sameNoduleMatesInsideTrainingFold": {
            "cancerMean": float(np.mean(same_nodule_in_train["cancer"])),
            "benignMean": float(np.mean(same_nodule_in_train["benign"])),
            "cancerFractionWithAtLeastOne": float(np.mean(np.asarray(same_nodule_in_train["cancer"]) > 0)),
            "benignFractionWithAtLeastOne": float(np.mean(np.asarray(same_nodule_in_train["benign"]) > 0)),
        },
        "randomSameLabelRate": {
            "overall": float(np.nanmean(random_same)),
            "cancer": float(np.nanmean(random_same[labels == 1])),
            "benign": float(np.nanmean(random_same[labels == 0])),
        },
        "summary": summary,
        "publishedFit512": published["v2_fit512_baseline"],
        "fit512ReproductionDeltaP5": summary["fit512"]["p5"] - published["v2_fit512_baseline"]["p5"],
        "bootstrapCancerP5": {
            "fit512_minus_diameter": boot_cancer("fit512", "diameter"),
            "diameter_minus_geometry": boot_cancer("diameter", "geometry_l2"),
            "fit512_minus_geometry": boot_cancer("fit512", "geometry_l2"),
            "fit512_minus_ageSex": boot_cancer("fit512", "age_sex"),
        },
        "byDiameterBin": by_size,
    }
    OUT.mkdir(parents=True, exist_ok=True)
    dest = OUT / "protocol_audit.json"
    dest.write_text(json.dumps(out, indent=2), encoding="utf-8")
    print(json.dumps({k: out[k] for k in ("nRecords", "nPatients", "nNoduleIds", "nCancerRecords", "nCancerNoduleIds", "nCancerPatients", "patientDisjoint", "fit512ReproductionDeltaP5")}, indent=2))
    print("WROTE", dest)


if __name__ == "__main__":
    main()
