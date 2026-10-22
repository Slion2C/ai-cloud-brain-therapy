"""Require recent authenticated deployment evidence before dispatching a smoke."""
from __future__ import annotations

import datetime as dt
import re
import hashlib
from pathlib import Path

EXPECTED_ENDPOINT_SHA256 = hashlib.sha256(b"connect.bjb2.seetacloud.com:44277").hexdigest()

def namespace_sha():
    path = Path("/proc/self/ns/net")
    if not path.is_symlink():
        raise ValueError("AZURE_GATEWAY_NETWORK_NAMESPACE_REQUIRED")
    return hashlib.sha256(str(path.readlink()).encode()).hexdigest()


def validate_probe(probe, run, adapter_sha, current=None, *, check_dispatch=True):
    if probe.get("schema") != "aic-p1-gpu-probe-v2":
        raise ValueError("FRESH_BOUND_AUTHENTICATED_PROBE_REQUIRED")
    if (probe.get("runId") != run["runId"] or probe.get("bindingSha256") != run["bindingSha256"]
            or probe.get("adapterSha256") != adapter_sha):
        raise ValueError("GPU_PROBE_BINDING_MISMATCH")
    try:
        created = dt.datetime.fromisoformat(probe["createdAt"].replace("Z", "+00:00"))
        age = ((current or dt.datetime.now(dt.timezone.utc)) - created).total_seconds()
    except (ValueError, TypeError, KeyError):
        raise ValueError("GPU_PROBE_TIMESTAMP_INVALID") from None
    if created.tzinfo is None or not 0 <= age <= 900:
        raise ValueError("GPU_PROBE_STALE")
    if (probe.get("hostIdentityVerified") is not True
            or probe.get("hostIdentityVerificationRelaxed") is not False
            or probe.get("endpointMatches") is not True
            or probe.get("tunnelStatus") != "running"
            or probe.get("endpointSha256") != EXPECTED_ENDPOINT_SHA256):
        raise ValueError("GPU_SSH_TUNNEL_NOT_VERIFIED")
    gateway, gpu = probe.get("gateway", {}), probe.get("gpu", {})
    if (gateway.get("httpStatus") != 200 or gateway.get("executionMode") != "REMOTE_GPU"
            or gateway.get("runtimeAvailable") is not True or gpu.get("httpStatus") != 200
            or gpu.get("encodeEnabled") is not True or probe.get("status") != "READY_FOR_SMOKE"):
        raise ValueError("GPU_AUTHENTICATION_AND_RUNTIME_NOT_VERIFIED")
    if gpu.get("runtimeEvidenceContract") != "aic-p1-cuda-runtime-v1":
        raise ValueError("CUDA_SERVICE_ATTESTATION_NOT_AVAILABLE")
    if (gpu.get("modelRevision") != run["versions"]["models"]["encoder"]
            or gpu.get("preprocessing") != run["versions"]["preprocessing"]
            or gpu.get("weightsVerified") is not True
            or not re.fullmatch(r"[a-f0-9]{64}", str(gpu.get("manifestSha256", "")))):
        raise ValueError("GPU_PROBE_MODEL_NOT_VERIFIED")
    coverage = probe.get("productionAssetCoverage", {})
    if coverage.get("scope") == "ENCODING_SMOKE":
        binding = gpu.get("researchIndexBinding", {})
        if (coverage.get("complete") is not True or coverage.get("modelFiles", 0) < 1
                or probe.get("researchTunnelVerified") is not True
                or gpu.get("runId") != run["runId"] or gpu.get("bindingSha256") != run["bindingSha256"]
                or binding.get("gallerySha256") != run["gallerySha256"]
                or not re.fullmatch(r"[a-f0-9]{64}", str(binding.get("researchIndexSha256", "")))):
            raise ValueError("RESEARCH_ENCODING_BINDING_NOT_VERIFIED")
    elif (coverage.get("complete") is not True or coverage.get("modelFiles", 0) < 1
            or coverage.get("indexFiles", 0) < 1):
        raise ValueError("PRODUCTION_ACTIVE_ASSET_COVERAGE_INCOMPLETE")
    if check_dispatch and probe.get("dispatchNetworkNamespaceSha256") != namespace_sha():
        raise ValueError("AZURE_GATEWAY_NETWORK_NAMESPACE_REQUIRED")
    return {"status": "READY_FOR_SMOKE", "gpuProbeAgeSeconds": age}
