#!/usr/bin/env python3
"""Generate publication-grade experimental diagnostic figures (300 DPI PNG + vector PDF) from JBHI JSON reports."""
from __future__ import annotations

import json
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np

plt.rcParams.update(
    {
        "font.family": "DejaVu Sans",
        "font.size": 10,
        "axes.titlesize": 11,
        "axes.labelsize": 10,
        "legend.fontsize": 9,
        "xtick.labelsize": 9,
        "ytick.labelsize": 9,
        "axes.spines.top": False,
        "axes.spines.right": False,
        "axes.grid": True,
        "grid.alpha": 0.25,
        "grid.linestyle": "--",
    }
)


def plot_missingness_and_selective(report_5fold: dict, out_dir: Path) -> None:
    fig, axes = plt.subplots(1, 2, figsize=(11.2, 4.3), dpi=300)

    # Panel A: Missingness Robustness Curve (Exp 2)
    ax = axes[0]
    exp2 = report_5fold["exp2_missingnessRobustness_P5"]
    rates = [0, 25, 50, 75, 100]
    series = [
        ("baseline_medimageinsight", "MedImageInsight Baseline", "#64748b", "--", "o"),
        ("static_rrf_v4", "Static RRF (v4)", "#f59e0b", "-.", "s"),
        ("static_masked_zscore", "Static Masked Z-Score", "#2563eb", ":", "^"),
        ("scale_gate_full", "SCALE-Gate (Ours)", "#dc2626", "-", "D"),
    ]
    for key, label, color, ls, mk in series:
        ys = [exp2[f"drop_{r}pct"][key] * 100.0 for r in rates]
        lw = 2.4 if key == "scale_gate_full" else 1.7
        ax.plot(rates, ys, label=label, color=color, linestyle=ls, marker=mk, linewidth=lw, markersize=5.5)
    ax.set_xlabel("Clinical Structured Attribute Missingness (%)")
    ax.set_ylabel("Full-Gallery Precision@5 (%)")
    ax.set_title("(a) Missingness Robustness Stress Test (5-Fold CV)")
    ax.set_xticks(rates)
    ax.set_ylim(73.5, 83.0)
    ax.legend(loc="lower left", frameon=True, framealpha=0.92)

    # Panel B: Selective Prediction Risk-Coverage Curve (Exp 3)
    ax = axes[1]
    exp3 = report_5fold["exp3_selectivePrediction"]
    covs = [60, 70, 80, 90, 100]
    for key, label, color, ls, mk in [
        ("legacyHeuristicGate", f"Legacy Heuristic Gate (AURC={exp3['legacyHeuristicGate']['aurc']:.3f}, ECE={exp3['legacyHeuristicGate']['ece']:.3f})", "#64748b", "--", "s"),
        ("calibratedEvidenceGate", f"Calibrated Evidence Gate (AURC={exp3['calibratedEvidenceGate']['aurc']:.3f}, ECE={exp3['calibratedEvidenceGate']['ece']:.3f})", "#059669", "-", "D"),
    ]:
        at_c = exp3[key]["atCoverage"]
        ys = [at_c[f"cov_{c}"]["selectiveAccuracy"] * 100.0 for c in covs]
        ax.plot(covs, ys, label=label, color=color, linestyle=ls, marker=mk, linewidth=2.2, markersize=5.5)

    full_acc = exp3["calibratedEvidenceGate"]["fullCoverageAccuracy"] * 100.0
    ax.axhline(full_acc, color="#94a3b8", linestyle=":", linewidth=1.3, label=f"No Gate Full Coverage ({full_acc:.2f}%)")
    ax.set_xlabel("Accepted Query Coverage (%)")
    ax.set_ylabel("Selective Query Accuracy (%)")
    ax.set_title("(b) Selective Prediction & Evidence Gating")
    ax.set_xticks(covs)
    ax.set_ylim(79.5, 90.0)
    ax.legend(loc="lower left", frameon=True, framealpha=0.92, fontsize=8.2)

    fig.tight_layout()
    for ext in ("png", "pdf"):
        fig.savefig(out_dir / f"fig1_missingness_and_selective.{ext}", bbox_inches="tight")
    plt.close(fig)


def plot_3d_dualfov_ablation(report_3d: dict, out_dir: Path) -> None:
    s = report_3d["summary"]
    order = [
        ("v2_fit512_baseline", "v2 Fit-512\nBaseline"),
        ("v3_fov32_64_baseline", "v3 Fixed-FOV\n(32/64mm)"),
        ("dual_fov_avg_visual", "Dual-FOV\nAvg Visual"),
        ("scale_vis_box10_only", "SCALE-Vis\n(Box-10D)"),
        ("scale_vis_3d_dualfov_hu16", "SCALE-Vis-3D\n(DualFOV+HU16)"),
        ("scale_gate_3d_zero_attr", "SCALE-Gate-3D\n(Zero Attr)"),
        ("scale_gate_3d_full", "SCALE-Gate-3D\n(Full)"),
    ]
    labels = [lbl for _, lbl in order]
    p5 = [s[k]["p5"] * 100.0 for k, _ in order]
    mac = [s[k]["macroP5"] * 100.0 for k, _ in order]
    sc = [s[k]["sizeControlledP5"] * 100.0 for k, _ in order]

    x = np.arange(len(labels))
    w = 0.26
    fig, ax = plt.subplots(figsize=(11.0, 4.4), dpi=300)
    ax.bar(x - w, p5, width=w, label="Full-Gallery P@5", color="#2563eb")
    ax.bar(x, mac, width=w, label="Macro P@5", color="#059669")
    ax.bar(x + w, sc, width=w, label="Size-Controlled (±2mm) P@5", color="#dc2626")
    for xi, v in zip(x - w, p5):
        ax.text(xi, v + 0.4, f"{v:.1f}", ha="center", va="bottom", fontsize=7.5)
    ax.set_xticks(x)
    ax.set_xticklabels(labels, fontsize=8.5)
    ax.set_ylabel("Precision@5 (%)")
    ax.set_title(f"Real 3D CT Dual-FOV & 16-D HU/Pleura Physics Ablation (N={report_3d['nNodules']} Nodules, 5-Fold Patient-Disjoint CV)")
    ax.set_ylim(60, max(p5) + 6)
    ax.legend(loc="upper left", ncol=3, frameon=True)
    fig.tight_layout()
    for ext in ("png", "pdf"):
        fig.savefig(out_dir / f"fig2_real3d_dualfov_physics_ablation.{ext}", bbox_inches="tight")
    plt.close(fig)


def plot_luna_froc_ablation(report_luna: dict, out_dir: Path) -> None:
    ab = report_luna["ablation"]
    fps = [0.125, 0.25, 0.5, 1.0, 2.0, 4.0, 8.0]
    fps_keys = ["0.125", "0.25", "0.5", "1", "2", "4", "8"]

    fig, axes = plt.subplots(1, 2, figsize=(11.2, 4.3), dpi=300)
    ax = axes[0]
    styles = [
        ("raw_monai_3d", "Raw MONAI 3D RetinaNet", "#64748b", "--", "o"),
        ("+lung_5mm", "+ Lung Mask 5mm", "#2563eb", "-.", "s"),
        ("+size_3mm", "+ Min In-plane 3mm", "#0891b2", ":", "^"),
        ("+air_hu800", "+ Core HU >= -800", "#d97706", "--", "v"),
        ("+cnms_5mm_scheme", "+ 3D Adaptive NMS (Full Scheme)", "#dc2626", "-", "D"),
    ]
    for key, name, color, ls, mk in styles:
        if key not in ab:
            continue
        sat = ab[key]["sensitivityAt"]
        ys = [sat.get(str(fp), sat.get(fk, 0.0)) * 100.0 for fp, fk in zip(fps, fps_keys)]
        cpm = ab[key]["cpm"]
        ax.plot(fps, ys, label=f"{name} (CPM={cpm:.3f})", color=color, linestyle=ls, marker=mk,
                linewidth=2.2 if key == "+cnms_5mm_scheme" else 1.5, markersize=5)
    ax.set_xscale("log", base=2)
    ax.set_xticks(fps)
    ax.set_xticklabels(["1/8", "1/4", "1/2", "1", "2", "4", "8"])
    ax.set_xlabel("False Positives per Scan (log2 scale)")
    ax.set_ylabel("Sensitivity (%)")
    ax.set_title(f"(a) LUNA16 FROC Ablation ({report_luna['scanCount']} Scans, {report_luna['gtNodules']} GT Nodules)")
    ax.legend(loc="lower right", fontsize=8.0, frameon=True)

    # Panel B: Candidates/Scan Reduction vs CPM
    ax2 = axes[1]
    stage_names = [s[1].replace(" (Full Scheme)", "").replace("Raw MONAI 3D RetinaNet", "Raw") for s in styles if s[0] in ab]
    cands = [ab[s[0]]["candidatesPerScan"] for s in styles if s[0] in ab]
    cpms = [ab[s[0]]["cpm"] * 100.0 for s in styles if s[0] in ab]
    x = np.arange(len(stage_names))
    bars = ax2.bar(x, cands, color="#93c5fd", width=0.55, label="Candidates / Scan")
    ax2.set_ylabel("Mean Candidates per Scan", color="#1d4ed8")
    ax2.set_xticks(x)
    ax2.set_xticklabels(stage_names, rotation=18, ha="right", fontsize=8.2)
    ax2.set_title("(b) False-Positive Pruning vs Detection CPM")
    for b, v in zip(bars, cands):
        ax2.text(b.get_x() + b.get_width() / 2, v + 0.5, f"{v:.1f}", ha="center", va="bottom", fontsize=8)
    ax3 = ax2.twinx()
    ax3.spines["top"].set_visible(False)
    ax3.plot(x, cpms, color="#dc2626", marker="D", linewidth=2.2, label="CPM (%)")
    ax3.set_ylabel("FROC CPM (%)", color="#dc2626")
    ax3.set_ylim(max(0, min(cpms) - 8), min(100, max(cpms) + 4))

    fig.tight_layout()
    for ext in ("png", "pdf"):
        fig.savefig(out_dir / f"fig3_luna16_froc_ablation.{ext}", bbox_inches="tight")
    plt.close(fig)


def plot_foundation_and_ablations(report_fnd: dict, report_abl: dict, out_dir: Path) -> None:
    fig, axes = plt.subplots(1, 2, figsize=(11.6, 4.4), dpi=300)

    # Panel A: Backbone-Agnostic Foundation Comparison (Exp 7)
    ax = axes[0]
    s = report_fnd["summary"]
    items = [
        ("raddino_fov32_64", "RAD-DINO\nFOV", "#94a3b8"),
        ("raddino_fit512", "RAD-DINO\nFit512", "#64748b"),
        ("raddino_plus_scale_vis", "RAD-DINO\n+SCALE-Vis", "#0284c7"),
        ("medimageinsight_fit512", "MedImgIns\nFit512", "#475569"),
        ("mii_lowrank_adapter", "MedImgIns\n+Adapter", "#f59e0b"),
        ("mii_plus_scale_vis", "MedImgIns\n+SCALE-Vis", "#2563eb"),
        ("scale_gate_full", "SCALE-Gate\nFull", "#dc2626"),
    ]
    x = np.arange(len(items))
    vals = [s[k]["p5"] * 100.0 for k, _, _ in items]
    cols = [c for _, _, c in items]
    bars = ax.bar(x, vals, color=cols, width=0.62)
    for b, v in zip(bars, vals):
        ax.text(b.get_x() + b.get_width() / 2, v + 0.6, f"{v:.1f}%", ha="center", va="bottom", fontsize=7.8)
    ax.set_xticks(x)
    ax.set_xticklabels([lbl for _, lbl, _ in items], fontsize=7.8)
    ax.set_ylabel("Full-Gallery P@5 (%)")
    ax.set_title("(a) Foundation Backbones & Backbone-Agnostic Gain (N=514)")
    ax.set_ylim(58, 91)

    # Panel B: Module 3 Uncertainty Signal Ablation (Exp 8 Part D)
    ax2 = axes[1]
    gd = report_abl["partD_module3GateSignals"]
    g_items = [
        ("legacy_heuristic", "Legacy\nHeuristic", "#94a3b8"),
        ("ood_only", "OOD\nOnly", "#60a5fa"),
        ("rbo_only", "RBO\nOnly", "#38bdf8"),
        ("dispersion_only", "Neighbor\nDisp.", "#34d399"),
        ("margins_only", "Margins\nOnly", "#fbbf24"),
        ("full_6d_calibrated", "Full 6-D\nCalibrated", "#059669"),
    ]
    x2 = np.arange(len(g_items))
    aurcs = [gd[k]["aurc"] for k, _, _ in g_items]
    accs = [gd[k]["atCoverage"]["cov_70"]["selectiveAccuracy"] * 100.0 for k, _, _ in g_items]
    bars2 = ax2.bar(x2, aurcs, color=[c for _, _, c in g_items], width=0.58)
    for b, v in zip(bars2, aurcs):
        ax2.text(b.get_x() + b.get_width() / 2, v + 0.004, f"{v:.3f}", ha="center", va="bottom", fontsize=7.6)
    ax2.set_xticks(x2)
    ax2.set_xticklabels([lbl for _, lbl, _ in g_items], fontsize=8.0)
    ax2.set_ylabel("AURC (Lower is Better ↓)")
    ax2.set_title("(b) Evidence Gate Signal Ablation (N=1,130)")
    ax2.set_ylim(0.0, 0.30)
    ax3 = ax2.twinx()
    ax3.spines["top"].set_visible(False)
    ax3.plot(x2, accs, color="#dc2626", marker="D", linewidth=2.0, markersize=5, label="Acc@70% Cov")
    for xi, a in zip(x2, accs):
        ax3.text(xi, a + 0.55, f"{a:.1f}%", ha="center", va="bottom", fontsize=7.2, color="#b91c1c")
    ax3.set_ylabel("Selective Acc @ 70% Cov (%) ↑", color="#dc2626")
    ax3.set_ylim(64, 92.5)

    fig.tight_layout()
    for ext in ("png", "pdf"):
        fig.savefig(out_dir / f"fig4_foundation_and_ablations.{ext}", bbox_inches="tight")
    plt.close(fig)


def plot_external_lndb(report_ret: dict | None, report_froc: dict | None, out_dir: Path) -> None:
    if report_ret is None and report_froc is None:
        return
    fig, axes = plt.subplots(1, 2, figsize=(11.6, 4.4), dpi=300)

    # Panel A: European LNDb Retrieval + Zero-Shot Cross-Continental Transfer
    ax = axes[0]
    if report_ret is not None:
        s = report_ret["summary"]
        items = [
            ("v2_fit512_baseline", "Fit-512\nBase", "#64748b"),
            ("v3_fov32_64_baseline", "Fixed-FOV\n32/64mm", "#94a3b8"),
            ("static_masked_zscore", "Static\nMasked Z", "#f59e0b"),
            ("scale_vis_3d", "SCALE-Vis\n(0% Text)", "#0284c7"),
            ("scale_gate_3d_zero_attr", "SCALE-Gate\nZero-Attr", "#2563eb"),
            ("scale_gate_3d_full", "SCALE-Gate\nFull", "#dc2626"),
        ]
        avail = [(k, lbl, c) for k, lbl, c in items if k in s]
        x = np.arange(len(avail))
        p5 = [s[k]["p5"] * 100.0 for k, _, _ in avail]
        aucs = [s[k]["riskAUC"] * 100.0 for k, _, _ in avail]
        w = 0.36
        b1 = ax.bar(x - w / 2, p5, width=w, color=[c for _, _, c in avail], label="P@5 (%)")
        b2 = ax.bar(x + w / 2, aucs, width=w, color="#cbd5e1", edgecolor="#334155", linewidth=0.7, hatch="//", label="RiskAUC × 100")
        for b, v in zip(b1, p5):
            ax.text(b.get_x() + b.get_width() / 2, v + 0.5, f"{v:.1f}", ha="center", va="bottom", fontsize=7.2)
        for b, v in zip(b2, aucs):
            ax.text(b.get_x() + b.get_width() / 2, v + 0.5, f"{v:.1f}", ha="center", va="bottom", fontsize=7.2, color="#334155")
        ax.set_xticks(x)
        ax.set_xticklabels([lbl for _, lbl, _ in avail], fontsize=7.8)
        ax.set_ylabel("Score (%)")
        ax.set_title(f"(a) European LNDb Cohort (N={report_ret['nNodules']} Nodules, 5-Fold CV)")
        ax.set_ylim(50, max(max(p5), max(aucs)) + 7)
        ax.legend(loc="lower right", frameon=True, fontsize=8.0)

    # Panel B: European LNDb Independent Cross-Center Zero-Shot 3D Detection FROC
    ax2 = axes[1]
    if report_froc is not None:
        st = report_froc["stages"]
        fps = [0.125, 0.25, 0.5, 1.0, 2.0, 4.0, 8.0]
        fps_keys = ["0.125", "0.25", "0.5", "1", "2", "4", "8"]
        styles = [
            ("raw_monai_3d", "Raw MONAI 3D (Zero-Shot)", "#64748b", "--", "o"),
            ("+lung_5mm", "+ Lung Mask 5mm", "#2563eb", "-.", "s"),
            ("+size_3mm", "+ Min In-plane 3mm", "#0891b2", ":", "^"),
            ("+air_hu800", "+ Core HU >= -800", "#d97706", "--", "v"),
            ("+cnms_5mm_scheme", "+ 3D NMS (5-Rule Scheme)", "#dc2626", "-", "D"),
        ]
        for key, name, color, ls, mk in styles:
            if key not in st:
                continue
            sat = {str(k): v for k, v in st[key]["sensitivityAtFpPerScan"].items()}
            ys = [sat.get(str(fp), sat.get(fk, 0.0)) * 100.0 for fp, fk in zip(fps, fps_keys)]
            cpm = st[key]["cpm"]
            ax2.plot(fps, ys, label=f"{name} (CPM={cpm:.3f})", color=color, linestyle=ls, marker=mk,
                     linewidth=2.2 if key == "+cnms_5mm_scheme" else 1.5, markersize=4.8)
        ax2.set_xscale("log", base=2)
        ax2.set_xticks(fps)
        ax2.set_xticklabels(["1/8", "1/4", "1/2", "1", "2", "4", "8"])
        ax2.set_xlabel("False Positives per Scan (log2 scale)")
        ax2.set_ylabel("Sensitivity (%)")
        ax2.set_title(
            f"(b) European LNDb Zero-Shot 3D FROC ({report_froc['nScansEvaluated']} Scans, "
            f"{report_froc['nConsensusGTNodules']} GT)"
        )
        ax2.legend(loc="lower right", fontsize=7.6, frameon=True)

    fig.tight_layout()
    for ext in ("png", "pdf"):
        fig.savefig(out_dir / f"fig5_external_lndb_validation.{ext}", bbox_inches="tight")
    plt.close(fig)


def plot_external_luna25(report_l25: dict, out_dir: Path) -> None:
    fig, axes = plt.subplots(1, 2, figsize=(11.6, 4.4), dpi=300)
    ax = axes[0]
    s = report_l25["summary"]
    items = [
        ("v2_fit512_baseline", "Fit-512\nBase", "#64748b"),
        ("v3_fov32_64_baseline", "Fixed-FOV\n32/64mm", "#94a3b8"),
        ("static_masked_zscore", "Static\nMasked Z", "#f59e0b"),
        ("scale_vis_3d", "SCALE-Vis\n(0% Meta)", "#0284c7"),
        ("scale_gate_3d_zero_meta", "SCALE-Gate\nZero-Meta", "#2563eb"),
        ("scale_gate_3d_full", "SCALE-Gate\nFull", "#dc2626"),
    ]
    avail = [(k, lbl, c) for k, lbl, c in items if k in s]
    x = np.arange(len(avail))
    auc = [s[k]["cancerRiskAUC"] * 100.0 for k, _, _ in avail]
    mac = [s[k]["macroP5"] * 100.0 for k, _, _ in avail]
    w = 0.36
    b1 = ax.bar(x - w / 2, auc, width=w, color=[c for _, _, c in avail], label="Cancer Risk AUC × 100")
    b2 = ax.bar(x + w / 2, mac, width=w, color="#cbd5e1", edgecolor="#334155", linewidth=0.7, hatch="//", label="Macro P@5 (%)")
    for b, v in zip(b1, auc):
        ax.text(b.get_x() + b.get_width() / 2, v + 0.5, f"{v:.1f}", ha="center", va="bottom", fontsize=7.2)
    for b, v in zip(b2, mac):
        ax.text(b.get_x() + b.get_width() / 2, v + 0.5, f"{v:.1f}", ha="center", va="bottom", fontsize=7.2, color="#334155")
    ax.set_xticks(x)
    ax.set_xticklabels([lbl for _, lbl, _ in avail], fontsize=7.8)
    ax.set_ylabel("Score (%)")
    ax.set_title(f"(a) LUNA25 Real Cancer Outcomes (N={report_l25['nNodules']:,} Nodules, 5-Fold CV)")
    ax.set_ylim(max(40, min(min(auc), min(mac)) - 10), max(max(auc), max(mac)) + 7)
    ax.legend(loc="lower right", frameon=True, fontsize=8.0)

    ax2 = axes[1]
    sp = report_l25["selectivePrediction"]
    covs = [60, 70, 80, 90, 100]
    for key, label, color, ls, mk in [
        ("legacy", f"Legacy Heuristic (AURC={sp['legacy']['aurc']:.3f}, ECE={sp['legacy']['ece']:.3f})", "#64748b", "--", "s"),
        ("calibrated", f"Calibrated Gate (AURC={sp['calibrated']['aurc']:.3f}, ECE={sp['calibrated']['ece']:.3f})", "#059669", "-", "D"),
    ]:
        ys = [sp[key]["atCoverage"][f"cov_{c}"]["selectiveAccuracy"] * 100.0 for c in covs]
        ax2.plot(covs, ys, label=label, color=color, linestyle=ls, marker=mk, linewidth=2.2, markersize=5.5)
    ax2.set_xlabel("Accepted Query Coverage (%)")
    ax2.set_ylabel("Selective Query Accuracy (%)")
    ax2.set_title("(b) LUNA25 Selective Prediction & Evidence Gating")
    ax2.set_xticks(covs)
    ax2.legend(loc="lower left", frameon=True, fontsize=8.0)

    fig.tight_layout()
    for ext in ("png", "pdf"):
        fig.savefig(out_dir / f"fig6_external_luna25_cancer.{ext}", bbox_inches="tight")
    plt.close(fig)


def main() -> None:
    base = Path("/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts")
    out_dir = base / "jbhi-figures"
    out_dir.mkdir(parents=True, exist_ok=True)

    p1 = base / "jbhi-scale-gate-v1/jbhi_scale_gate_5fold_report.json"
    if p1.is_file():
        plot_missingness_and_selective(json.loads(p1.read_text(encoding="utf-8")), out_dir)
        print("Generated fig1_missingness_and_selective.{png,pdf}")

    p2 = base / "jbhi-3d-dualfov-physics-300/jbhi_3d_dualfov_physics_report.json"
    if p2.is_file():
        plot_3d_dualfov_ablation(json.loads(p2.read_text(encoding="utf-8")), out_dir)
        print("Generated fig2_real3d_dualfov_physics_ablation.{png,pdf}")

    p3_888 = base / "jbhi-luna-ablation-888/luna16_888_ablation_report.json"
    p3 = p3_888 if p3_888.is_file() else (base / "jbhi-luna-ablation-277/luna16_277_ablation_report.json")
    if p3.is_file():
        plot_luna_froc_ablation(json.loads(p3.read_text(encoding="utf-8")), out_dir)
        print(f"Generated fig3_luna16_froc_ablation.{{png,pdf}} from {p3.name}")

    p4 = base / "jbhi-foundation-baselines-v1/foundation_baselines_report.json"
    p5 = base / "jbhi-component-ablations-v1/component_ablations_report.json"
    if p4.is_file() and p5.is_file():
        plot_foundation_and_ablations(
            json.loads(p4.read_text(encoding="utf-8")),
            json.loads(p5.read_text(encoding="utf-8")),
            out_dir,
        )
        print("Generated fig4_foundation_and_ablations.{png,pdf}")

    p6 = base / "jbhi-external-lndb/lndb_5fold_report.json"
    p7 = base / "jbhi-lndb-detection-froc/lndb_zeroshot_froc_ablation_report.json"
    if p6.is_file() or p7.is_file():
        plot_external_lndb(
            json.loads(p6.read_text(encoding="utf-8")) if p6.is_file() else None,
            json.loads(p7.read_text(encoding="utf-8")) if p7.is_file() else None,
            out_dir,
        )
        print("Generated fig5_external_lndb_validation.{png,pdf}")

    p8 = base / "jbhi-external-luna25/luna25_5fold_report.json"
    if p8.is_file():
        plot_external_luna25(json.loads(p8.read_text(encoding="utf-8")), out_dir)
        print("Generated fig6_external_luna25_cancer.{png,pdf}")


if __name__ == "__main__":
    main()
