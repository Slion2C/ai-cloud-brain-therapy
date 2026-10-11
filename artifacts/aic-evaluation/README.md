# AIC evaluation artifacts

This directory contains only de-identified aggregate evaluation outputs, frozen manifests, label audit summaries and version hashes.

- platform-report.json is produced by scripts/evaluate-aic-platform.mjs.
- Reports carry artifact.containsRawPatientData=false and fixed denominator metadata.
- Do not add patient prose, original images/DICOM, full prompts/responses, access tokens, or deployment .env files.
- Missing, pending, disputed, invalid or overlapping labels remain UNSCORABLE.
- Clinical metrics use only the frozen test split. Reports separate the eligible cohort denominator from the metric-specific statistic denominator.
- Gate ablations require the paired methods none, source_validity, source_version and claim_level on identical subjectId+caseId pairs; differences use patient-cluster bootstrap and an interval crossing zero is reported as 未证明提升.
- A report is not evidence of clinical use or diagnostic performance until the manifest, labels, licenses and patient-level split audit are complete.

Public-data preparation and AI role simulation are tracked separately from the clinical release report:

- `public-evidence-freeze-report.json`: source observation counts and the 400-subject frozen split audit. Missing observations stay in the denominator.
- `training-overlap-report.json`: published MONAI fold intersections, with archive/member checksums. Known overlap excludes an independent model-performance claim. This is a distinct audit from the queue-level `trainingOverlap=UNKNOWN` embedded in `public-evidence-freeze-report.json` (fail-closed when no model inventory/cohort is supplied); the two are not contradictory.
- `ai-simulated-review-report.json`: actual model-call metadata and AI label counts, always `AI_SIMULATED`, `humanReviewed=false`, `clinicalMetricsEligible=false`. The committed report is a cache replay: `thisRunRequestCount`/`thisRunTokens` are 0, while `cumulativeRequestCount`/`totalTokens` are historical totals; the 340 items are not new requests, and imaging `0` labels are preserved failure cases (low-resolution ROIs), not retuned.
- `gate-ablation-technical-report.json` and `gate-ablation-run.json`: deterministic technical execution of `none`, `source_validity`, `source_version` and `claim_level` over the same synthetic evidence-state pairs. These files are technical-only receipts; clinical false-release/block rates, sensitivity and accuracy remain `UNSCORABLE`.
- [Freeze protocol and reproduction commands](../../docs/evaluation/aic/public-evidence-freeze.md): scope, patient split fingerprints, source limitations and private VM storage.

These aggregate files contain no patient prose, source identifiers, images, complete model responses or credentials. A successful software check or agreement between two AI roles is not a human clinical annotation audit.

Example:

    node scripts/evaluate-aic-platform.mjs --input <deidentified-run.json> --output artifacts/aic-evaluation/platform-report.json
    python services/lesion-imaging/scripts/validate_review_labels.py --input <labels.json> --output <label-audit.json>
    python scripts/run_gate_ablation.py

