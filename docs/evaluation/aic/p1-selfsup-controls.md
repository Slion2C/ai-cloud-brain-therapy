# Train/holdout and geometric shortcut controls

This post-hoc experiment follows the sealed self-supervised run and robustness
audit. It does not retrain, tune, replace models, or provide independent or
clinical validation. The run binds both source snapshots, their exact hashes,
the fixed patient split, inference tools, and the protocol before dispatch.

Use `scripts/run_aic_p1_controls.py freeze --source-run PRIVATE/TRAINING_RUN
--robustness-run PRIVATE/ROBUSTNESS_RUN --root PRIVATE/NEW_CONTROLS_RUN
--run-id NEW_CONTROLS_RUN`. Then run `evaluate --root PRIVATE/NEW_CONTROLS_RUN`,
`package --root PRIVATE/NEW_CONTROLS_RUN --output NEW_PUBLIC_DIRECTORY`, and
`verify-public --root NEW_PUBLIC_DIRECTORY`. Only private source paths are used
by execution; public outputs contain aggregated results and hashes.

All 332 holdout cases are retained. Exactly 332 training cases are selected
with seed 42 from sorted training case IDs before inference, without using
model scores. Both partitions therefore use a fixed 332-case gallery. Patient
distributions still differ, and the train/holdout comparison is exploratory.
The actual checkpoint's embedded training manifest/run/split hashes and the
reconstructed training loader must agree with the frozen source records.

Both initialization and candidate use central tight crops as reference. The
controls measure query-to-gallery identity retrieval under the original mild
augmentation, a matched context crop, a nearest available distinct tight slice,
center removal, center retention, and geometric region swapping. A separate
fixed wrong-identity permutation is a negative control for evaluator mistakes.
It must not be interpreted as an artificial clinical label.

Masks are applied after resize-256/center-crop-224. The central square has half
the image width and one quarter of its area; neutral fill is pixel value 135.
These are geometric regions, not lesion segmentations or proven background.
Separate mild-view retrieval tests use only the retained center or outer region.
Swaps retain the source center and take the outer region from a deterministic
permutation of different-patient images within the same partition. Results show
whether retrieval follows the source or donor identity. Masks and swap seams can
introduce distribution shift; this is evidence about identity cues, not causal
clinical attribution or proof of a shortcut in clinical use.

Missing neighbor slices are never replaced with the central image or another
case. Full-denominator cross-slice metrics remain null if any pair is missing;
coverage and available-pair descriptive statistics are separately labeled.
All other tasks use the same frozen cases and retain failures. An invalid CUDA
output fails the run instead of computing a metric on surviving cases.

Patient-cluster bootstrap uses seed 42, 2,000 iterations. Candidate/baseline
comparisons are paired; train/holdout gaps use independently resampled patient
clusters. An interval crossing zero means improvement is not established.
Multiple-comparison adjustment is not applied. Neither a small gap nor a large
gap proves contamination or its absence. Original patient identifiers and source
authorization are still those of the frozen mapping, not a new identity audit.

The CUDA-only execution budget is fifteen minutes, further capped by the
remaining original four-hour allowance after training and the prior robustness
evaluation. Dispatch and known completed image/batch counts are recorded;
interrupted or failed calls retain unknown total invocation counts. No silent
rerun or CPU substitution is allowed. Source runs remain immutable. Private
vectors, case/subject mappings, donor assignments, and logs remain on AutoDL;
clinical status stays `UNSCORABLE`.
