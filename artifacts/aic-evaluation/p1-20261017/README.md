# AIC P1 historical imaging reevaluation

Run: `aic-p1-20261017-v3`. Evidence: **historical exploratory reevaluation**.
Clinical status: **UNSCORABLE**. No training, model selection, production model/index
change, business database write, or new paid compute was performed.

The original 100 queries retain 50 development and 50 test patients, with the original
1,764-ROI gallery and frozen baseline image Top-50 pools. Twenty methods/stages are
registered. Missing matching assets remain blocked; other historical protocols are
not merged. Image-only, size, two existing BGE scenarios and their fixed RRF rankings
can be replayed inside the original pool. Whole-gallery size retrieval is separate;
whole-gallery image/BGE require missing complete query scores/vectors.

The VM produced 4,000 method/scope/query records: 700 replayed and 3,300 blocked,
retaining every denominator. A repeat execution verified all 4,000 cache hits with zero new model calls. Cached
replay time is not model inference time or an estimate of cost savings. All positive
rank shifts describe reordered candidates, not proven improvement in relevance.

| Original test partition, fixed Top-50 pool | Top-1 changed | Top-10 overlap | Mean absolute rank shift |
|---|---:|---:|---:|
| Image baseline | 0% | 100% | 0.000 |
| Size | 100% | 23.8% | 15.642 |
| Existing BGE shared query | 94% | 20.2% | 16.789 |
| Existing BGE source description | 100% | 21.4% | 16.324 |
| Fixed RRF shared query | 76% | 59.2% | 9.379 |
| Fixed RRF source description | 82% | 58.2% | 8.979 |

These are ordering diagnostics, not relevance or clinical metrics. No method is
selected using this historical test table. All seven historical CT-DINO stages,
structured v4/ablations, fixed-FOV and strict-image fusion remain in the registry
with their version references and explicit missing-asset blockers.

`report.json` contains partitioned aggregate changes, availability, failures, review
coverage and resource blockers. `versions.json` binds the parent P0 run, cohorts,
gallery, pools, models, preprocessing and exact source hashes. Its Git revision is
the base commit; the tool hashes identify the actual source used for this run.
`infer-smoke.json` and `gpu-probe.json` document the existing GPU connection refusal.
`production-verification.json` compares production configuration and image identity.
`private-archive-receipt.json` identifies the restricted VM archive by hash only.

The existing P0 300-pair and 30-repeat plan does not establish coverage for these
5,000 fixed query/gallery pairs. New coverage gaps are retained separately, without
changing the old blind review packages. Independent patients, training membership,
qualified double review/arbitration, GPU recovery and official competition rules
remain external dependencies. Recall/MAP and clinical improvement claims are absent.

Only aggregate evidence is published here. Private rankings, cached responses,
vectors, source manifests, backup configuration and review materials stay on the VM
under `/data/aic-p1/aic-p1-20261017-v3/`. The private archive remains on the VM too.
The public byte checksums are in `SHA256.json`.

Reproduction and contracts: `docs/evaluation/aic/p1-imaging-replay.md`.
Validation: `python scripts/verify_aic_p1_public.py` and `bash scripts/ci/aic-p0.sh`.
P1's 42 regression tests and all 4,000 real result contracts passed on the VM.
Local imaging tests passed in two processes (132 + 2) to isolate Windows
PyTorch/FAISS OpenMP runtimes. The baseline `init.sh` also passed.
