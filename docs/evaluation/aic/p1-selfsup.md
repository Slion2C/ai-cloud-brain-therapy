# P1 Unlabeled CT Self-Supervision

This is a private, single-candidate technical experiment. It is not a clinical
relevance, diagnostic accuracy, or clinical-effectiveness evaluation. Clinical
status remains `UNSCORABLE`, including when the technical checks pass.

The child run binds to the private P1 parent `aic-p1-20261017-v3`, its cohort,
gallery and candidate-pool hashes, the frozen source manifest, the pinned
RAD-DINO initialization, and exact tool hashes. The original 100 query patients
are excluded. Only authorized, non-revoked gallery crops enter the deterministic
seed-42 patient split; matching crop hashes across train and holdout block the
freeze. The held-out patient list and image manifests are private.

## Inputs

The initialization must already exist locally on the GPU host. Its weight file
must match the registered SHA-256 and its config must describe DINOv2 ViT-B/14.
No model or dataset download is performed by this workflow. The model source and
MIT license evidence are in `p1-selfsup-model-source.json`; initialization
training membership remains unknown.

The source manifest must contain the exact gallery case set from the parent
cohort, source hashes, authorization state through that cohort, and tight/context
crop paths with file hashes. Training receives a sanitized manifest containing
only case/patient/evidence identifiers needed for patient isolation and image
paths, slice numbers, and crop hashes. Reports, attributes, proxy labels, and
human labels are not passed to the trainer.

## Commands

Run from the repository root on the existing GPU host after confirming the
private parent, authorized gallery manifest, source images, model weights, and
license evidence are all present:

```text
python scripts/run_aic_p1_selfsup.py preflight --parent-root PRIVATE/P1_PARENT --manifest PRIVATE/gallery-source-manifest.json --source-root PRIVATE/gallery-images --init-model-dir PRIVATE/rad-dino --license-evidence docs/evaluation/aic/p1-selfsup-model-source.json
python scripts/run_aic_p1_selfsup.py freeze --parent-root PRIVATE/P1_PARENT --manifest PRIVATE/gallery-source-manifest.json --source-root PRIVATE/gallery-images --init-model-dir PRIVATE/rad-dino --license-evidence docs/evaluation/aic/p1-selfsup-model-source.json --root PRIVATE/aic-p1-selfsup-v1 --run-id aic-p1-selfsup-v1
python scripts/run_aic_p1_selfsup.py train --root PRIVATE/aic-p1-selfsup-v1
python scripts/run_aic_p1_selfsup.py train --root PRIVATE/aic-p1-selfsup-v1 --resume
python scripts/run_aic_p1_selfsup.py evaluate --root PRIVATE/aic-p1-selfsup-v1
python scripts/run_aic_p1_selfsup.py package --root PRIVATE/aic-p1-selfsup-v1 --output PRIVATE/public/aic-p1-selfsup-v1
python scripts/run_aic_p1_selfsup.py verify-public --root PRIVATE/public/aic-p1-selfsup-v1
```

The resume command is valid only for an incomplete checkpoint bound to the same
run, split, and manifest. A failed or incomplete candidate directory is retained;
the workflow never deletes or silently replaces it. The global GPU wall budget is
four hours, training is capped at three hours, and at least fifteen minutes are
reserved for candidate evaluation. Checkpoints are written every 500 steps.

## Evaluation

The baseline and candidate use the same frozen patient-isolated holdout. For each
central crop, view A is resize/center-crop/normalize; view B applies horizontal
flip, brightness 1.08, and contrast 0.94 before the same resize/crop/normalize.
Both retrieval directions are measured over the same held-out image identities.
Reports contain only aggregate Top-K identity retrieval, MRR, cosine summaries,
vector-norm and per-dimension variance summaries, and covariance effective rank.
Low variance or effective rank at most one marks representation collapse.

No source attributes or proxy labels are used. No clinical Recall/MAP, model
selection, performance improvement, independent-validation, or competition claim
is produced. Individual images, identities, vectors, manifests, checkpoints, and
logs stay in the private run directory. Only aggregate technical results,
version summaries, failure status, and SHA-256 checksums may leave the host.

## Moving to a school research server

Use a personal directory on the allocated research data volume, with directories
restricted to `0700` and private files to `0600`. Check the destination GPU,
available allocation, disk quota, CUDA/PyTorch versions, and authorized data scope
before copying image assets. A shared volume is not a public release destination.
The current execution gate requires an RTX 4090; another GPU needs an explicitly
registered execution configuration before this workflow can run there.

Transfer only the required research code, dependency/version records, pinned
initialization, authorized frozen image files, parent binding records, and sealed
run artifacts. Do not copy SSH keys, tokens, `.env` files, production databases,
unrelated users' files, or the whole GPU-host filesystem. Finish the active
writer before hashing and copying checkpoints. Retain the original source run.

A copied immutable run is an archive, not automatically a resumable execution:
its manifests, initialization directory, and tool records contain absolute paths
and hash bindings. Preserve the original bytes; create a separate destination
execution binding and relocation receipt, verify every copied file and the exact
patient split, and account for elapsed GPU time before enabling a resume. Do not
edit the old run or reset its budget to make the copied run pass validation.

Prefer a direct pull from the destination server to the GPU host when network
and SSH authentication permit it. Ordinary SSH command control does not relay
the dataset through the user's PC; a local download/re-upload or local relay
does. Campus internet accounting is independent of this distinction: inbound
external data may consume the campus account authenticated for the server IP,
even when the PC is not involved. A proxy or cloud drive does not establish a
free campus route. Confirm the lab's dedicated account or internet exit before
bulk transfer when preserving the user's personal traffic quota is required.
