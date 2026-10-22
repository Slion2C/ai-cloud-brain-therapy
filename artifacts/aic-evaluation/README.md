# AIC evaluation artifacts

This directory contains only de-identified aggregate evaluation outputs, frozen manifests, label audit summaries and version hashes.

- platform-report.json is produced by scripts/evaluate-aic-platform.mjs.
- The 22 additional clinical metrics cover ordinal ESI error, undertriage, red flags, emergency advice, critical labs and unsafe prescriptions. Definitions and readiness requirements are in [clinical-metrics.md](../../docs/evaluation/aic/clinical-metrics.md).
- Reproduce the current blocked report from `docs/evaluation/aic/platform-evaluation-pending.json`; this empty input contains no invented cases or predictions. Synthetic regression fixtures test calculations only.
- Reports carry artifact.containsRawPatientData=false and fixed denominator metadata.
- Do not add patient prose, original images/DICOM, full prompts/responses, access tokens, or deployment .env files.
- Missing, pending, disputed, invalid or overlapping labels remain UNSCORABLE.
- Clinical metrics use only the frozen test split. Reports separate the eligible cohort denominator from the metric-specific statistic denominator.
- Missing predictions preserve the test cohort; incomplete expected labels leave subgroup denominators unknown. Reports retain field counts and failed predictions, and confidence intervals disclose valid/undefined patient-bootstrap draws.
- Gate ablations require the paired methods none, source_validity, source_version and claim_level on identical subjectId+caseId pairs; differences use patient-cluster bootstrap and an interval crossing zero is reported as 未证明提升.
- A report is not evidence of clinical use or diagnostic performance until the manifest, labels, licenses and patient-level split audit are complete.
- The private LIDC-derived YOLO slice package is tracked only through its aggregate audit. It may support account-owner-only slice-level engineering metrics (`internalTechnicalMetricsEligible=true`); it remains `clinicalScorable=false` because the split has patient overlap and lacks this project's blinded review and training-membership proof.

Public-data preparation and AI role simulation are tracked separately from the clinical release report:

- [p0-20261017](p0-20261017/README.md): 40 real candidates, paired gate execution, isolated production-policy replay and pending professional review handoff. Clinical metrics remain `UNSCORABLE`; private cases and model outputs stay on the VM.
- [p1-20261017](p1-20261017/README.md): immutable historical baseline, with 700 replayed and 3,300 blocked records. Its original GPU limitation is historical; later evidence does not rewrite this run.
- [p1-original100-20261018](p1-original100-20261018/report.json): 100 verified query vectors, 98 new CUDA ROI requests and two accepted cache reuses; 800 of 4,000 method records replayed and 3,200 blocked, including 200 intentionally invalid circular controls. All 5,000 fixed-pool pairs have previews and separate A/B handoff directories. Human review, independent patients and full-gallery references remain pending. See [reproduction and handoff](../../docs/evaluation/aic/p1-original100-replay.md).
- [p2-20261017](p2-20261017/report.json): production-policy synthetic contract probes, complete parent-ranking verification, perturbation checks and evidence handoff. Synthetic engineering tests do not establish clinical safety. Reproduction and review recovery steps are in [P2 delivery](../../docs/evaluation/aic/p2-delivery.md).
- `public-evidence-freeze-report.json`: source observation counts and the 400-subject frozen split audit. Missing observations stay in the denominator.
- `training-overlap-report.json`: published MONAI fold intersections, with archive/member checksums. Known overlap excludes an independent model-performance claim. This is a distinct audit from the queue-level `trainingOverlap=UNKNOWN` embedded in `public-evidence-freeze-report.json` (fail-closed when no model inventory/cohort is supplied); the two are not contradictory.
- `ai-simulated-review-report.json`: actual model-call metadata and AI label counts, always `AI_SIMULATED`, `humanReviewed=false`, `clinicalMetricsEligible=false`. The committed report is a cache replay: `thisRunRequestCount`/`thisRunTokens` are 0, while `cumulativeRequestCount`/`totalTokens` are historical totals; the 340 items are not new requests, and imaging `0` labels are preserved failure cases (low-resolution ROIs), not retuned.
- `ai-relevance-labels.json`: the official AI relevance labels for the frozen 2026-10-10 test×gallery cohort, 300 pairs. One failed request has no invented label. These labels do not update `docs/evaluation/aic/imaging-relevance-labels.json` and cannot be scored as clinical retrieval.
- `project-lesion-ai-relevance-labels.json`: the official AI relevance labels for the project lesion-to-lesion queue, also 300 pairs and a separate cohort. One failed request has no invented label. Thirty repeat annotations stay `PENDING` until 2026-10-22.
- `ai-text-task-labels.json`: 18 additional lab subjects and 18 additional prescription subjects from the frozen test split. Prior triage, lab and prescription labels are unchanged. No critical-lab or medication-safety category was created. Triage could not be expanded because the frozen test split has only 20 subjects.
- `dataset-staging/lndb-staging.json`: LNDb package was not present, so it is not in the freeze queue.
- `gate-ablation-technical-report.json` and `gate-ablation-run.json`: deterministic technical execution of `none`, `source_validity`, `source_version` and `claim_level` over the same synthetic evidence-state pairs. These files are technical-only receipts; clinical false-release/block rates, sensitivity and accuracy remain `UNSCORABLE`.
- `readiness-report.json`: aggregate source authorization and task-semantic readiness. The checked-in example is intentionally `PREPARATION_BLOCKED` while PhysioNet access and project labels remain pending; it never reads source records.
- [Freeze protocol and reproduction commands](../../docs/evaluation/aic/public-evidence-freeze.md): scope, patient split fingerprints, source limitations and private VM storage.

These aggregate files contain no patient prose, source identifiers, images, complete model responses or credentials. A successful software check or agreement between two AI roles is not a human clinical annotation audit.

Example:

    node scripts/evaluate-aic-platform.mjs --input <deidentified-run.json> --output artifacts/aic-evaluation/platform-report.json
    python services/lesion-imaging/scripts/validate_review_labels.py --input <labels.json> --output <label-audit.json>
    python scripts/run_gate_ablation.py

