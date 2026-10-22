"""Fail-closed validation for the private P1 GPU adapter handoff."""
from __future__ import annotations

import re
from pathlib import Path

from aic_p0.core import file_sha, read, within
from .workflow import load, source_allowed


SHA256 = re.compile(r"^[a-f0-9]{64}$")
SECRET_KEYS = {"password", "secret", "privatekey", "apikey", "accesstoken", "bearertoken", "credential"}


def _scan_private_values(value, path="adapter"):
    if isinstance(value, dict):
        for key, item in value.items():
            normalized = re.sub(r"[^a-z0-9]", "", str(key).lower())
            if normalized in SECRET_KEYS:
                raise ValueError("GPU_ADAPTER_SECRET_FIELD_FORBIDDEN")
            _scan_private_values(item, f"{path}.{key}")
    elif isinstance(value, list):
        for index, item in enumerate(value):
            _scan_private_values(item, f"{path}[{index}]")
    elif isinstance(value, str) and (value.startswith("Bearer ") or "BEGIN PRIVATE KEY" in value):
        raise ValueError("GPU_ADAPTER_SECRET_VALUE_FORBIDDEN")


def _sha(value, error):
    if not isinstance(value, str) or not SHA256.fullmatch(value):
        raise ValueError(error)


def validate(adapter_path: Path, run_root: Path) -> dict:
    """Validate an adapter without dispatching a process or writing files."""
    adapter_path = Path(adapter_path).resolve()
    run_root = Path(run_root).resolve()
    config = read(adapter_path)
    if config.get("schema") not in {"aic-p1-gpu-adapter-v1", "aic-p1-gpu-adapter-v2"}:
        raise ValueError("GPU_ADAPTER_SCHEMA_INVALID")
    _scan_private_values(config)
    # Reuse the run loader so the preflight cannot validate an adapter against
    # a tampered cohort, migration receipt or stale tool binding.
    run, cohort = load(run_root)
    if config.get("bindingSha256") != run.get("bindingSha256"):
        raise ValueError("GPU_ADAPTER_BINDING_MISMATCH")
    if config["schema"] == "aic-p1-gpu-adapter-v1" and (config.get("verifiedGpu") is not True or config.get("tokenVerified") is not True):
        raise ValueError("GPU_ADAPTER_NOT_VERIFIED")
    if config.get("modelRevision") != run.get("versions", {}).get("models", {}).get("encoder"):
        raise ValueError("GPU_ADAPTER_MODEL_VERSION_MISMATCH")
    if config.get("preprocessing") != run.get("versions", {}).get("preprocessing"):
        raise ValueError("GPU_ADAPTER_PREPROCESSING_MISMATCH")

    executable_name = config.get("executable")
    if not isinstance(executable_name, str) or not executable_name:
        raise ValueError("GPU_ADAPTER_EXECUTABLE_REQUIRED")
    _sha(config.get("executableSha256"), "GPU_ADAPTER_EXECUTABLE_HASH_INVALID")
    executable = within(adapter_path.parent, executable_name)
    if not executable.is_file() or file_sha(executable) != config["executableSha256"]:
        raise ValueError("GPU_ADAPTER_EXECUTABLE_TAMPERED")
    arguments = config.get("arguments", [])
    if not isinstance(arguments, list) or any(not isinstance(item, str) for item in arguments):
        raise ValueError("GPU_ADAPTER_ARGUMENTS_INVALID")
    if any(re.search(r"(?:password|secret|token|authorization|bearer)", item, re.I) for item in arguments):
        raise ValueError("GPU_ADAPTER_SECRET_ARGUMENT_FORBIDDEN")

    rois = config.get("rois")
    if not isinstance(rois, list) or len(rois) != 2:
        raise ValueError("TWO_DISTINCT_AUTHORIZED_ROIS_REQUIRED")
    case_ids = [item.get("caseId") for item in rois if isinstance(item, dict)]
    if len(case_ids) != 2 or len(set(case_ids)) != 2:
        raise ValueError("TWO_DISTINCT_AUTHORIZED_ROIS_REQUIRED")
    known = {row["caseId"]: row for row in [*cohort["queries"], *cohort["gallery"]]}
    for roi in rois:
        if not isinstance(roi, dict):
            raise ValueError("SMOKE_ROI_INVALID")
        _sha(roi.get("sourceSha256"), "SMOKE_ROI_SOURCE_HASH_INVALID")
        _sha(roi.get("inputSha256"), "SMOKE_INPUT_HASH_INVALID")
        source = known.get(roi.get("caseId"))
        if not source or not source_allowed(source) or source.get("sourceSha256") != roi["sourceSha256"]:
            raise ValueError("SMOKE_ROI_SOURCE_INVALID")
        input_name = roi.get("input")
        if not isinstance(input_name, str) or not input_name:
            raise ValueError("SMOKE_INPUT_REQUIRED")
        input_path = within(adapter_path.parent, input_name)
        if not input_path.is_file() or file_sha(input_path) != roi["inputSha256"]:
            raise ValueError("SMOKE_INPUT_TAMPERED")
    counts = {}
    status = "LEGACY_HANDOFF_RUNTIME_UNVERIFIED"
    if config["schema"] == "aic-p1-gpu-adapter-v2":
        from .smoke_inputs import validate_inputs
        if config.get("endpoint") not in {"http://127.0.0.1:18097/gpu/encode", "http://127.0.0.1:18199/gpu/encode"}:
            raise ValueError("AZURE_TUNNEL_ENCODER_ENDPOINT_REQUIRED")
        counts = validate_inputs(run, cohort, config, adapter_path.parent)
        status = "INPUTS_VERIFIED_RUNTIME_PENDING"
    return {"status": status, "runId": run.get("runId"),
            "bindingSha256": run.get("bindingSha256"), "roiCount": 2,
            "modelRevision": config["modelRevision"], "preprocessing": config["preprocessing"], **counts}
