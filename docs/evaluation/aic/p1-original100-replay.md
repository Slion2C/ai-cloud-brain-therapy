# Original100 CUDA Generation And Review Handoff

This workflow extends the accepted two-ROI CUDA smoke to the frozen original100
protocol. It preserves the 50 development / 50 test queries, 1,764 gallery rows,
baseline Top-50 pools and all 20 historical methods/stages. It does not select
models or change clinical services, production indices or database records.

## Accepted Generation On 2026-10-18

The generation run completed all 100 queries. It dispatched 98 new CUDA ROI
encoding requests and reused the two hash-verified v5 outputs, with no failed
attempts. All outputs have 1,024 finite, nonzero values and source-bound CUDA
forward evidence. There were 504 frozen image files across the 100 full input
sets. Counts refer to logical ROI requests, not neural module hook calls.

Generation binding:
`c68d118f25d480886c7c829371d52c23664d7538a435cf16d53e640b91c64939`.
Replay child binding:
`6d927b3213a0964e3cb2308ccf06bac8d5b714de78ed301b35341c8404cfbdd6`.

The post-run check returned `UNCHANGED` for six production configuration files
and 46 active model/manifest hashes. The read-only research index binding also
matched. The temporary research encoder and forward were stopped. Verification
covers encoding and the research index; it does not certify an active production
retrieval index. No database was accessed by this workflow.

The replay child retained all 4,000 method/scope/query records: 800 replayed and
3,200 blocked. Two hundred blocked rows are the deliberately invalid circular
`full_proxy` control; the other 3,000 lack usable method assets or channels.
Resume verified all 4,000 cached records without new inference. Historical
fixed-pool scores were not replaced and no method was selected from test results.

All 5,000 review pairs now have source-checked previews, using 1,493 distinct
source sheets. A/B each have 5,000 unanswered tasks and their own 1,493 image
files. Both private handoff directories passed the independent validator.
Qualified reviewer registration is still pending.

The generated full-gallery image Top-1/5/10/50 sets match the corresponding
frozen baseline sets for all 100 queries. This is ranking reproduction, not
100% relevance or diagnostic accuracy.

| Remaining Group | Blocked Records |
|---|---:|
| Full-gallery BGE/RRF scores | 400 |
| Structured v4 and three ablations | 800 |
| Fixed physical FOV | 200 |
| Strict-image fusion | 200 |
| Seven CT-DINO historical stages | 1,400 |
| Invalid circular proxy control, never eligible | 200 |

The [aggregate completion receipt](../../../artifacts/aic-evaluation/p1-original100-20261018.json)
binds both runs, output and row-mapping hashes, A/B archive hashes, complete
private archive hashes, production checks and validation results. Each A/B
checksum check passed for all 1,495 delivered files. The full private review
archive also contains review keys and rankings and must stay with the coordinator.

On AutoDL, the coordinator's private run is:
`/root/autodl-tmp/aic-p1/aic-p1-20261018-original100-review-v1`.
The role directories are `run/reviews/p1-delivery/A` and `B`; the role archives
are siblings of the run, named `aic-p1-20261018-original100-review-v1-review-A-private.tar.gz`
and `aic-p1-20261018-original100-review-v1-review-B-private.tar.gz`.

Validation passed: 90 P1 Python tests, all 134 imaging tests on Linux, 53 Node
contract/evaluator tests, P0 static gate, schema validation, private handoff and
public-package verification. Local source hashes match the remote replay tools.
At the time of the completion receipt, the full Bash runner had not executed
because the workstation's WSL installation had no `/bin/bash`.
Follow-up validation on 2026-10-18 used the existing Git Bash 5.3.15 at
`D:/Git/bin/bash.exe` with Node 24.18.0 and Python 3.11.16 to execute the complete
`bash scripts/ci/aic-p0.sh` runner successfully (exit code 0): 53 Node tests passed;
Python discovery ran 294 tests with 291 passed and three POSIX-permission tests
skipped on Windows; the separate three-test gate-ablation suite passed; all
416 reproducibility checksums matched. Static, schema, P0/P1/P2 public-package
and JSON checks passed. The clinical release gate failed as expected and remains
`UNSCORABLE`; engineering success does not supply the missing clinical evidence.
The original immutable completion receipt retains its earlier `NOT_RUN` status.

```text
python scripts/verify_aic_p1_public.py --directory artifacts/aic-evaluation/p1-original100-20261018
```

The public replay package's `infer-smoke.json` records zero dispatches and an
unbound repeat-smoke request for that cache-only child. The successful 98-call
generation is a separate run, documented above and in the aggregate completion
receipt. It must not be relabeled as inference performed by the replay child.

## Separate Generation And Replay

The generation run is `aic-p1-20261018-original100-cuda-v1`, bound to the immutable
`aic-p1-20261017-v3` parent. Its private input preparation verifies all source
records and ordered tight/context PNG pairs before copying them. Dispatch uses
the Azure gateway network namespace and the authenticated temporary SSH forward
to a loopback-only research encoder. The existing GPU service stays unchanged.

```text
python scripts/run_aic_p1.py prepare-batch-inputs --root GENERATION/run \
  --source-manifest PRIVATE_SOURCE --source-root PRIVATE_DATA --output GENERATION/input
python scripts/aic_p1_research_smoke.py --root GENERATION --batch \
  --cache-root ACCEPTED_SMOKE
```

Only hash-verified, successful outputs from the accepted v5 smoke may be reused.
Every reused vector must also match the current source, model, preprocessing and
complete input-set signature. Reuse is counted separately from new CUDA calls.
Dispatch is sequential, with a 120-second timeout and at most two attempts per
query. Intent journals precede dispatch; uncertain outcomes retain unknown call
counts. Two consecutive failed attempts stop further dispatch without deleting
the remaining query rows.

On the GPU host, after all queries have succeeded:

```text
python scripts/run_aic_p1.py export-batch-assets --root GENERATION/run \
  --index FROZEN_FAISS --gallery FROZEN_GALLERY --output VERIFIED_EXPORT
```

This produces the ordered 100 x 1,024 query array, row mapping, source provenance,
full-gallery image rankings and separate fixed-pool diagnostic rankings. It does
not replace the historical fixed-pool image scores used by BGE/RRF comparisons.

A second, immutable replay child must be frozen only after these assets exist.
Its asset audit binds the numeric array, row mapping and scope-specific ranking
export. Full-gallery image rankings are consumed only in `full_gallery`; the
original fixed-pool baseline and unavailable method rows remain intact. Replaying
these generated caches makes zero additional model calls.

## Review Previews

```text
python scripts/run_aic_p1.py prepare-previews --root REPLAY/run \
  --source-manifest PRIVATE_SOURCE --source-root PRIVATE_DATA --output REPLAY/preview-set
python scripts/run_aic_p1.py review-export --root REPLAY/run \
  --preview-manifest REPLAY/preview-set/preview-manifest.json
python scripts/verify_aic_p1_review.py --root REPLAY/run
```

The builder verifies source hashes, authorization/revocation, patient and partition
bindings and every representative PNG before rendering. Each source sheet retains
the complete tight/context images at their existing pixel sizes. It uses neutral
slice labels and opaque filenames and strips PNG metadata.

Each A/B directory includes its own review JSON and every referenced preview.
The handoff validator rechecks those copies, not only the original preview set.
Repeated export reuses the immutable issuance timestamp and verifies existing
copies. Changing an image, source binding, task set or frozen pool fails validation.

Only the assigned role directory may be delivered to a reviewer. The full private
run, review keys, rankings, model outputs and credentials stay on the VM. Reviewer
registration, import, adjudication and delayed repeat steps are described in
[the review handoff guide](p1-review-handoff.md).

## Interpretation

Completing query generation and previews is an engineering milestone. It does
not complete the 5,000-pair double review, adjudication or 30 delayed repeat
annotations. Unreviewed labels stay null. The separate 176,400 full-gallery
references are still required for full-gallery relevance metrics. No fixed-pool
label set may be used to claim full-gallery Recall or MAP.

Historical test exposure and unknown training membership remain explicit.
Clinical status is `UNSCORABLE`; rank changes do not establish improved clinical
relevance. Missing structured-v4, FOV, CT-DINO and strict-fusion assets stay blocked.
