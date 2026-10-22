# P1.2 AutoDL Input And Smoke Audit

## Accepted encoding smoke (2026-10-18)

Private child `aic-p1-20261018-cuda-smoke-v5` completed the two-ROI CUDA smoke.
Its binding is
`f5483998a8e41978393ece9ac555931c6dc0330fe47c89c912bfe49e255fa0e3`.
The parent, cohort, gallery and fixed-pool bindings are unchanged. The
[aggregate receipt](../../../artifacts/aic-evaluation/p1-cuda-smoke-v5.json)
contains no images, vectors, source records or patient identifiers.

- Two dispatch attempts and two successful logical ROI encodes; full 3/2-slice
  inputs returned finite, nonzero 1,024-dimensional vectors.
- The temporary service observed CUDA model parameters and CUDA input/output
  tensors in 3,276 and 2,184 module forwards. These are module-hook observations,
  not additional logical requests or cost estimates.
- Dispatch ran in the Azure gateway network namespace through a strict SSH
  forward from loopback 18199 to the isolated AutoDL encoder on loopback 8098.
  The original 8097 process and its disabled retrieval setting were unchanged.
  No image-library service was started. The research service and forward were
  stopped after verification; GPU port 8098 was confirmed closed.
- Six deployment configuration files and 46 remote model asset hashes were
  unchanged. The 1,764-row research index and its exact frozen gallery mapping
  were bound and compared before/after. Index SHA-256:
  `6b8540fdfcee74e7961b52af95af967cdf716a1219cef6952597b82339be23be`.

Acceptance scope is `ENCODING_SMOKE`. It does not require activating a production
retrieval index and does not claim that such an index was verified. Research
index use remains read-only. Clinical status is `UNSCORABLE`, metrics are null,
and this historical cohort is not an independent clinical validation set.

Failures remain separate: child smoke `v3` encountered the existing SSH key's
port-forward restriction before inference; `v4` recorded four failed requests
with unknown call counts because the older remote encoder lacked the local
`encode_lesion` method. The isolated `v5` service uses the existing remote
`encode` and frozen 0.6/0.4 tight/context fusion functions. No historical result
was overwritten or relabeled successful.

Private archive SHA-256 values (mode `0600`):

- Azure: `d5cc729b57a28731fd797fa04c3da8dd70180db4f8af6b9a5ca148d3f5a4bcc5`
- AutoDL: `679c1d42d0dac24648eb6ad069a6ba57fff375d38e70b12f9d6bfcb897dc2ebb`

Azure also retains `private-files-sha256.json`. Raw inputs, outputs, request
journals and detailed logs remain in the private run directories.

## Historical single-slice audit

The 2026-10-18 audit found the frozen P1 sources on the existing AutoDL host.
All 100 query rows and 1,764 gallery rows match the original candidate manifest
by canonical source SHA-256. This establishes source identity for historical
technical use; it does not establish an independent clinical test cohort.

The private child `aic-p1-20261018-cuda-smoke-v1` has binding
`718a1f3851400c822f328c537fa433b57cea8b79cf94803ceb6d8c2442067e05`.
Its parent remains `aic-p1-20261017-v3` with binding
`409f1790e7eb85abfb6c38bb464eccf21fe2bcb336479d4483daf80e71302323`.
The cohort, gallery and fixed candidate pool are unchanged.

Two AutoDL loopback encoding requests returned finite, nonzero 1,024-dimensional
vectors. The original evaluator receipt records `SUCCEEDED`, two dispatches and
two logical ROI encode requests. Those counts do not measure individual neural
network forward passes or demonstrate model cost savings.

P1.2 acceptance remains **BLOCKED**:

- Each input used one frozen slice, while the complete representative sets have
  three and two slices. The selected PNG hashes match their frozen sources;
  this does not reproduce complete multi-slice preprocessing.
- Requests originated on AutoDL and bypassed the Azure gateway and SSH tunnel.
- The service response did not report its execution device. The legacy adapter
  wrote `device=cuda` itself. GPU availability alone cannot attest these calls.
- The Azure TCP probe lacks a fresh authenticated runtime and child-run binding.

Preserve the legacy adapter, input files, attempts and receipt unchanged in the
VM private archive. The separate `smoke-acceptance-audit.json` records these
limitations. Future runs must use a new private run, full representative inputs,
fresh bound connection evidence and service execution-device evidence. The new
adapter rejects missing PNG hashes or device attestation, and sends private
inputs only to allowed loopback endpoints without redirects or environment
proxies. It is not retroactively substituted into the historical run.

The temporary AutoDL encode flag was disabled after the calls; the GPU service
remains on loopback and the image-library service remains closed. The deployment
comparison covers six configuration files, container images and mount bindings.
Its zero enumerated active assets does not prove that all production model/index
files were checked. No database operation was performed by this experiment.

Clinical metrics remain null and `clinicalStatus=UNSCORABLE`. Patient mappings,
source manifests, images, vectors, credentials and detailed logs stay private.

The [corrected prerequisites](p1-cuda-smoke-prerequisites.md) define the v2
handoff. Current dispatch rejects legacy inputs, stale/unbound probes, incomplete
slice sets and a caller outside the Azure gateway network namespace. The
production helper discovers mounted `.npy` indices and manifests and refuses
to call empty or deployment-only remote-asset coverage complete.
