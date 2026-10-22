# Post-training CT representation robustness audit

This is a post-hoc exploratory technical audit of the already sealed
`aic-p1-selfsup-20261018-v1`. It does not train another candidate, select
hyperparameters, change production assets, or establish clinical relevance.
Repeated use of this holdout is explicitly exploratory. Clinical status remains
`UNSCORABLE`; initialization training membership is unknown.

Use `scripts/run_aic_p1_robustness.py` with `freeze`, `audit`, `evaluate`,
`package`, and `verify-public`. Freeze requires `--source-run`, a new separate
`--root`, and `--run-id`. Other commands require `--root`; package also requires
a new separate `--output` directory. The old run, patient split, initialization,
and student backbone are read only. The new binding includes their hashes,
a complete source snapshot, exact tools, and the pre-dispatch protocol.

The audit verifies frozen authorization and patient/case mappings, all training
and holdout crop hashes, exact decoded-pixel overlaps, and perceptual overlap
screening across all crop pairs. A dHash Hamming distance at most two and a
32-pixel-thumbnail RMSE at most 0.04 flags a potential near duplicate. These
are screening flags, not confirmed duplicates. Exact cross-split matches block
new inference. Potential near duplicates are retained and reported without
dropping cases. Original-query image content is not available through the
sanitized manifest: query-patient exclusion is checked, image-level exclusion
remains an explicit limitation. Authorization is the frozen parent snapshot,
not a live revocation registry.

Each model sees the same full holdout and the same reference plus six views:
original mild enhancement, central 85% crop, brightness 0.8/contrast 1.2,
Gaussian pixel noise sigma 8, Gaussian blur radius 1.2, and a fixed combined
perturbation. Noise is seeded by image hash and view, independent of ordering.
The resize, center crop, normalization, and CUDA precision match the original
technical evaluator. Clinical labels, source attributes, and reports are unused.

Compare bidirectional same-image Top-K identity retrieval, MRR, positive and
negative cosine distributions, dimension variance, and covariance effective
rank. Patient-cluster paired bootstrap uses seed 42 and 2,000 iterations;
intervals crossing zero mean `IMPROVEMENT_NOT_PROVEN`. Intervals are exploratory
and not adjusted for multiple comparisons. A rank ratio below 0.6 together with
a negative-cosine increase above 0.05 raises a partial-contraction warning,
separate from the existing absolute collapse screen. Neither threshold is a
clinical criterion. Training-loss decline alone is not evidence of quality.

Inference is CUDA-only, capped at fifteen minutes and the source experiment's
remaining four-hour allowance. Dispatch is recorded before any forward pass.
Interrupted/failed dispatches retain unknown total call counts and all original
denominators; they cannot be silently replayed. Failure does not produce metrics
from a smaller successful subset. Only completed forward batches/images are
counted as known work. All image-level vectors, overlap pairs, mappings, and
logs stay private. Public packages contain aggregates, sampled loss points,
version summaries, limitations, and SHA-256 only. Source hashes are rechecked
after evaluation and when packaging.
