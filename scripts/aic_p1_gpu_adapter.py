#!/usr/bin/env python3
"""Private P1 CUDA smoke adapter for the loopback GPU encoder.

The adapter reads only a bounded JSON input and PNG files below its own
directory.  The service token is taken from the runtime environment and is
never accepted as a file, argument, or output field.
"""
from __future__ import annotations

import argparse
import base64
import hashlib
import json
import math
import os
from pathlib import Path
import re
from urllib.error import HTTPError, URLError
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, ProxyHandler, Request, build_opener


MAX_INPUT_BYTES = 64 * 1024
MAX_IMAGE_BYTES = 8 * 1024 * 1024
MAX_IMAGES = 3
VECTOR_DIMENSION = 1024
SHA256 = re.compile(r"^[a-f0-9]{64}$")


class _NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def _loopback_url(url: str) -> str:
    try:
        parts = urlsplit(url)
        allowed = (parts.scheme == "http" and parts.hostname in {"127.0.0.1", "::1"}
                   and parts.port in {8097, 18097, 18199} and parts.path == "/gpu/encode"
                   and not any((parts.username, parts.password, parts.query, parts.fragment)))
    except ValueError:
        allowed = False
    if not allowed:
        raise ValueError("GPU_LOOPBACK_ENDPOINT_REQUIRED")
    return url


def _relative_file(root: Path, value: object, error: str) -> Path:
    if not isinstance(value, str) or not value or Path(value).is_absolute():
        raise ValueError(error)
    path = (root / value).resolve()
    if path == root or not path.is_relative_to(root) or not path.is_file():
        raise ValueError(error)
    return path


def _data_url(path: Path, expected_sha: object) -> str:
    if path.stat().st_size > MAX_IMAGE_BYTES:
        raise ValueError("GPU_SMOKE_IMAGE_TOO_LARGE")
    data = path.read_bytes()
    if not isinstance(expected_sha, str) or not SHA256.fullmatch(expected_sha):
        raise ValueError("GPU_SMOKE_IMAGE_HASH_REQUIRED")
    if hashlib.sha256(data).hexdigest() != expected_sha:
        raise ValueError("GPU_SMOKE_IMAGE_TAMPERED")
    if not data.startswith(b"\x89PNG\r\n\x1a\n"):
        raise ValueError("GPU_SMOKE_PNG_REQUIRED")
    encoded = base64.b64encode(data).decode("ascii")
    return f"data:image/png;base64,{encoded}"


def _load_input(path: Path) -> tuple[dict, list[dict]]:
    if path.stat().st_size > MAX_INPUT_BYTES:
        raise ValueError("GPU_SMOKE_INPUT_TOO_LARGE")
    payload = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(payload, dict):
        raise ValueError("GPU_SMOKE_INPUT_INVALID")
    for field in ("sourceSha256", "modelRevision", "preprocessing"):
        if not isinstance(payload.get(field), str) or not payload[field]:
            raise ValueError("GPU_SMOKE_INPUT_BINDING_MISSING")
    if not SHA256.fullmatch(payload["sourceSha256"]):
        raise ValueError("GPU_SMOKE_SOURCE_HASH_INVALID")
    rows = payload.get("images")
    if not isinstance(rows, list) or not 1 <= len(rows) <= MAX_IMAGES:
        raise ValueError("GPU_SMOKE_IMAGE_SET_INVALID")
    images = []
    for row in rows:
        if not isinstance(row, dict):
            raise ValueError("GPU_SMOKE_IMAGE_SET_INVALID")
        tight = _relative_file(path.parent, row.get("tight"), "GPU_SMOKE_IMAGE_PATH_INVALID")
        context = _relative_file(path.parent, row.get("context"), "GPU_SMOKE_IMAGE_PATH_INVALID")
        images.append({"tight": _data_url(tight, row.get("tightSha256")),
                       "context": _data_url(context, row.get("contextSha256"))})
    return payload, images


def _request(url: str, token: str, images: list[dict]) -> dict:
    request = Request(
        _loopback_url(url),
        data=json.dumps({"queries": [{"images": images}]}).encode("utf-8"),
        headers={"Content-Type": "application/json", "Authorization": f"Bearer {token}"},
        method="POST",
    )
    try:
        # Environment proxy settings and HTTP redirects must not forward private images or credentials.
        opener = build_opener(ProxyHandler({}), _NoRedirect())
        with opener.open(request, timeout=120) as response:
            return json.loads(response.read().decode("utf-8"))
    except (HTTPError, URLError, TimeoutError, json.JSONDecodeError):
        raise ValueError("GPU_ENCODER_REQUEST_FAILED") from None


def run(input_path: Path, output_path: Path, url: str | None = None) -> dict:
    token = os.environ.get("LESION_SERVICE_TOKEN")
    if not token or len(token) < 32:
        raise ValueError("GPU_RUNTIME_TOKEN_MISSING")
    input_path = input_path.resolve()
    payload, images = _load_input(input_path)
    endpoint = url or os.environ.get("AIC_P1_GPU_URL", "http://127.0.0.1:8097/gpu/encode")
    response = _request(endpoint, token, images)
    vectors = response.get("vectors") if isinstance(response, dict) else None
    if not isinstance(vectors, list) or len(vectors) != 1:
        raise ValueError("INFERENCE_OUTPUT_INVALID")
    vector = vectors[0]
    if not isinstance(vector, list) or len(vector) != VECTOR_DIMENSION:
        raise ValueError("INFERENCE_OUTPUT_INVALID")
    if any(type(value) not in (int, float) or not math.isfinite(value) for value in vector):
        raise ValueError("INFERENCE_OUTPUT_INVALID")
    if not any(value != 0 for value in vector):
        raise ValueError("INFERENCE_OUTPUT_INVALID")
    if response.get("encoderVersion") != payload["modelRevision"]:
        raise ValueError("GPU_MODEL_REVISION_MISMATCH")
    if response.get("pipeline") != payload["preprocessing"]:
        raise ValueError("GPU_PREPROCESSING_MISMATCH")
    if (response.get("device") != "cuda"
            or response.get("executionMode") != "REAL_GPU_INFERENCE"
            or type(response.get("modelCallCount")) is not int
            or response["modelCallCount"] != 1):
        raise ValueError("GPU_RUNTIME_ATTESTATION_MISSING")
    evidence = response.get("cudaEvidence", {})
    if urlsplit(endpoint).port == 18199:
        pairs = [[i["tightSha256"], i["contextSha256"]] for i in payload["images"]]
        signature = hashlib.sha256(json.dumps(pairs, sort_keys=True, separators=(",", ":"), ensure_ascii=False).encode()).hexdigest()
        if (response.get("runtimeEvidenceContract") != "aic-p1-cuda-runtime-v1"
                or evidence.get("modelParameterDevice") != "cuda"
                or type(evidence.get("cudaForwardCalls")) is not int
                or evidence["cudaForwardCalls"] < 1 or evidence.get("inputSetSha256") != signature):
            raise ValueError("GPU_CUDA_FORWARD_EVIDENCE_INVALID")
    result = {
        "executionMode": response["executionMode"],
        "device": response["device"],
        "modelCallCount": response["modelCallCount"],
        "modelRevision": payload["modelRevision"],
        "preprocessing": payload["preprocessing"],
        "sourceSha256": payload["sourceSha256"],
        "vector": vector,
    }
    if evidence:
        result["cudaEvidence"] = evidence
    output_path.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
    output_path.write_text(json.dumps(result, ensure_ascii=True, separators=(",", ":")), encoding="utf-8")
    output_path.chmod(0o600)
    return result


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--input", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--url")
    args = parser.parse_args()
    run(args.input, args.output, args.url)


if __name__ == "__main__":
    main()
