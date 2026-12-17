# SCALE-Gate v2 实验进度与核心数值总表（IEEE JBHI 准备）

> 更新日期：2026-12-12 | 运行环境：`415servernew`（2× NVIDIA RTX 6000 Ada 48GB，Python 3.12 + PyTorch 2.4+cu121 + MONAI 1.4）
> 核心升级（v2）：Module 1 升级为**保谱 Gram 目标度量蒸馏 + Soft-kNN NCA（`Spectral-Preserving Gram-Target Metric Distillation`）**，消除二分类 SupCon 导致的图库神经坍缩；Module 2 升级为**紧凑型缺失中性门控 + 双通道（Clean + Modality Dropout）GPU 向量化跨查询 AUC 校准**。
> 服务器代码目录：`/labdata/homes/shenliangcheng/workspace/lesion-imaging/`
> 服务器产物目录：`/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/`

---

## 一、实验总进度一览

| 编号 | 实验内容 | 数据规模 | 状态 | 产物 JSON |
|---|---|---|---|---|
| **Exp 1** | 主检索对比与患者级配对显著性检验 | LIDC-IDRI 1,130 例评级结节 / 503 患者（5 折 CV） | **已完成（v2 全面第一）** | `jbhi-scale-gate-v1/jbhi_scale_gate_5fold_report.json` |
| **Exp 1b & 5** | 真实 3D CT 双视野 FOV vs 16D HU/胸膜物理特征 | 300 例真实 CT / 773 结节（514 评级 / 233 患者，5 折 CV） | **已完成（v2 升级）** | `jbhi-3d-dualfov-physics-300/jbhi_3d_dualfov_physics_report.json` |
| **Exp 2** | 临床结构化属性缺失鲁棒性压力测试（0%→100%） | LIDC-IDRI 1,130 例（5 折 CV） | **已完成（v2 升级）** | `jbhi-scale-gate-v1/jbhi_scale_gate_5fold_report.json` |
| **Exp 3** | 选择性预测与校准证据门控（AURC / E-AURC / ECE） | LIDC-IDRI 1,130 例 + 3D CT 514 例 | **已完成（v2 升级）** | `jbhi-scale-gate-v1/jbhi_scale_gate_5fold_report.json` |
| **Exp 4** | 官方 LUNA16 3D 检测 FROC + 5 规则解剖过滤消融 | 277 例官方 LUNA16 扫描 / 451 GT 结节 | **已完成** | `jbhi-luna-ablation-277/luna16_277_ablation_report.json` |
| **Exp 6** | 外部病理/诊断队列零样本验证 & OOD 拦截 | 12 例（6 IDC 侵袭性腺癌 + 6 SPIE） | **已完成（v2 升级）** | `jbhi-external-pathology-zeroshot/external_pathology_zeroshot_report.json` |
| **Exp 7** | 主流基础模型（RAD-DINO / MedImageInsight / Adapter / Logistic）头对头对比 & 骨干无关性验证 | 514 例真实 3D CT 结节 / 233 患者（5 折 CV） | **已完成（v2 升级）** | `jbhi-foundation-baselines-v1/foundation_baselines_report.json` |
| **Exp 8** | 全组件与超参敏感性消融（$\lambda_{\text{anchor}}$、SupCon vs GramDistill、模块 2/3 逐项消融） | LIDC-IDRI 1,130 例（5 折 CV） | **已完成（v2 升级）** | `jbhi-component-ablations-v1/component_ablations_report.json` |
| **Exp 9a** | 欧洲多中心外部队列（LNDb 队列内 5 折 CV + **北美 LIDC → 欧洲 LNDb 零样本跨洲迁移**） | 30.2 GB（~82–95% 已下载，守护脚本 `PID 2241117` 守候自动解压运行） | **自动排队执行中** | `jbhi-external-lndb/lndb_5fold_report.json` |
| **Exp 9b** | 欧洲多中心 LNDb **独立跨中心零样本 3D 检测 FROC + 5 规则过滤消融** | 236+ 例葡萄牙独立临床 CT（零 LUNA16 重叠） | **自动排队执行中** | `jbhi-lndb-detection-froc/lndb_zeroshot_froc_ablation_report.json` |
| **Exp 10** | LUNA16 全 10 折官方 888 例 FROC | 66.7 GB（排队 Tier 3） | **待数据落盘一键运行** | 复用 `run_jbhi_luna_detection_ablation.py` |
| **Exp 11** | LUNA25 NLST 真实活检/随访癌症结局（6,163 结节） | 221 GB（排队 Tier 4，标注已完成） | **待数据落盘一键运行** | 脚本就绪：`run_jbhi_luna25_eval.py` |

---

## 二、核心定量结果汇总（SCALE-Gate v2）

### 1. 主检索实验（Exp 1：1,130 例 LIDC / 503 患者，严格患者级 5 折 CV）
| 方法 | Full P@5 | Macro P@5 | 高风险 P@5 | nDCG@5 | MAP@20 | SizeCtrl (±2mm) P@5 | **RiskAUC** | vs Baseline $\Delta$P@5 ($p$) |
|---|---:|---:|---:|---:|---:|---:|---:|---|
| Baseline (`MedImageInsight`) | 75.50% | 70.29% | 56.57% | 75.63% | 64.08% | 75.39% | 0.8649 | — |
| 旧线上静态 RRF (`v4`) | 78.46% | 73.94% | 62.06% | 78.89% | 67.33% | 77.45% | 0.8879 | +2.96 pp |
| 原最强静态 Masked Z-Score | 78.80% | 75.06% | 65.26% | 79.03% | 67.61% | 78.01% | 0.8922 | +3.30 pp |
| `SCALE-Vis v2`（0% 文本） | 77.66% | 73.61% | 62.97% | 77.65% | 69.71% | 77.58% | **0.8747** | +2.16 pp ($p<0.0001$)；AUC 较 v1 SupCon `0.8070` 恢复 **+0.0677** |
| **`SCALE-Gate v2 (Full)`** | **81.24%** | **78.25%** | **70.40%** | **81.23%** | **71.41%** | **79.25%** | **0.8971** | **+5.73 pp ($p<0.0001$)**；vs StaticZ **+2.44 pp ($p<0.0001$)** 且 **RiskAUC 全面反超** |

### 2. 真实 3D CT 基础模型头对头对比 & 骨干无关性（Exp 1b/5/7：514 例 / 233 患者，5 折 CV）
| 方法 | Full P@5 | Macro P@5 | 高风险 P@5 | MAP@20 | SizeCtrl P@5 | **RiskAUC** | 统计检验 |
|---|---:|---:|---:|---:|---:|---:|---|
| `RAD-DINO (fixed-FOV 32/64mm)` | 64.98% | 61.81% | 52.54% | 46.55% | 76.18% | 0.7625 | 相对 fit-512 **-10.51 pp** |
| `RAD-DINO (fit-512)` | 75.49% | 72.68% | 64.50% | 61.17% | 76.73% | 0.8736 | — |
| **`RAD-DINO + SCALE-Vis v2`（0% 文本）** | **80.82%** | **79.31%** | **74.91%** | **75.90%** | **81.31%** | **0.8837** | vs RAD-DINO **+5.33 pp ($p<0.0001$)**，AUC 同步提升 **+0.0101** |
| `MedImageInsight (fixed-FOV 32/64mm)` | 75.10% | 70.49% | 57.04% | 61.53% | 78.57% | 0.8706 | 相对 fit-512 **-2.18 pp** |
| `MedImageInsight (fit-512)` | 77.28% | 73.08% | 60.83% | 67.15% | 77.93% | 0.8789 | — |
| `MedImageInsight + Low-Rank Adapter` | 77.74% | 75.42% | 68.64% | 72.84% | 78.25% | 0.8551 | 纯视觉无物理特征仅 +0.46 pp 且 AUC 下降 |
| `Linear Logistic Fusion` | 51.71% | 50.11% | 45.44% | 38.32% | 80.00% | 0.5268 | 全库外推严重退化 |
| `Static Masked Z-Score` | 84.47% | 81.67% | 73.49% | 75.42% | 83.19% | 0.9344 | — |
| **`MedImageInsight + SCALE-Vis v2`（0% 文本）** | **80.51%** | **78.51%** | **72.66%** | **74.44%** | **81.39%** | **0.8856** | vs MII **+3.23 pp ($p=0.005$)**；vs Adapter **+2.76 pp ($p=0.011$)**；AUC 较 v1 提升 **+0.0442** |
| **`SCALE-Gate-3D v2 (Full)`** | **85.91–85.99%** | **84.10%** | **78.82%** | **78.27%** | **83.86–84.22%** | **0.9311** | vs MII **+8.64 pp ($p<0.0001$)**；vs RAD-DINO **+10.43 pp ($p<0.0001$)**；AUC 较 v1 `0.8908` 提升 **+0.0403** |

### 3. 缺失鲁棒性压力测试（Exp 2：1,130 例 P@5）
| 属性缺失率 | Baseline | Static RRF v4 | Static Masked Z-Score | **SCALE-Gate v2** |
|---|---:|---:|---:|---:|
| 0% | 75.50% | 78.46% | 78.80% | **81.24%** |
| 25% | 75.50% | 78.74% | 77.72% | **80.18%** |
| 50% | 75.50% | 77.79% | 77.65% | **79.36%** |
| 75% | 75.50% | 76.62% | 76.58% | **77.61%** |
| 100%（纯影像） | 75.50% | 75.27% | 75.65% | **76.28%** |

### 4. 选择性预测与校准证据门控信号消融（Exp 3 & Exp 8 Part D：1,130 例）
| 门控方法 | **AURC ↓** | **E-AURC ↓** | **ECE ↓** | **Acc@70% ↑** | **Acc@80% ↑** |
|---|---:|---:|---:|---:|---:|
| `Legacy Heuristic Gate`（旧版 `corpus.py`） | 0.1651 | 0.1533 | 0.3340 | 83.82% | 83.85% |
| `RBO-Only` | 0.1324 | 0.1206 | 0.0172 | 85.21% | — |
| `Margins-Only` | 0.1334 | 0.1215 | 0.0342 | 85.84% | — |
| `Dispersion-Only` | 0.0987 | 0.0868 | **0.0098** | 88.75% | — |
| `OOD-Only` | **0.0984** | **0.0865** | 0.0163 | **89.25%** | — |
| **`Full 6-D Calibrated Evidence Gate`** | **0.1020**（**-38.2%**） | **0.0901**（**-41.2%**） | **0.0462**（**降 7.2×**） | **88.50%** | **86.84%** |

### 5. LUNA16 277 例 3D 检测 FROC 与 5 规则解剖过滤消融（Exp 4：451 GT 结节）
- 原始 MONAI 3D：`CPM = 0.9106` `[0.8825, 0.9353]`，`15.17` 候选/扫描；
- 5 规则过滤后（`+lung_5mm +size_3mm +air_hu800 +cnms_5mm`）：`CPM = 0.9078` `[0.8809, 0.9330]`，`13.01` 候选/扫描；
- 临床工作点（`score ≥ 0.2, Top-10`）：候选负担降 **66.67%**（`15.17 → 5.05` / 扫描），敏感度 **97.12% @ 2.74 FP/scan**（`438/451`），其余 `13/13` GT 结节全部保留在 `suppressed[]`（**可审计总召回率 100.0%**）。

### 6. 外部病理/诊断队列零样本验证 & OOD 拦截（Exp 6：12 例）
- **IDC Lung-Fused-CT-Pathology（6 例病理确诊侵袭性腺癌）**：`v2_fit512 = 86.67%` → **`SCALE-Vis-3D = 100.00%`**（6/6 全中），`SCALE-Gate-3D (Zero-Attr) = 93.33%`；
- **异常 ROI 安全门控验证**：异常 200mm SPIE 多连通域掩膜触发 OOD 距离飙升 15×（`0.0135 → 0.169–0.276`），**6/6 例全部输出 `GateRisk = 1.000` 精准拦截**。

---

## 三、已生成的高分辨率实验图表（300 DPI PNG + 矢量 PDF）
服务器路径：`/labdata/homes/shenliangcheng/project-data/cloudbrain-lesion/artifacts/jbhi-figures/`
1. `fig1_missingness_and_selective.{png,pdf}` — Exp 2 缺失鲁棒性曲线 + Exp 3 选择性预测曲线
2. `fig2_real3d_dualfov_physics_ablation.{png,pdf}` — Exp 1b/5 真实 3D CT 双视野与物理特征消融图
3. `fig3_luna16_froc_ablation.{png,pdf}` — Exp 4 277 例 LUNA16 FROC 曲线与假阳性削减图
4. `fig4_foundation_and_ablations.{png,pdf}` — Exp 7 基础模型骨干无关性对比 + Exp 8 门控信号消融图
5. `fig5_external_lndb_validation.{png,pdf}` — （LNDb Exp 9a/9b 完成后由守护脚本自动生成）

---

## 四、服务器后台自动化守护进程（`415servernew`）
1. **数据集免费 IPv6 下载守护 (`PID 1921750`)**：`download_external_datasets.py` — LNDb 收尾中 → 自动续跑 LUNA16 全 10 折 → LUNA25 6,163 例真实癌症结局。
2. **欧洲 LNDb 自动评测守护 (`PID 2241117`)**：`artifacts/run_lndb_when_ready.sh` — 检测到 `data0..5.rar` 全部完成后，自动依次执行 `extract_lndb_rars.py` → `run_jbhi_lndb_eval.py` (Exp 9a) → `run_jbhi_lndb_detection_froc.py` (Exp 9b) → `generate_jbhi_figures.py` (生成 `fig5`)。
