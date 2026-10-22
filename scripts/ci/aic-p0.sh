#!/usr/bin/env bash
# Provider-neutral AIC P0 runner.
#
# GitHub Actions and Gitee Go (or any Linux runner) consume the same commands so
# local and CI behavior cannot drift. Real secrets are never read or printed;
# only aggregate receipts, schemas and tracked source are inspected.
set -euo pipefail
cd "$(dirname "$0")/../.."

AIC_PYTHON=
for candidate in python3 python python3.13; do
  if command -v "$candidate" >/dev/null 2>&1 && "$candidate" -c 'import sys' >/dev/null 2>&1; then
    AIC_PYTHON="$candidate"
    break
  fi
done
if [ -z "$AIC_PYTHON" ]; then
  echo "usable Python runtime not found (python3/python was present but not executable)" >&2
  exit 2
fi

# Dedicated per-run temp dir shared by Node and inline Python. Git Bash maps the
# POSIX path for native tools but a native Windows Python needs the Windows form.
AIC_P0_TMP="$(mktemp -d)"
trap 'rm -rf "$AIC_P0_TMP"' EXIT
if command -v cygpath >/dev/null 2>&1; then
  AIC_P0_TMP_WIN="$(cygpath -m "$AIC_P0_TMP")"
else
  AIC_P0_TMP_WIN="$AIC_P0_TMP"
fi

echo "==> AIC static gate (schema/leakage/secret, technical CI may pass UNSCORABLE)"
node scripts/verify-aic-p0.mjs

echo "==> JSON schema contract validation"
node scripts/validate-aic-schemas.mjs

echo "==> Evaluator regression tests"
node --test scripts/tests/evaluate-aic-platform.test.mjs scripts/tests/aic-clinical-metrics.test.mjs scripts/tests/validate-aic-schemas.test.mjs

echo "==> AIC Python unit tests"
$AIC_PYTHON -m unittest discover -s scripts/tests -p 'test_*aic*.py' -v
$AIC_PYTHON -m unittest discover -s services/lesion-imaging/tests -p 'test_aic_p1_selfsup.py' -v
$AIC_PYTHON -m unittest discover -s services/lesion-imaging/tests -p 'test_aic_p1_robustness.py' -v
$AIC_PYTHON -m unittest discover -s services/lesion-imaging/tests -p 'test_aic_p1_controls.py' -v
$AIC_PYTHON -m unittest discover -s services/lesion-imaging/tests -p 'test_aic_p1_source_audit.py' -v
$AIC_PYTHON -m unittest discover -s services/lesion-imaging/tests -p 'test_aic_p1_crossfov.py' -v
$AIC_PYTHON -m unittest discover -s services/lesion-imaging/tests -p 'test_aic_p1_crossfov_evaluate.py' -v

echo "==> Real-run aggregate receipt, pairing and privacy"
$AIC_PYTHON scripts/verify_aic_p0_public.py

echo "==> P1 historical replay pairing, denominators and public privacy"
$AIC_PYTHON scripts/verify_aic_p1_public.py

echo "==> P2 resilience denominators, evidence boundaries and public privacy"
$AIC_PYTHON scripts/verify_aic_p2_public.py

echo "==> AIC source access and task compatibility readiness"
$AIC_PYTHON scripts/prepare_aic_readiness.py \
  --source-access-registry docs/evaluation/aic/source-access-registry.example.json \
  --task-inputs docs/evaluation/aic/task-compatibility-input.example.json \
  --output "$AIC_P0_TMP_WIN/readiness-report.json"

echo "==> Deterministic four-group technical gate ablation"
$AIC_PYTHON -m unittest scripts/tests/test_aic_gate_ablation.py -v

echo "==> Deterministic four-method gate ablation receipt"
$AIC_PYTHON scripts/run_gate_ablation.py \
  --output artifacts/aic-evaluation/gate-ablation-technical-report.json \
  --run-output artifacts/aic-evaluation/gate-ablation-run.json

echo "==> Reproducibility manifest is current"
node scripts/create-aic-checksums.mjs "$AIC_P0_TMP/aic-checksums.json"
$AIC_PYTHON - "$AIC_P0_TMP_WIN/aic-checksums.json" <<'PY'
import json
import sys
from pathlib import Path
current = json.loads(Path(sys.argv[1]).read_text())['files']
tracked = json.loads(Path('artifacts/aic-evaluation/checksums.json').read_text())['files']
if current != tracked:
    missing = sorted(set(current) ^ set(tracked))
    changed = sorted(k for k in set(current) & set(tracked) if current[k] != tracked[k])
    raise SystemExit(f'checksum manifest is stale; missing={missing}, changed={changed}')
print(f'validated {len(current)} checksums')
PY

echo "==> Clinical release gate (technical CI stays green; failure is surfaced, not passed)"
if node scripts/verify-aic-clinical-release.mjs > "$AIC_P0_TMP/clinical-release.json"; then
  echo "clinical release gate PASSED"
else
  echo "clinical release gate FAILED — clinical claims must remain UNSCORABLE"
  cat "$AIC_P0_TMP/clinical-release.json"
fi

echo "==> Tracked JSON contracts"
$AIC_PYTHON - <<'PY'
import json
from pathlib import Path
for path in [Path('docs/evaluation/aic/clinical-labels.schema.json'),
             Path('docs/evaluation/aic/clinical-metrics-input.schema.json'),
             Path('docs/evaluation/aic/platform-evaluation-pending.json'),
             Path('docs/evaluation/aic/source-access-registry.example.json'),
             Path('docs/evaluation/aic/task-compatibility-input.example.json'),
             Path('docs/evaluation/aic/case-manifest.json'),
             Path('artifacts/aic-evaluation/platform-report.json'),
             Path('artifacts/aic-evaluation/readiness-report.json'),
             Path('artifacts/aic-evaluation/checksums.json')]:
    json.loads(path.read_text(encoding='utf-8'))
    print(f'validated {path}')
PY
