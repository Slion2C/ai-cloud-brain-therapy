#!/usr/bin/env python3
"""Temporary, loopback-only P1 encoder; never changes the production GPU app."""
from __future__ import annotations

import argparse
import base64
import hashlib
import hmac
import json
import os
import signal
import socket
import subprocess
from pathlib import Path
import sys
import threading
import time
import uuid

from aic_p0.core import digest, file_sha, now, read, within, write


class CudaWitness:
    """Observe CUDA tensors in real module forwards, without retaining tensor data."""

    def __init__(self, torch, model):
        self.torch, self.model = torch, model
        self.handles, self.calls = [], 0

    def tensors(self, value):
        if isinstance(value, self.torch.Tensor):
            yield value
        elif isinstance(value, dict):
            for item in value.values():
                yield from self.tensors(item)
        elif isinstance(value, (tuple, list)):
            for item in value:
                yield from self.tensors(item)

    def observe(self, module, inputs, outputs):
        if (any(t.device.type == "cuda" for t in self.tensors(inputs))
                and any(t.device.type == "cuda" for t in self.tensors(outputs))):
            self.calls += 1

    def __enter__(self):
        if not self.torch.cuda.is_available():
            raise ValueError("CUDA_REQUIRED")
        devices = {p.device.type for p in self.model.parameters()}
        if devices != {"cuda"}:
            raise ValueError("MODEL_NOT_ON_CUDA")
        self.torch.cuda.synchronize()
        self.started = time.monotonic()
        self.handles = [m.register_forward_hook(self.observe) for m in self.model.modules()]
        return self

    def __exit__(self, *exc):
        for handle in self.handles:
            handle.remove()
        self.torch.cuda.synchronize()
        self.seconds = time.monotonic() - self.started

    def evidence(self):
        if not self.calls:
            raise ValueError("NO_CUDA_FORWARD_OBSERVED")
        return {"device": "cuda", "cudaForwardCalls": self.calls,
                "modelParameterDevice": "cuda", "synchronizedSeconds": self.seconds,
                "gpuName": self.torch.cuda.get_device_name(0),
                "torchVersion": str(self.torch.__version__), "cudaVersion": self.torch.version.cuda,
                "allocatedBytes": self.torch.cuda.memory_allocated()}


def bind_index(run, cohort, index_path, gallery_path):
    import faiss
    import numpy as np

    gallery = read(gallery_path)
    keys = ("caseId", "subjectId", "evidenceId")
    if ([[r[k] for k in keys] for r in gallery["records"]]
            != [[r[k] for k in keys] for r in cohort["gallery"]]):
        raise ValueError("RESEARCH_INDEX_ROW_MAPPING_MISMATCH")
    if (gallery["pipeline"] != run["versions"]["preprocessing"]
            or gallery["modelRevisions"]["encoder"] != run["versions"]["models"]["encoder"]):
        raise ValueError("RESEARCH_INDEX_VERSION_MISMATCH")
    index = faiss.deserialize_index(np.frombuffer(Path(index_path).read_bytes(), dtype=np.uint8))
    if index.d != 1024 or index.ntotal != len(cohort["gallery"]):
        raise ValueError("RESEARCH_INDEX_SHAPE_MISMATCH")
    if not np.isfinite(index.reconstruct_n(0, index.ntotal)).all():
        raise ValueError("RESEARCH_INDEX_NONFINITE")
    return {"researchIndexSha256": file_sha(index_path), "researchGalleryFileSha256": file_sha(gallery_path),
            "gallerySha256": run["gallerySha256"], "rows": index.ntotal, "dimension": index.d,
            "scope": "RESEARCH_READ_ONLY", "productionIndexChanged": False}


def image_signature(images):
    if not isinstance(images, list) or not 1 <= len(images) <= 3:
        raise ValueError("INVALID_REPRESENTATIVE_IMAGES")
    pairs = []
    for image in images:
        pair = []
        for scale in ("tight", "context"):
            value = image[scale]
            if not isinstance(value, str) or not value.startswith("data:image/png;base64,") or len(value) > 12 * 1024 * 1024:
                raise ValueError("INVALID_PNG_INPUT")
            data = base64.b64decode(value.split(",", 1)[1], validate=True)
            if not data.startswith(b"\x89PNG\r\n\x1a\n"):
                raise ValueError("INVALID_PNG_INPUT")
            pair.append(hashlib.sha256(data).hexdigest())
        pairs.append(pair)
    return digest(pairs)


def create_app(root, input_root, index_path, gallery_path, token):
    import numpy as np
    import torch
    from fastapi import FastAPI, Header, HTTPException, Depends
    from lesion.models import ImageEncoder, manifest, verify_weights
    from lesion.algorithms import PIPELINE_VERSION, fuse
    from aic_p1.workflow import load
    from aic_p1.adapter import validate

    root, input_root = Path(root), Path(input_root)
    run, cohort = load(root / "run")
    descriptor = input_root / "batch-inputs.json"
    if descriptor.exists():
        from aic_p1.batch import validate as validate_batch
        validate_batch(root / "run", descriptor)
    else:
        descriptor = input_root / "adapter.json"
        validate(descriptor, root / "run")
    cfg = manifest()["encoder"]
    verify_weights(cfg)
    if cfg["revision"] != run["versions"]["models"]["encoder"]:
        raise ValueError("MODEL_REVISION_MISMATCH")
    if PIPELINE_VERSION != run["versions"]["preprocessing"]:
        raise ValueError("SERVICE_PREPROCESSING_MISMATCH")
    if cfg.get("adapterPath") or os.environ.get("LESION_ENCODER_ADAPTER"):
        raise ValueError("BASE_ENCODER_REQUIRED_FOR_FROZEN_SMOKE")
    if not torch.cuda.is_available():
        raise ValueError("CUDA_REQUIRED")
    config = read(descriptor)
    allowed = set()
    for roi in config["rois"]:
        payload = read(within(input_root, roi["input"]))
        allowed.add(digest([[i["tightSha256"], i["contextSha256"]] for i in payload["images"]]))
    binding = bind_index(run, cohort, index_path, gallery_path)
    write(root / "research-index-binding.json", {"runId": run["runId"], "bindingSha256": run["bindingSha256"], **binding}, immutable=True)
    model_manifest = Path(os.environ["LESION_MODEL_MANIFEST"])
    model_hashes = {digest(str(model_manifest)): file_sha(model_manifest)}
    for relative in cfg["sha256"]:
        path = within(Path(cfg["directory"]), relative)
        model_hashes[digest(str(path))] = file_sha(path)
    health = {"runtimeEvidenceContract": "aic-p1-cuda-runtime-v1", "executionMode": "REAL_GPU_INFERENCE",
              "runtimeAvailable": True, "encodeEnabled": True, "weightsVerified": True,
              "modelRevision": cfg["revision"], "pipeline": run["versions"]["preprocessing"],
              "manifestSha256": file_sha(model_manifest), "activeAssets": model_hashes,
              "modelFiles": sum(Path(p).suffix in {".pt", ".pth", ".safetensors"} for p in cfg["sha256"]),
              "runId": run["runId"], "bindingSha256": run["bindingSha256"],
              "researchIndexBinding": binding, "serviceToolSha256": file_sha(Path(__file__))}
    lock = threading.Lock()
    attempts = {signature: 0 for signature in allowed}
    app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)

    def authorized(authorization: str | None = Header(default=None)):
        if not hmac.compare_digest(authorization or "", "Bearer " + token):
            raise HTTPException(401, "AUTHENTICATION_REQUIRED")

    @app.get("/health", dependencies=[Depends(authorized)])
    def get_health():
        if (file_sha(index_path) != binding["researchIndexSha256"]
                or file_sha(gallery_path) != binding["researchGalleryFileSha256"]):
            raise HTTPException(503, "RESEARCH_INDEX_CHANGED")
        return health

    @app.post("/gpu/encode", dependencies=[Depends(authorized)])
    def encode(body: dict):
        queries = body.get("queries")
        if not isinstance(queries, list) or len(queries) != 1:
            raise HTTPException(400, "ONE_ROI_REQUIRED")
        try:
            images = queries[0]["images"]
            signature = image_signature(images)
        except (ValueError, KeyError, TypeError):
            raise HTTPException(400, "INVALID_AUTHORIZED_INPUT") from None
        if signature not in allowed:
            raise HTTPException(403, "INPUT_OUTSIDE_FROZEN_ROIS")
        if not lock.acquire(blocking=False):
            raise HTTPException(429, "RESEARCH_GPU_BUSY")
        request_id = uuid.uuid4().hex
        record = root / "research-requests" / (request_id + ".json")
        receipt = {"requestId": request_id, "createdAt": now(), "bindingSha256": run["bindingSha256"],
                   "inputSetSha256": signature, "status": "DISPATCHED_OUTCOME_UNKNOWN", "modelCallCount": None}
        try:
            if attempts[signature] >= 2:
                raise HTTPException(429, "ROI_ATTEMPT_LIMIT_REACHED")
            attempts[signature] += 1
            write(record, receipt, immutable=True)
            stage = "MODEL_LOAD"
            with ImageEncoder() as encoder:
                stage = "CUDA_ENCODING"
                with CudaWitness(torch, encoder.model.model) as witness:
                    vector = np.asarray(fuse(encoder.encode([i["tight"] for i in images]),
                                             encoder.encode([i["context"] for i in images]))).reshape(-1)
                evidence = witness.evidence()
            stage = "OUTPUT_VALIDATION"
            if vector.shape != (1024,) or not np.isfinite(vector).all() or not np.any(vector):
                raise ValueError("INVALID_VECTOR")
            evidence.update(requestId=request_id, inputSetSha256=signature, serviceToolSha256=health["serviceToolSha256"])
            write(record, {**receipt, "status": "SUCCEEDED", "modelCallCount": 1, "cudaEvidence": evidence})
            return {"vectors": [vector.tolist()], "encoderVersion": encoder.version,
                    "pipeline": health["pipeline"], "device": evidence["device"],
                    "executionMode": "REAL_GPU_INFERENCE", "modelCallCount": 1,
                    "runtimeEvidenceContract": health["runtimeEvidenceContract"], "cudaEvidence": evidence}
        except HTTPException:
            raise
        except Exception as error:
            write(record, {**receipt, "status": "FAILED", "modelCallCount": None,
                           "errorType": type(error).__name__, "errorStage": locals().get("stage", "DISPATCH")})
            raise HTTPException(503, "RESEARCH_CUDA_ENCODING_FAILED") from None
        finally:
            lock.release()

    return app


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=("serve", "start", "stop"))
    parser.add_argument("--root", type=Path, required=True)
    parser.add_argument("--service-source", type=Path)
    parser.add_argument("--service-pid", type=int)
    parser.add_argument("--index", type=Path)
    parser.add_argument("--gallery", type=Path)
    parser.add_argument("--port", type=int, choices=(8098, 8099), default=8098)
    args = parser.parse_args()
    receipt_path = args.root / "research-service.json"
    if args.command == "stop":
        receipt = read(receipt_path)
        process = Path(f"/proc/{receipt['pid']}")
        if process.exists():
            ticks = process.joinpath("stat").read_text().split(") ", 1)[1].split()[19]
            command = process.joinpath("cmdline").read_bytes().split(b"\0")
            if ticks != receipt["startTicks"] or str(Path(__file__).resolve()).encode() not in command or b"serve" not in command:
                raise ValueError("RESEARCH_PROCESS_IDENTITY_CHANGED")
            os.kill(receipt["pid"], signal.SIGTERM)
            for _ in range(100):
                try:
                    if process.joinpath("stat").read_text().split(") ", 1)[1].split()[0] == "Z":
                        break
                except FileNotFoundError:
                    break
                time.sleep(0.1)
            else:
                raise ValueError("RESEARCH_SERVICE_STOP_TIMEOUT")
        write(args.root / "research-service-stopped.json", {"status": "STOPPED", "pid": receipt["pid"], "createdAt": now()}, immutable=True)
        return
    if args.service_pid is None:
        matches = []
        for process in Path("/proc").iterdir():
            if not process.name.isdigit():
                continue
            try:
                command = (process / "cmdline").read_bytes().split(b"\0")
                if b"lesion.app:app" in command and b"8097" in command:
                    matches.append(int(process.name))
            except OSError:
                pass
        if len(matches) != 1:
            raise ValueError("ORIGINAL_GPU_SERVICE_NOT_IDENTIFIED")
        args.service_pid = matches[0]
    if not all((args.service_source, args.index, args.gallery)):
        parser.error("service-source, index and gallery required")
    if args.command == "start":
        if receipt_path.exists():
            raise ValueError("RESEARCH_SERVICE_ALREADY_DISPATCHED")
        with socket.socket() as listener:
            listener.bind(("127.0.0.1", args.port))
        command = [sys.executable, str(Path(__file__).resolve()), "serve", "--root", str(args.root),
                   "--service-source", str(args.service_source), "--service-pid", str(args.service_pid),
                   "--index", str(args.index), "--gallery", str(args.gallery), "--port", str(args.port)]
        log = args.root / "research-service.log"
        with log.open("xb") as stream:
            log.chmod(0o600)
            child = subprocess.Popen(command, stdin=subprocess.DEVNULL, stdout=stream, stderr=stream, start_new_session=True)
        ticks = Path(f"/proc/{child.pid}/stat").read_text().split(") ", 1)[1].split()[19]
        write(receipt_path, {"pid": child.pid, "startTicks": ticks, "createdAt": now(),
                             "toolSha256": file_sha(Path(__file__)), "port": args.port}, immutable=True)
        print(json.dumps({"status": "RESEARCH_SERVICE_STARTING", "pid": child.pid}))
        return
    # Read only the running service's environment in memory. Never serialize it.
    env = dict(v.split(b"=", 1) for v in Path(f"/proc/{args.service_pid}/environ").read_bytes().split(b"\0") if b"=" in v)
    for name in ("LESION_SERVICE_TOKEN", "LESION_MODEL_MANIFEST", "LESION_DATA_DIR", "LESION_ENCODER_ADAPTER"):
        if name.encode() in env:
            os.environ[name] = env[name.encode()].decode()
    token = os.environ.get("LESION_SERVICE_TOKEN", "")
    if len(token) < 32:
        raise ValueError("RUNTIME_TOKEN_REQUIRED")
    sys.dont_write_bytecode = True
    sys.path.insert(0, str(args.service_source))
    app = create_app(args.root, args.root / "input", args.index, args.gallery, token)
    import uvicorn
    uvicorn.run(app, host="127.0.0.1", port=args.port, access_log=False)


if __name__ == "__main__":
    main()
