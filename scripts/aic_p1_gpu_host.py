#!/usr/bin/env python3
"""Record read-only evidence from a GPU-only research host.

This helper is deliberately separate from ``aic_p1_remote.py``.  The latter
requires the deployment VM's Docker services and /data mounts.  A GPU host
without those services can only produce technical connection evidence; it
cannot be treated as a production backup or a completed P1 run.
"""
from __future__ import annotations

import argparse
import hashlib
import importlib
import json
import os
import re
import socket
import subprocess
import sys
import tarfile
import time
from pathlib import Path


RUN_NAME = re.compile(r"aic-p1-[A-Za-z0-9_.-]+$")
DEFAULT_PORTS = (8097, 8098, 18097, 18098)
REQUIRED_MODULES = ("torch", "fastapi", "uvicorn", "totalsegmentator", "tenacity")
RECEIPT_FILES = {"gpu-connection.json", "gpu-probe.json", "infer-smoke.json",
                 "gpu-connection-correction.json", "gpu-probe-correction.json",
                 "smoke-prerequisites.json"}


def sha(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def write_once(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
    if path.exists():
        raise ValueError("GPU_HOST_RECEIPT_ALREADY_EXISTS")
    with path.open("x", encoding="utf-8") as stream:
        json.dump(data, stream, sort_keys=True, indent=2)
        stream.write("\n")
    path.chmod(0o600)


def safe_root(root: Path, allowed_parent: Path = Path("/root/autodl-tmp/aic-p1")) -> Path:
    root = root.resolve()
    allowed_parent = allowed_parent.resolve()
    if root.parent != allowed_parent or not RUN_NAME.fullmatch(root.name):
        raise ValueError("GPU_HOST_PRIVATE_ROOT_REQUIRED")
    allowed_parent.mkdir(parents=True, exist_ok=True, mode=0o700)
    allowed_parent.chmod(0o700)
    return root


def command(argv: list[str], timeout: int = 5) -> dict:
    try:
        result = subprocess.run(argv, capture_output=True, text=True, timeout=timeout, check=False)
        return {"returnCode": result.returncode, "stdout": result.stdout[-4000:],
                "stderr": result.stderr[-4000:]}
    except (OSError, subprocess.TimeoutExpired) as error:
        return {"returnCode": None, "stdout": "", "stderr": type(error).__name__}


def endpoint(port: int) -> str:
    try:
        with socket.create_connection(("127.0.0.1", port), timeout=2):
            return "TCP_CONNECTED"
    except ConnectionRefusedError:
        return "CONNECTION_REFUSED"
    except OSError:
        return "TCP_UNREACHABLE"


def module_status() -> dict:
    result = {}
    for name in REQUIRED_MODULES:
        try:
            module = importlib.import_module(name)
            result[name] = {"available": True, "version": str(getattr(module, "__version__", "present"))}
        except Exception as error:  # Import errors are evidence, not fatal probe errors.
            result[name] = {"available": False, "error": type(error).__name__}
    return result


def manifest_status(path: Path | None) -> dict:
    if path is None:
        return {"available": False, "reason": "MODEL_MANIFEST_NOT_PROVIDED"}
    if not path.is_file():
        return {"available": False, "reason": "MODEL_MANIFEST_MISSING", "path": str(path)}
    result = {"available": True, "path": str(path), "sha256": sha(path), "bytes": path.stat().st_size}
    try:
        payload = json.loads(path.read_text(encoding="utf-8"))
        result["components"] = {
            name: {key: value for key, value in item.items() if key in {"repository", "revision", "directory"}}
            for name, item in payload.items() if isinstance(item, dict)
        }
        encoder = payload.get("encoder", {})
        weights = encoder.get("sha256", {}) if isinstance(encoder, dict) else {}
        checkpoints = {name: expected for name, expected in weights.items()
                       if Path(name).suffix in {".pt", ".pth", ".safetensors"}}
        checked = {}
        directory = Path(encoder.get("directory", "")) if isinstance(encoder, dict) else Path()
        for relative, expected in checkpoints.items():
            checkpoint = directory / relative
            actual = sha(checkpoint) if checkpoint.is_file() else None
            checked[relative] = {"matchesManifest": actual == expected, "sha256": actual}
        result["encoderCheckpoints"] = checked
    except (OSError, ValueError, TypeError) as error:
        result["available"] = False
        result["reason"] = "MODEL_MANIFEST_INVALID"
        result["error"] = type(error).__name__
    return result


def log_status(path: Path | None) -> dict:
    if path is None or not path.is_file():
        return {"available": False, "reason": "SERVICE_LOG_NOT_PROVIDED"}
    text = path.read_text(encoding="utf-8", errors="replace")
    return {
        "available": True,
        "path": str(path),
        "sha256": sha(path),
        "missingDependencies": sorted(set(re.findall(r"ModuleNotFoundError: No module named '([^']+)'", text))),
        "serverShutdown": "Shutting down" in text or "Finished server process" in text,
    }


def seal(root: Path, allowed_parent: Path = Path("/root/autodl-tmp/aic-p1")) -> dict:
    root = safe_root(root, allowed_parent)
    if (root / "SHA256.json").exists():
        raise ValueError("GPU_HOST_SEAL_ALREADY_EXISTS")
    files = {}
    for path in sorted(root.iterdir()):
        if path.is_symlink() or not path.is_file() or path.name not in RECEIPT_FILES:
            raise ValueError("UNEXPECTED_GPU_HOST_ARTIFACT")
        files[path.name] = sha(path)
    if not {"gpu-connection.json", "gpu-connection-correction.json", "gpu-probe-correction.json",
            "infer-smoke.json", "smoke-prerequisites.json"} <= set(files):
        raise ValueError("GPU_HOST_RECEIPTS_INCOMPLETE")
    receipt = {"schema": "aic-p1-gpu-host-seal-v1", "files": files,
               "toolSha256": sha(Path(__file__).resolve()),
               "clinicalStatus": "UNSCORABLE", "publicRelease": False}
    write_once(root / "SHA256.json", receipt)
    return {"status": "SEALED", "fileCount": len(files), "sealSha256": sha(root / "SHA256.json")}


def record_limitations(root: Path, allowed_parent: Path = Path("/root/autodl-tmp/aic-p1")) -> dict:
    root = safe_root(root, allowed_parent)
    correction_path = root / "gpu-connection-correction.json"
    if not correction_path.is_file():
        raise ValueError("GPU_HOST_CORRECTED_PROBE_REQUIRED")
    connection = json.loads(correction_path.read_text(encoding="utf-8"))
    result = {"schema": "aic-p1-gpu-host-prerequisites-v1", "runId": connection["runId"],
              "parentRunId": connection["parentRunId"], "parentBindingSha256": connection["parentBindingSha256"],
              "parentHashes": connection["parentHashes"], "p1ChildRunStatus": "NOT_CREATED_GPU_HOST_ONLY_PROBE",
              "authorizedRoiInputs": "NOT_VERIFIED_NO_PRIVATE_COHORT_BINDING",
              "adapterContract": "NOT_VERIFIED_NO_BOUND_ADAPTER",
              "modelDispatchAttempts": 0, "newModelCalls": 0, "clinicalStatus": "UNSCORABLE",
              "blockers": ["P1_CHILD_RUN_NOT_CREATED_PARENT_PRIVATE_RUN_UNAVAILABLE",
                           "AUTHORIZED_ROI_INPUTS_NOT_VERIFIED", "GPU_ADAPTER_NOT_VERIFIED"]}
    write_once(root / "smoke-prerequisites.json", result)
    return {"status": "BLOCKED", "p1ChildRunStatus": result["p1ChildRunStatus"],
            "blockers": result["blockers"]}


def archive(root: Path, allowed_parent: Path = Path("/root/autodl-tmp/aic-p1")) -> dict:
    root = safe_root(root, allowed_parent)
    seal_path = root / "SHA256.json"
    if not seal_path.is_file():
        raise ValueError("GPU_HOST_SEAL_REQUIRED")
    manifest = json.loads(seal_path.read_text(encoding="utf-8"))
    if manifest.get("schema") != "aic-p1-gpu-host-seal-v1":
        raise ValueError("GPU_HOST_SEAL_INVALID")
    if manifest.get("toolSha256") and manifest.get("toolSha256") != sha(Path(__file__).resolve()):
        raise ValueError("GPU_HOST_TOOL_HASH_MISMATCH")
    present = {path.name for path in root.iterdir() if path.is_file() and path.name != "SHA256.json"}
    if set(manifest.get("files", {})) != present or not present <= RECEIPT_FILES:
        raise ValueError("GPU_HOST_SEAL_FILE_SET_MISMATCH")
    if any(sha(root / name) != expected for name, expected in manifest["files"].items()):
        raise ValueError("GPU_HOST_RECEIPT_HASH_MISMATCH")
    target = root.parent / (root.name + "-private.tar.gz")
    receipt_path = root.parent / (root.name + "-archive-receipt.json")
    if target.exists() or receipt_path.exists():
        raise ValueError("GPU_HOST_ARCHIVE_ALREADY_EXISTS")
    with tarfile.open(target, "w:gz") as stream:
        stream.add(root, arcname=root.name)
    target.chmod(0o600)
    receipt = {"schema": "aic-p1-gpu-host-archive-v1", "sha256": sha(target),
               "bytes": target.stat().st_size, "mode": "0600", "publicContents": False,
               "sealSha256": sha(seal_path)}
    write_once(receipt_path, receipt)
    return {"status": "ARCHIVED", "sha256": receipt["sha256"], "bytes": receipt["bytes"]}


def probe(root: Path, run_id: str, parent_run_id: str, parent_binding: str, endpoint_host: str,
          endpoint_port: int, manifest: Path | None, service_log: Path | None,
          allowed_parent: Path = Path("/root/autodl-tmp/aic-p1"),
          expected_model_revision: str | None = None,
          expected_preprocessing: str | None = None,
          parent_hashes: dict | None = None, correction: bool = False) -> dict:
    root = safe_root(root, allowed_parent)
    original_path = root / "gpu-connection.json"
    if correction:
        if not original_path.is_file() or (root / "gpu-connection-correction.json").exists():
            raise ValueError("GPU_HOST_CORRECTION_TARGET_INVALID")
        original_sha = sha(original_path)
    elif root.exists():
        raise ValueError("GPU_HOST_RECEIPT_ALREADY_EXISTS")
    if not correction:
        root.mkdir(parents=True, mode=0o700)
    modules = module_status()
    ports = {str(port): endpoint(port) for port in DEFAULT_PORTS}
    nvidia = command(["nvidia-smi", "--query-gpu=name,driver_version,memory.total", "--format=csv,noheader"])
    listeners = command(["ss", "-lnt"])
    docker = command(["docker", "ps", "--format", "{{.Names}}\\t{{.Image}}\\t{{.Status}}"])
    manifest = manifest_status(manifest)
    blockers = ["DEPLOYMENT_VM_SERVICES_NOT_PRESENT"]
    if nvidia["returnCode"] != 0 or not nvidia["stdout"].strip():
        blockers.append("GPU_RUNTIME_NOT_VERIFIED")
    if not any(value == "TCP_CONNECTED" for value in ports.values()):
        blockers.append("GPU_ENDPOINT_UNAVAILABLE")
    for name, state in modules.items():
        if not state["available"]:
            blockers.append("PYTHON_DEPENDENCY_MISSING:" + name)
    if docker["returnCode"] != 0:
        blockers.append("DOCKER_NOT_AVAILABLE_ON_GPU_HOST")
    components = manifest.get("components", {})
    actual_model_revision = components.get("encoder", {}).get("revision")
    actual_preprocessing = manifest.get("preprocessing") or components.get("encoder", {}).get("preprocessing")
    if not expected_model_revision or actual_model_revision != expected_model_revision:
        blockers.append("MODEL_REVISION_MISMATCH_OR_UNBOUND")
    checkpoints = manifest.get("encoderCheckpoints", {})
    if not checkpoints or any(not item["matchesManifest"] for item in checkpoints.values()):
        blockers.append("ENCODER_CHECKPOINT_HASH_MISMATCH_OR_MISSING")
    if not expected_preprocessing or actual_preprocessing != expected_preprocessing:
        blockers.append("PREPROCESSING_VERSION_MISMATCH_OR_UNBOUND")
    if not any(value == "TCP_CONNECTED" for value in ports.values()):
        blockers.append("GPU_TOKEN_NOT_VERIFIED_ENDPOINT_UNAVAILABLE")
    blockers = sorted(set(blockers))
    connection = {
        "schema": "aic-p1-gpu-connection-v1",
        "runId": run_id,
        "parentRunId": parent_run_id,
        "parentBindingSha256": parent_binding,
        "parentHashes": parent_hashes or {},
        "hostRole": "GPU_HOST_ONLY",
        "endpoint": {"hostSha256": hashlib.sha256(endpoint_host.encode()).hexdigest(), "port": endpoint_port},
        "ssh": {"userId": os.getuid() if hasattr(os, "getuid") else None,
                "hostname": socket.gethostname(), "strictHostKeyChecking": True},
        "gpu": {"nvidiaSmi": nvidia["stdout"].strip(), "commandStatus": nvidia["returnCode"] == 0},
        "services": {"docker": docker["returnCode"] == 0, "listeners": listeners["stdout"].strip(),
                     "ports": ports},
        "modules": modules,
        "manifest": manifest,
        "bindingChecks": {"expectedModelRevision": expected_model_revision,
                          "actualModelRevision": actual_model_revision,
                          "modelRevisionMatches": bool(expected_model_revision and actual_model_revision == expected_model_revision),
                          "expectedPreprocessing": expected_preprocessing,
                          "actualPreprocessing": actual_preprocessing,
                          "preprocessingMatches": bool(expected_preprocessing and actual_preprocessing == expected_preprocessing),
                          "preprocessingStatus": "VERIFIED" if expected_preprocessing and actual_preprocessing == expected_preprocessing else "UNVERIFIED",
                          "gpuTokenStatus": "NOT_VERIFIED_ENDPOINT_UNAVAILABLE" if not any(
                              value == "TCP_CONNECTED" for value in ports.values()) else "REQUIRES_AUTHENTICATED_CHECK"},
        "serviceLog": log_status(service_log),
        "status": "BLOCKED" if blockers else "READY_FOR_SMOKE",
        "blockers": blockers,
        "productionBackup": "NOT_APPLICABLE_GPU_HOST",
        "clinicalStatus": "UNSCORABLE",
        "createdAtEpoch": int(time.time()),
        "toolSha256": sha(Path(__file__).resolve()),
    }
    output_suffix = "-correction" if correction else ""
    if correction:
        connection["supersedesSha256"] = original_sha
    write_once(root / f"gpu-connection{output_suffix}.json", connection)
    write_once(root / f"gpu-probe{output_suffix}.json", {
        "schema": "aic-p1-gpu-host-probe-v1", "runId": run_id, "parentBindingSha256": parent_binding,
        "parentHashes": parent_hashes or {},
        "status": connection["status"], "ports": ports, "blockers": blockers,
        "hostRole": "GPU_HOST_ONLY", "clinicalStatus": "UNSCORABLE",
        **({"supersedesSha256": original_sha} if correction else {}),
    })
    if not (root / "infer-smoke.json").exists():
        write_once(root / "infer-smoke.json", {
        "schema": "aic-p1-infer-smoke-v1", "runId": run_id, "parentBindingSha256": parent_binding,
        "parentHashes": parent_hashes or {},
        "status": "BLOCKED", "executionMode": "REAL_GPU_INFERENCE", "concurrency": 1,
        "timeoutSeconds": 120, "maxAttemptsPerRoi": 2, "dispatchAttempts": 0,
        "newModelCalls": 0, "attempts": [], "blockers": blockers,
        "clinicalStatus": "UNSCORABLE", "clinicalMetrics": None, "technicalOnly": True,
        })
    return {"runId": run_id, "status": connection["status"], "blockers": blockers,
            "hostRole": "GPU_HOST_ONLY", "clinicalStatus": "UNSCORABLE"}


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("operation", choices=("probe", "limitations", "seal", "archive"))
    parser.add_argument("--root", type=Path, required=True)
    parser.add_argument("--run-id")
    parser.add_argument("--parent-run-id")
    parser.add_argument("--parent-binding")
    parser.add_argument("--endpoint-host")
    parser.add_argument("--endpoint-port", type=int)
    parser.add_argument("--manifest", type=Path)
    parser.add_argument("--service-log", type=Path)
    parser.add_argument("--expected-model-revision")
    parser.add_argument("--expected-preprocessing")
    parser.add_argument("--cohort-sha256")
    parser.add_argument("--gallery-sha256")
    parser.add_argument("--candidate-pool-sha256")
    parser.add_argument("--correction", action="store_true")
    args = parser.parse_args()
    if args.operation == "seal":
        print(json.dumps(seal(args.root), sort_keys=True))
        return
    if args.operation == "archive":
        print(json.dumps(archive(args.root), sort_keys=True))
        return
    if args.operation == "limitations":
        print(json.dumps(record_limitations(args.root), sort_keys=True))
        return
    required = ("run_id", "parent_run_id", "parent_binding", "endpoint_host", "endpoint_port",
                "cohort_sha256", "gallery_sha256", "candidate_pool_sha256")
    if any(getattr(args, name) is None for name in required):
        parser.error("probe requires run, parent, endpoint, and parent hash arguments")
    print(json.dumps(probe(args.root, args.run_id, args.parent_run_id, args.parent_binding,
                            args.endpoint_host, args.endpoint_port, args.manifest, args.service_log,
                            expected_model_revision=args.expected_model_revision,
                            expected_preprocessing=args.expected_preprocessing,
                            parent_hashes={"cohortSha256": args.cohort_sha256,
                                           "gallerySha256": args.gallery_sha256,
                                           "candidatePoolSha256": args.candidate_pool_sha256},
                            correction=args.correction),
                     sort_keys=True))


if __name__ == "__main__":
    main()
