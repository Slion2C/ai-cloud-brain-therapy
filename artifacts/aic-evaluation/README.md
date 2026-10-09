# AIC evaluation artifacts

This directory contains only de-identified aggregate evaluation outputs, frozen manifests, label audit summaries and version hashes.

- platform-report.json is produced by scripts/evaluate-aic-platform.mjs.
- Reports carry artifact.containsRawPatientData=false and fixed denominator metadata.
- Do not add patient prose, original images/DICOM, full prompts/responses, access tokens, or deployment .env files.
- Missing, pending, disputed, invalid or overlapping labels remain UNSCORABLE.
- Clinical metrics use only the frozen test split. Reports separate the eligible cohort denominator from the metric-specific statistic denominator.
- Gate ablations require the paired methods none, source_validity, source_version and claim_level on identical subjectId+caseId pairs; differences use patient-cluster bootstrap and an interval crossing zero is reported as 未证明提升.
- A report is not evidence of clinical use or diagnostic performance until the manifest, labels, licenses and patient-level split audit are complete.

Example:

    node scripts/evaluate-aic-platform.mjs --input <deidentified-run.json> --output artifacts/aic-evaluation/platform-report.json
    python services/lesion-imaging/scripts/validate_review_labels.py --input <labels.json> --output <label-audit.json>

