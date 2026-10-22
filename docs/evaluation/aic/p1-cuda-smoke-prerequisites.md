# P1.2 corrected smoke prerequisites

The later `aic-p1-20261018-cuda-smoke-v5` passed the encoding-only acceptance.
See the [accepted run audit](p1-cuda-smoke-audit.md). The original strict profile
below remains available; encoding-only research may use loopback 18199 and a
verified read-only research index, without activating a production index.

The parent remains `aic-p1-20261017-v3`. Preserve the first child's single-slice
inputs, original attempts and corrective audit. Use a new child and the current
tools; a tool change invalidates an already frozen child.

| Condition | Required evidence |
|---|---|
| Frozen data | Parent binding and identical cohort/gallery/pool hashes |
| Complete inputs | Two distinct query patients, all frozen slices in source order (3 and 2), tight/context PNG SHA-256 pairs |
| Input migration | Private copy-only receipt, input hashes and canonical source records |
| Adapter | `aic-p1-gpu-adapter-v2`, exact model/preprocessing/executable hashes, runtime environment token |
| Connection | Authenticated gateway and tunnel health, strict known-host policy, exact configured endpoint |
| Fresh probe | `aic-p1-gpu-probe-v2`, child binding and adapter hash, age at dispatch at most 15 minutes |
| Inference route | Dispatcher in the gateway network namespace, encoder endpoint on loopback port 18097 or isolated research port 18199 |
| CUDA proof | Service supplies device, execution mode, logical encode count and exact versions; adapter never invents device |
| Production comparison | Before/after deployment and remote weights; encoding-only scope binds and rehashes the frozen research index, and does not assert production retrieval coverage |

Preparation copies only already authorized frozen sources. It does not infer:

```bash
python scripts/run_aic_p1.py prepare-smoke-inputs \
  --root PRIVATE/run --source-manifest PRIVATE/candidate-manifest.json \
  --source-root PRIVATE/source-root --case-id QUERY_A --case-id QUERY_B \
  --output PRIVATE/new-inputs
```

The output includes `input-binding.json`, a v2 `adapter.json`, the hashed adapter
executable and an immutable migration receipt. Do not add credentials.
`validate-adapter` alone returns `INPUTS_VERIFIED_RUNTIME_PENDING`; legacy v1
handoffs return `LEGACY_HANDOFF_RUNTIME_UNVERIFIED`. Neither permits dispatch.

On the deployment VM, back up a new research root before copying tools or inputs.
The backup hashes credential configuration without copying private keys or env
secrets into the experiment. Mounted model/index files are hashed in place.

```bash
python scripts/aic_p1_remote.py probe --root PRIVATE/research-root \
  --run-root PRIVATE/run --adapter PRIVATE/new-inputs/adapter.json
```

This probe uses existing containers and the existing strict SSH identity. It
reads health, running GPU-process settings, the model manifest and active assets.
It starts no service and dispatches no inference. Disabled encoding, unavailable
authentication, an unknown index location or incomplete hashes remain blockers.

Run both preflight and smoke in the gateway network namespace, using the exact
same private files and token injected only at runtime:

```bash
python scripts/run_aic_p1.py validate-adapter --root PRIVATE/run \
  --adapter PRIVATE/new-inputs/adapter.json --gpu-probe PRIVATE/gpu-probe.json
python scripts/run_aic_p1.py infer-smoke --root PRIVATE/run \
  --adapter PRIVATE/new-inputs/adapter.json --gpu-probe PRIVATE/gpu-probe.json
```

Do not enable encoding or restart a production service to satisfy these checks.
The current legacy service's responses lack CUDA attestation; an isolated
research runtime with service-generated evidence is required. The bounded
runtime is now implemented in `scripts/aic_p1_research_gpu.py`, orchestrated by
`scripts/aic_p1_research_smoke.py`. It is temporary and accepts only the two
frozen ROI image sets. The existing SSH identity permits GPU ports 8097/8098;
the isolated encoder temporarily uses the otherwise closed 8098 port, without
starting the image library or changing the original 8097 process.

For an authorized research rerun, prepare a new child and inputs with
`prepare-smoke-inputs --endpoint http://127.0.0.1:18199/gpu/encode`, then run
`python scripts/aic_p1_research_smoke.py --root PRIVATE/research-root` on Azure.
The orchestrator performs fresh `probe --research`, bounded dispatch,
`verify-production --research` and process cleanup. Its GPU counterpart must
already contain the same frozen tools, child metadata and verified input set.

After an authorized rerun, `verify-production` must receive the same `--run-root`
and `--adapter`, so it can compare a fresh remote GPU asset snapshot too. A
deployment-only comparison cannot prove remote models or indices unchanged.

No clinical metrics are produced. Fixed-pool human review, independent patients,
training membership evidence and full-gallery references remain separate gaps.

## Preparation result on 2026-10-18

Private child `aic-p1-20261018-cuda-smoke-v2` has binding
`e841a571a4c1b839f94d3150d9b4af0fb8f2892cc4bc4907d5c1a0c04ee971c1`.
It preserves the parent's cohort/gallery/pool. Complete 3/2-slice inputs (10
PNG files), migration receipts and the v2 adapter are present privately on both
hosts. Input validation returns `INPUTS_VERIFIED_RUNTIME_PENDING`.

Fresh probes verified strict SSH, authenticated gateway and GPU health (HTTP
200), and the encoder revision and manifest weights. No model request was sent.
The running GPU service disables encoding and lacks the CUDA evidence contract.
There is no configured active index in the collected snapshot. Two discovered
research index files are candidates only; they were not promoted to active.

The before/after comparison verified six configuration files and 46 GPU asset
hashes. Full production acceptance remains
`BLOCKED_INCOMPLETE_ASSET_COVERAGE`, because active-index coverage is incomplete.
Production settings, services, models and indices were not changed.

A first generated input directory contained a trailing carriage return from
terminal transport. It remains private; canonical inputs were regenerated and
independently validated. Historical `v1` artifacts remain unchanged.

Private archive SHA-256 values:

- Azure: `5e01d7cb6e96287f4ea4a6f4c7da6129e80afe8ecf0f0166bcd4aee44d49a8af`
- AutoDL: `2077b3342218cfbd3f9a82ffc981b040339b31348c3483b2bf8c8e421bf5b36a`

Both archives use mode `0600`. The GPU archive includes a per-file checksum
manifest. No ROI, vector, token or model response was copied to a public package.
