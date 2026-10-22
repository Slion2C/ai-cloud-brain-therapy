# AIC P1: historical imaging retrieval reevaluation

This release replays verified existing candidates. It does not train, select models,
change the production encoder/index, or establish clinical performance. All runs are
historical exploratory evidence with `clinicalStatus=UNSCORABLE`.

## Entry Point

Run `python scripts/run_aic_p1.py --help`. Use an isolated Python environment with
`services/lesion-imaging/requirements.txt`. No business service or database is started.

### P1.1 fixed-pool completion

Create a new private child run without modifying `aic-p1-20261017-v3`:

```text
python scripts/run_aic_p1.py asset-audit --parent-root P1_V3 --root P1_V4 \
  --run-id aic-p1-20261017-v4 --assets PRIVATE_ASSETS --manifest PRIVATE_ASSETS/asset-manifest.json
```

The command verifies the manifest, numeric assets, model/preprocessing revisions,
row mappings and source hashes, then copies only verified assets under
`P1_V4/assets/verified`. Missing original100 vectors, structured v4 channels,
FOV/fusion features and separate CT-DINO protocols remain explicit blockers.
An advanced fixed-pool method is replayed only when its manifest entry includes a
hash-verified `aic-p1-ranking-export-v1` with all 100 query rankings and the exact
frozen Top-50 candidate sets; vector files without a usable export stay blocked.

Export the 5,000 fixed-pool pair tasks and use the existing offline reviewer registry:

```text
python scripts/run_aic_p1.py review-export --root P1_V4 --preview-manifest PRIVATE_ASSETS/p1-preview-manifest.json
python scripts/run_aic_p1.py review-import --root P1_V4 --submission SUBMISSION.json --registry REVIEWERS.json
python scripts/run_aic_p1.py review-status --root P1_V4
python scripts/run_aic_p1.py review-repeat --root P1_V4 --role A
python scripts/run_aic_p1.py verify-handoff --root P1_V4
# standalone private handoff check
python scripts/verify_aic_p1_review.py --root P1_V4
```

The A/B packs hide method names, ranks and scores. Disagreements produce an
immutable C arbitration pack. Metrics remain null until all pairs are resolved;
then fixed-pool Recall/nDCG/MRR/MAP are reported as technical-only results.
Full-gallery metrics still require all 176,400 references.

1. `inventory --assets PRIVATE_ASSETS --output PRIVATE/inventory.json` hashes research
   indices, numeric caches, weights and historical reports; validates numeric shape and
   finite values; records unresolved row mappings, revisions and licenses.
2. `freeze --root PRIVATE/run --run-id RUN --directory ORIGINAL_RANKING_DIRECTORY
   --manifest ORIGINAL_MANIFEST --historical-freeze ORIGINAL_FREEZE --p0-root P0/run
   --inventory PRIVATE/inventory.json --code-version GIT_SHA` validates original
   freeze hashes, 100 queries/50 development/50 test, patient splits, row mappings,
   model revisions, preprocessing and the original image Top-50 pools.
3. `preflight --root PRIVATE/run` verifies all immutable bindings and migrated hashes.
4. `replay --root PRIVATE/run` reuses the historical ranking implementation. It writes
   one private result per method/scope/query, including blocked rows. Repeating this
   command verifies cache keys and resumes without model calls.
5. `infer-smoke --root PRIVATE/run` records current GPU blockers. An explicitly
   verified `--adapter PRIVATE/adapter.json` may run two authorized historical ROIs,
   sequentially, with 120-second subprocess timeout and at most two attempts per ROI.
6. `evaluate --root PRIVATE/run --p0-root P0/run` aggregates each historical partition
   separately and creates a private ranking-review coverage gap list.
7. `package --root PRIVATE/run --output PRIVATE/public-release` exports aggregate-only
   report, GPU summary, version registry and SHA-256 manifest.

All parameters use frozen values. RRF uses k=60 and the original image/text channel
weights of 1/1. No sweep, refitting or checkpoint selection is performed. Full-gallery
retrieval and fixed-pool reranking remain separate. Missing complete query embeddings
block full-gallery image retrieval even when a gallery FAISS index is available.
Existing structured v4 and its ablations require actual frozen query-channel exports;
they are never reconstructed from missing descriptions. CT-DINO stages remain
separate historical records; 145-query holdout caches do not replace original100 assets.
`full_proxy` is an invalid circular control and cannot enter valid-method rankings.

## Evidence And Missing Data

Source authorization is checked against the original CC attribution/DOI record;
explicitly withdrawn records fail verification. Patient and case references are checked
before ranking. Source diameter must be an explicit millimetre measurement with a
source reference. Missing BGE scores, descriptions, measurements or unreviewed labels
are never zero-filled or treated as negative examples. Failures retain the query and
candidate denominators; a partial channel blocks that query-method combination.

Rank shifts and Top-K overlaps describe changed order, not clinical improvement.
Patient-paired rank-change intervals use seed42 and 2,000 resamples. A positive rank
shift does not prove better relevance. Human relevance metrics and an effective-method
leaderboard remain null. Full-gallery Recall/MAP require complete gallery reference;
sampled pairs cannot supply the missing denominator. No source-proxy metric is
reported without a separately bound, reproducible label reference. Source attribute
text methods explicitly carry the feature/label circularity flag.

P0's 300 pair/30 delayed-repeat plan is retained. Existing patient-preview pairs may
be linked only with matching case references and versions. Their existence does not
establish annotation coverage of the original query/gallery lesion pairs. Missing
coverage creates a new gap artifact; it does not overwrite or relabel P0 review packs.
Use the existing P0 blind double-review/import/arbitration workflow for human labels.
No human reference, independent patient cohort or training-membership evidence is
currently available. Official competition requirements still need external confirmation.

## GPU Adapter Contract

The private configuration binds `bindingSha256`, `verifiedGpu=true`,
`tokenVerified=true`, exact `modelRevision` and `preprocessing`, a relative executable
and its SHA-256, optional argument array and exactly two ROI records. Each ROI binds
an authorized `caseId`, `sourceSha256`, relative input and its SHA-256. The executable
must accept `--input PATH --output PATH`. Tokens stay in protected runtime settings,
never command arguments or public files. The output must confirm `device=cuda`,
`executionMode=REAL_GPU_INFERENCE`, matching source/model/preprocessing,
`modelCallCount=1` and a finite, nonzero 1024-dimensional vector.

Intent is journalled before dispatch. An interrupted or timed-out dispatch has unknown
actual model-call count, rather than being asserted as a successful model invocation.
Retry limits include interrupted attempts. A frozen blocked smoke record requires a
new run when GPU conditions change. CPU output cannot satisfy the adapter contract.

Before dispatching, validate the handoff without starting the adapter:

```text
python scripts/run_aic_p1.py validate-adapter --root P1_V4 --adapter PRIVATE/adapter.json
```

The validator checks the child binding, exact encoder/preprocessing versions,
executable and ROI input hashes, authorized cohort sources, path confinement and
secret-free arguments. It reports only aggregate readiness. A `READY_FOR_SMOKE`
result is a prerequisite, not evidence that inference has run; `infer-smoke`
still records the actual CUDA calls and keeps unknown outcomes as `null`.

## VM Handling And Verification

Use `scripts/aic_p1_remote.py backup --root /data/aic-p1/NEW_RUN` via SSH stdin before
uploading. It requires a new directory, backs up the live Compose/env/SSH configuration
with restricted permissions, and hashes active assets and container identities.
No database is touched. `probe` checks the configured endpoint without relaxing SSH
identity checks or provisioning instances. `verify-production` compares original
configuration, model/index assets, container mount bindings and gateway image.
`archive` creates a new private tar.gz outside the run directory with mode0600.

A separately reachable GPU host is not the deployment VM. If it lacks the expected
`/data` mounts, Docker services, private parent run and cohort-bound ROI inputs, do
not run the VM backup helper there or treat GPU visibility as a completed P1 run.
`scripts/aic_p1_gpu_host.py` records a restricted GPU-host probe, explicit missing
smoke prerequisites, receipt hashes and a private archive under the host's data
disk. Its `GPU_HOST_ONLY` receipts are not a P1 child freeze, production backup,
`verify-production` result or inference run. Preprocessing, token, authorized ROI
and adapter checks must each be positively bound before dispatch; otherwise the
smoke remains `BLOCKED` with zero dispatched calls. Keep these receipts private.
The latest isolated environment verification, including the successful loopback
health check and the remaining adapter/ROI blockers, is recorded in
`docs/evaluation/aic/p1-gpu-environment.md`.

Execute replay in a disposable container using the existing gateway image, network
disabled, root filesystem read-only, read-only P0 mount, writable new private run only,
no production mounts, no GPU allocation and no listening port. Preserve both P0 and
all original local assets. A SHA-256 migration receipt binds each copied asset.

Public artifacts may contain only aggregate counts, ranking changes, failure classes,
coverage/resource blockers, version summaries and checksums. The packager uses a
positive file allowlist and verifies the evaluated report hash before release. Private
rankings, patient references, vectors, raw images, credentials and review files stay
on the VM. `python scripts/verify_aic_p1_public.py` independently checks the release.

Run P1 script regressions, the affected imaging tests from `services/lesion-imaging/`,
and `bash scripts/ci/aic-p0.sh`. The engineering gate may pass while the strict clinical
gate deliberately continues to fail. No frontend or Compose changes are needed.
