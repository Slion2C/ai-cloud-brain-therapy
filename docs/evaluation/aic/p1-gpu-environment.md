# P1 GPU environment verification

## Current status (2026-10-18)

The later `aic-p1-20261018-cuda-smoke-v5` completed two real CUDA ROI encodes
through Azure's gateway network namespace and a strict SSH research forward.
Both 1,024-dimensional outputs passed validation and had observed CUDA tensor
forwards. Deployment configuration, 46 model asset hashes and the frozen
research index were unchanged. Temporary research processes are stopped.
This verifies encoding; production retrieval was not activated. See the
[accepted audit](p1-cuda-smoke-audit.md). Clinical status remains `UNSCORABLE`.

## Earlier source and connection audit

The environment-only observations below are historical. The later source audit
found all 100 query and 1,764 gallery source records on AutoDL. The frozen parent
and the first child also exist privately. Azure gateway and tunnel containers
are running, and strict SSH through the existing tunnel identity reaches the
AutoDL RTX 4090 D. These observations supersede the historical missing-source
and stopped-service checklist below.

The two legacy loopback calls are not accepted as an end-to-end CUDA smoke.
See [the audit](p1-cuda-smoke-audit.md) and
[current prerequisites](p1-cuda-smoke-prerequisites.md). Complete inputs,
authenticated bound probes, service CUDA evidence and production asset coverage
were subsequently checked within the encoding-only scope described above.

## Historical environment-only record

This note records the isolated GPU-host environment prepared for the P1 smoke
test. It is an engineering prerequisite record, not a P1 child run and not a
clinical result.

## Verified environment

- Host role: separate AutoDL GPU research host (`GPU_HOST_ONLY`), not the deployment VM.
- Dedicated private data-disk overlay with directory mode `0700`.
- Python 3.11.17, PyTorch 2.4.0+cu121, CUDA visible on NVIDIA GeForce RTX 4090 D.
- NumPy 1.26.4, MONAI 1.4.0, Transformers 4.51.3, FastAPI 0.115.12 and Uvicorn 0.34.3.
- TotalSegmentator 2.18.0 and nnU-Net 2.3.1 are available in the overlay. `pip check` returns 0.
- All 15 segmenter weight files match the model manifest SHA-256 values.
- A loopback-only Uvicorn process started on `127.0.0.1:8097`; authenticated `/health` succeeded, then the process was stopped. No Docker container, tunnel, database, or production service was started.
- Health was run against the GPU host's existing source copy. That copy is not bound to the current workspace/P1 run hashes, so this is an environment check only.

The private environment receipt SHA-256 is
`e16cc222b8f353248dfa6d515b50d6d7d1a8a868ce9a490219abe2b9000a1fe8`; its
manifest SHA-256 is
`bd8dc9e9e790bf48b03867ce32a0fe0158c4f8cf47c7de129b27e3f6086a47fc0`.
The receipt is mode `0600` and excludes credentials, raw media, patient mappings,
prompts, and model responses.

## Health result and blockers

Health confirmed the model manifest and local retrieval corpus, but reported
`gpuConfigured=false` because no gateway URL was configured on this host. The
service is currently stopped and port 8097 is closed.

The real two-ROI smoke remains `BLOCKED` with zero dispatched calls. The missing
prerequisites are:

- an authorized ROI pair bound to the frozen P1 cohort;
- the matching adapter executable and source/model/preprocessing binding;
- the P1 parent private run on the GPU host;
- a deployment-VM gateway/tunnel binding.

These blockers must be resolved in a new private run before any CUDA inference
is dispatched. GPU visibility and a successful health response do not satisfy the
adapter contract. Clinical status remains `UNSCORABLE`.

## Handoff readiness checklist

The following private inputs must be collected before creating the child smoke run:

| Input | Required evidence | Current status |
|---|---|---|
| Frozen P1 parent | `run.json`, `cohort.json`, migration receipt, parent binding and cohort/gallery/pool hashes | Missing on GPU host |
| Authorized ROI pair | Two distinct cohort `caseId` values, authorized and non-revoked sources, input and source SHA-256 values | Missing |
| GPU adapter | `aic-p1-gpu-adapter-v1`, exact binding/model/preprocessing, executable hash and CUDA output contract | Missing |
| Gateway/tunnel | Deployment VM backup/probe, loopback endpoint health, strict host-key result and unchanged production assets | Not bound to this host |

After the private child run is copied to the GPU host, validate the adapter before
dispatching any model call:

```text
python scripts/run_aic_p1.py validate-adapter \
  --root /data/aic-p1/aic-p1-20261018-gpu-smoke \
  --adapter PRIVATE/adapter.json
```

Current tooling additionally requires the v2 adapter and a fresh `--gpu-probe`.
Validation without that probe only verifies the handoff inputs. Only a
`READY_FOR_SMOKE` result permits the bounded two-ROI smoke. A failed
preflight leaves the run unexecuted with zero model calls. The smoke output and
all raw inputs remain private; public evidence may contain only aggregate status,
failure classes and hashes.

Reproduction of the environment-only checks stays on the private host. Do not
copy the receipt or overlay into the public evaluation package.
