import base64
import io
import json
import os
import re
import secrets
import shutil
import tempfile
import threading
import time
from contextlib import contextmanager
from pathlib import Path
from urllib.parse import quote

import httpx
import numpy as np
from fastapi import FastAPI, Depends, File, HTTPException, UploadFile
from fastapi.responses import JSONResponse
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from PIL import Image
from pydantic import BaseModel, Field

from .algorithms import crops, png_url, window, validate_box, PIPELINE_VERSION
from .dicom import import_batch, MAX_UPLOAD

ROOT = Path(os.getenv("LESION_DATA_DIR", "./data")).resolve()
ROLE = os.getenv("LESION_ROLE", "gateway")
ROOT.mkdir(parents=True, exist_ok=True)
CORPUS_ROOT = Path(os.getenv("LESION_CORPUS_DIR", str(ROOT / "corpus"))).resolve()
SOURCE_DATA_ROOT = Path(os.getenv("LESION_SOURCE_DATA_DIR", "")).resolve() if os.getenv("LESION_SOURCE_DATA_DIR", "").strip() else None
LIBRARY_URL = os.getenv("LESION_LIBRARY_URL", "").rstrip("/")
LIBRARY_TOKEN = os.getenv("LESION_LIBRARY_TOKEN", "")
LIBRARY_REQUIRED = os.getenv("LESION_LIBRARY_REQUIRED", "false").lower() in {"1", "true", "yes", "on"}
app = FastAPI(title="Chest CT lesion service", docs_url=None, redoc_url=None)
security = HTTPBearer()
gpu_lock = threading.Lock()
local_inference_lock = threading.Lock()


def authorized(auth: HTTPAuthorizationCredentials = Depends(security)):
    token = os.getenv("LESION_SERVICE_TOKEN", "")
    if len(token) < 32 or not secrets.compare_digest(auth.credentials, token):
        raise HTTPException(401, "服务认证失败")


def role(expected):
    if ROLE != expected:
        raise HTTPException(404, "此节点不提供该能力")


@app.exception_handler(ValueError)
async def invalid(_, exc):
    return JSONResponse(status_code=422, content={"detail": str(exc)})


@app.exception_handler(httpx.HTTPError)
async def upstream(_, exc):
    return JSONResponse(status_code=503, content={"detail": "GPU 服务连接失败或超时，未生成模拟结果"})


def series_path(batch, series):
    if not re.fullmatch(r"[a-f0-9]{32}", batch) or not re.fullmatch(r"[a-f0-9]{32}", series):
        raise ValueError("序列标识无效")
    path = ROOT / "dicom" / batch / series
    if not (path / "metadata.json").is_file():
        raise ValueError("序列资料不存在")
    return path


def load_series(batch, series):
    path = series_path(batch, series)
    return np.load(path/"volume.npy", mmap_mode="r", allow_pickle=False), json.loads((path/"metadata.json").read_text(encoding="utf-8"))


def remote(path, *, data=None, files=None):
    url = os.getenv("LESION_GPU_URL", "").rstrip("/")
    token = os.getenv("LESION_GPU_TOKEN", "")
    if not url or len(token) < 32:
        raise ValueError("未配置 GPU 工作节点，不能执行模型推理")
    if not url.startswith("https://") and not url.startswith(("http://127.0.0.1:", "http://localhost:", "http://host.docker.internal:")):
        raise ValueError("远端 GPU 必须使用 HTTPS 或本地 SSH 隧道")
    # Environment proxies must not intercept the controlled SSH tunnel.
    response = httpx.post(url+path, json=data if files is None else None, files=files,
                         headers={"Authorization": f"Bearer {token}"},
                         timeout=httpx.Timeout(900, connect=10), trust_env=False)
    if response.status_code >= 400:
        detail = response.json().get("detail", "GPU 模型调用失败") if "application/json" in response.headers.get("content-type", "") else "GPU 模型调用失败"
        raise ValueError(str(detail)[:500])
    return response.json()


def library_get(path):
    """Read one allowlisted evidence resource; this endpoint never accepts a file path."""
    if not LIBRARY_URL or len(LIBRARY_TOKEN) < 32:
        raise ValueError("未配置远程影像库访问令牌")
    if not LIBRARY_URL.startswith("https://") and not LIBRARY_URL.startswith((
            "http://127.0.0.1:", "http://localhost:", "http://host.docker.internal:")):
        raise ValueError("远程影像库必须使用 HTTPS 或本地 SSH 隧道")
    response = httpx.get(LIBRARY_URL + path,
                         headers={"Authorization": f"Bearer {LIBRARY_TOKEN}"},
                         timeout=httpx.Timeout(30, connect=10), trust_env=False)
    if response.status_code >= 400:
        detail = response.json().get("detail", "远程影像库读取失败") if "application/json" in response.headers.get("content-type", "") else "远程影像库读取失败"
        raise ValueError(str(detail)[:500])
    return response.json()


EVIDENCE_REPORTS = {
    "freeze": "public-evidence-freeze-report.json",
    "overlap": "training-overlap-report.json",
    "simulated": "ai-simulated-review-report.json",
    "checksums": "checksums.json",
}


def _evaluation_evidence() -> dict:
    """Read the read-only evidence bundle and return an aggregate summary only.
    Never exposes patient IDs, source paths, prompts or secrets.
    /evidence is the read-only mount of the sync package's artifacts/aic-evaluation."""
    evidence_dir = Path(os.getenv("AIC_EVIDENCE_DIR", "/evidence"))
    result: dict = {"mounted": evidence_dir.is_dir(), "checksumsPresent": False}
    if not result["mounted"]:
        return result

    def read_json(name: str):
        path = evidence_dir / name
        try:
            return json.loads(path.read_text(encoding="utf-8")) if path.is_file() else None
        except (OSError, ValueError):
            return None

    freeze = read_json(EVIDENCE_REPORTS["freeze"])
    overlap = read_json(EVIDENCE_REPORTS["overlap"])
    simulated = read_json(EVIDENCE_REPORTS["simulated"])
    checksums = read_json(EVIDENCE_REPORTS["checksums"])

    if freeze:
        result["freezeName"] = freeze.get("freezeName") or freeze.get("freeze_name")
        training_overlap = freeze.get("trainingOverlap") or {}
        result["trainingOverlapStatus"] = training_overlap.get("status")
        result["clinicalScorable"] = training_overlap.get("clinicalScorable")
    if overlap:
        # The freeze report may deliberately say UNKNOWN when no local cohort
        # manifest was supplied. In that case the independently generated
        # overlap audit is the authoritative status for the evidence bundle.
        freeze_status = result.get("trainingOverlapStatus")
        if not freeze_status or freeze_status == "UNKNOWN":
            result["trainingOverlapStatus"] = overlap.get("status")
        result["trainingTestIndependence"] = overlap.get("testIndependence")
    if simulated:
        result["simulatedReviewStatus"] = simulated.get("status")
        result["humanReviewed"] = simulated.get("humanReviewed")
    result["checksumsPresent"] = bool(checksums and isinstance(checksums.get("files"), dict))
    return result


@app.get("/health", dependencies=[Depends(authorized)])
def health():
    source_inventory = {}
    if SOURCE_DATA_ROOT and SOURCE_DATA_ROOT.is_dir():
        for name, relative in {
            "lidcCt": "lidc-idri-ct-300/provenance.json",
            "lidcAnnotations": "lidc-idri-annotations-300/provenance.json",
            "physionet": "physionet/selected-provenance.json",
        }.items():
            path = SOURCE_DATA_ROOT / relative
            if path.is_file():
                try:
                    payload = json.loads(path.read_text(encoding="utf-8"))
                    summary = payload.get("summary", payload)
                    inventory = {
                        key: summary[key] for key in (
                            "patients", "completePatients", "actualBytes", "actualGiB",
                            "selectedPatients", "annotationObjects", "bytes", "gigabytes",
                        ) if key in summary
                    }
                    if name == "physionet":
                        inventory["fileCount"] = len(payload.get("files", []))
                        inventory["sourceNames"] = [item.get("name") for item in payload.get("sources", [])]
                    source_inventory[name] = inventory
                except (OSError, ValueError, TypeError):
                    source_inventory[name] = {"status": "PROVENANCE_UNREADABLE"}
    return {"role": ROLE, "pipeline": PIPELINE_VERSION,
            "gpuConfigured": bool(os.getenv("LESION_GPU_URL")),
            "retrievalExecutionLocation": "LOCAL",
            "retrievalConfigured": Path(os.getenv("LESION_MODEL_MANIFEST", "/models/manifest.json")).is_file() and CORPUS_ROOT.is_dir(),
            "imageLibraryConfigured": bool(LIBRARY_URL and len(LIBRARY_TOKEN) >= 32),
            "modelManifestConfigured": Path(os.getenv("LESION_MODEL_MANIFEST", "/models/manifest.json")).is_file(),
            "sourceDataConfigured": bool(source_inventory),
            "sourceDataInventory": source_inventory,
            "evaluationEvidence": _evaluation_evidence()}


@app.post("/dicom/import", dependencies=[Depends(authorized)])
def upload(files: list[UploadFile] = File(...)):
    role("gateway")
    started = time.monotonic()
    if not files or len(files) > 2000:
        raise ValueError("请选择 1–2000 个 DICOM 文件或 ZIP")
    with tempfile.TemporaryDirectory(dir=ROOT) as staging:
        paths, size = [], 0
        for i, file in enumerate(files):
            path = Path(staging)/str(i)
            with path.open("wb") as output:
                while chunk := file.file.read(1024*1024):
                    size += len(chunk)
                    if size > MAX_UPLOAD:
                        raise ValueError("单批上传不能超过 2GB")
                    output.write(chunk)
            paths.append(path)
        result = import_batch(paths, ROOT/"dicom")
        result["timings"] = {"uploadAndPreprocessingSeconds": time.monotonic()-started}
        return result


@app.get("/dicom/{batch}/{series}/slices/{index}", dependencies=[Depends(authorized)])
def preview(batch: str, series: str, index: int, width: float = 1500, center: float = -600):
    role("gateway")
    volume, meta = load_series(batch, series)
    if not 0 <= index < volume.shape[2]:
        raise ValueError("切片序号超出范围")
    return {"dataUrl": png_url(Image.fromarray(window(volume[:, :, index], width, center).T)),
            "index": index, "shape": meta["shape"], "orientation": meta["orientation"]}


class SeriesInput(BaseModel):
    batchId: str
    seriesId: str
    pixelsReviewed: bool


@app.post("/detect", dependencies=[Depends(authorized)])
def detect_series(body: SeriesInput):
    role("gateway")
    started = time.monotonic()
    if not body.pixelsReviewed:
        raise ValueError("请核对所有切片的烧录身份信息；不能只依赖 DICOM 标签")
    volume, meta = load_series(body.batchId, body.seriesId)
    # Only voxel intensities and geometry leave the local gateway, no IDs, dates or filenames.
    with tempfile.TemporaryFile() as payload:
        np.savez_compressed(payload, volume=volume, affine=np.asarray(meta["affineLps"]))
        payload.seek(0)
        result = remote("/gpu/detect", files={"volume": ("volume.npz", payload, "application/octet-stream")})
    encoded = result.pop("regionLabels", None)
    target = series_path(body.batchId, body.seriesId)/"regions.npz"
    if encoded:
        np.savez_compressed(target, labels=unpack_labels(encoded, volume.shape))
    elif target.exists():
        target.unlink()   # never pair a new detection with a stale segmentation
    result.setdefault("timings", {})["transferAndDetectionSeconds"] = time.monotonic()-started
    return result


class RetrievalInput(SeriesInput):
    lesions: list[dict] = Field(max_length=300)
    excludedSubjects: list[str] = Field(default_factory=list, max_length=100)


@contextmanager
def local_inference():
    if not local_inference_lock.acquire(blocking=False):
        raise HTTPException(429, "本地检索模型正在处理其他任务，请稍后重试")
    try:
        yield
    finally:
        local_inference_lock.release()


def encode_queries_locally(queries):
    from .models import ImageEncoder
    vectors, baseline_vectors = [], []
    encoder_version = None
    with ImageEncoder() as encoder:
        encoder_version = encoder.version
        for query in queries:
            rows = query["images"]
            if not 1 <= len(rows) <= 3:
                raise ValueError("病灶代表图数量无效")
            baseline, adapted = encoder.encode_lesion_pair(rows)
            baseline_vectors.append(baseline.tolist())
            vectors.append(adapted.tolist())
    return vectors, baseline_vectors, encoder_version


def attach_library_images(result):
    """Hydrate only returned matches; the local index contains metadata and vectors, not ROI files."""
    for match in result.get("matches", []):
        for case in match.get("cases", []):
            evidence_id = case.get("evidenceId")
            if not evidence_id:
                raise ValueError("检索结果缺少证据 ID")
            if LIBRARY_URL:
                payload = library_get(f"/library/evidence/{quote(evidence_id, safe='')}")
                case["roiImage"] = payload.get("roiImage", "")
                case["imageSource"] = "REMOTE_LIBRARY"
                if not case["roiImage"] and LIBRARY_REQUIRED:
                    raise ValueError("远程影像库未返回对应病灶图像")
            else:
                case["roiImage"] = case.get("roiImage", "")
                case["imageSource"] = "LOCAL_SNAPSHOT" if case["roiImage"] else "UNAVAILABLE"
            if LIBRARY_REQUIRED and not case["roiImage"]:
                raise ValueError("匹配证据缺少病灶图像，不能提交医生复核")
    return result


@app.post("/retrieve", dependencies=[Depends(authorized)])
def retrieve(body: RetrievalInput):
    role("gateway")
    started = time.monotonic()
    if not body.pixelsReviewed:
        raise ValueError("像素身份信息尚未核对")
    volume, meta = load_series(body.batchId, body.seriesId)
    images, queries = [], []
    for lesion in body.lesions:
        validate_box(lesion["box"], volume.shape)
        rows = crops(volume, lesion["box"], meta["spacing"])
        images.append({"lesionId": lesion["lesionId"], "representatives": rows})
        queries.append({"lesionId": lesion["lesionId"], "images": [{"tight": r["tight"], "context": r["context"]} for r in rows]})
    if not queries:
        return {"status": "NO_LESIONS", "snapshot": None, "matches": [], "images": [], "caseRanking": [],
                "retrievalExecutionLocation": "LOCAL"}
    # Retrieval is deliberately local. The remote node is only an image library
    # (and remains the optional detector endpoint used by /detect).
    with local_inference():
        encoded = encode_queries_locally(queries)
        if len(encoded) == 2:
            vectors, encoder_version = encoded
            baseline_vectors = None
        else:
            vectors, baseline_vectors, encoder_version = encoded
        encoded_at = time.monotonic()
        from .corpus import Corpus
        if baseline_vectors is None:
            result = Corpus(CORPUS_ROOT).search(body.lesions, vectors, encoder_version, body.excludedSubjects)
        else:
            result = Corpus(CORPUS_ROOT).search(body.lesions, vectors, encoder_version, body.excludedSubjects,
                                                 baseline_vectors=baseline_vectors)
    retrieval_finished_at = time.monotonic()
    library_started = retrieval_finished_at
    result = attach_library_images(result)
    library_finished_at = time.monotonic()
    result["images"] = images
    result["retrievalExecutionLocation"] = "LOCAL"
    result["retrievalEncoderVersion"] = encoder_version
    result.setdefault("timings", {}).update(encodingAndTransferSeconds=encoded_at-started,
                                           retrievalAndTransferSeconds=retrieval_finished_at-encoded_at,
                                           remoteImageLibrarySeconds=library_finished_at-library_started)
    return result


class EvidenceInput(BaseModel):
    ids: list[str] = Field(max_length=900)


@app.post("/evidence/validate", dependencies=[Depends(authorized)])
def validate_evidence(body: EvidenceInput):
    if not body.ids:
        return {"valid": True}
    from .corpus import Corpus
    return {"valid": Corpus(CORPUS_ROOT).valid(body.ids)}


@app.get("/library/evidence/{evidence_id}", dependencies=[Depends(authorized)])
def library_evidence(evidence_id: str):
    role("library")
    if not re.fullmatch(r"[A-Za-z0-9._:-]{1,200}", evidence_id):
        raise ValueError("证据标识无效")
    from .corpus import Corpus
    image = Corpus(CORPUS_ROOT).evidence_image(evidence_id)
    if image is None:
        raise HTTPException(404, "证据图像不存在或已撤销")
    return {"evidenceId": evidence_id, "roiImage": image, "source": "REMOTE_LIBRARY"}


@contextmanager
def single_gpu():
    role("gpu")
    if not gpu_lock.acquire(blocking=False):
        raise HTTPException(429, "GPU 正在处理其他任务，请稍后重试")
    try:
        yield
    finally:
        gpu_lock.release()


def pack_labels(labels):
    stream = io.BytesIO()
    np.savez_compressed(stream, labels=labels)
    return base64.b64encode(stream.getvalue()).decode()


def unpack_labels(encoded, shape):
    with np.load(io.BytesIO(base64.b64decode(encoded, validate=True)), allow_pickle=False) as data:
        labels = data["labels"]
    if labels.dtype != np.uint8 or tuple(labels.shape) != tuple(shape):
        raise ValueError("区域标签图与体数据不一致")
    return labels


@app.post("/gpu/detect", dependencies=[Depends(authorized)])
def gpu_detect(volume: UploadFile = File(...)):
    with single_gpu():
        started = time.monotonic()
        from .models import detect_chest
        with np.load(volume.file, allow_pickle=False) as data:
            array, affine = data["volume"], data["affine"]
            if array.ndim != 3 or array.size > 512*512*2000 or affine.shape != (4, 4) or not np.isfinite(affine).all():
                raise ValueError("体数据形状或空间坐标无效")
            result, labels = detect_chest(array, affine)
            # Derived label map only; it contains no identifiers and returns to the local gateway.
            result["regionLabels"] = None if labels is None else pack_labels(labels)
            result.setdefault("timings", {})["detectionSeconds"] = time.monotonic()-started
            return result


class EncodeInput(BaseModel):
    queries: list[dict] = Field(min_length=1, max_length=8)


@app.post("/gpu/encode", dependencies=[Depends(authorized)])
def gpu_encode(body: EncodeInput):
    if os.getenv("LESION_ALLOW_REMOTE_RETRIEVAL", "false").lower() not in {"1", "true", "yes", "on"}:
        raise HTTPException(404, "远程节点仅提供检测或影像库，不提供检索")
    with single_gpu():
        from .models import ImageEncoder
        vectors = []
        with ImageEncoder() as encoder:
            for query in body.queries:
                rows = query["images"]
                if not 1 <= len(rows) <= 3:
                    raise ValueError("病灶代表图数量无效")
                vectors.append(encoder.encode_lesion(rows).tolist())
        return {"vectors": vectors, "encoderVersion": encoder.version, "pipeline": PIPELINE_VERSION}


class SearchInput(BaseModel):
    lesions: list[dict] = Field(max_length=300)
    vectors: list[list[float]] = Field(max_length=300)
    excludedSubjects: list[str] = Field(default_factory=list)
    encoderVersion: str


@app.post("/gpu/retrieve", dependencies=[Depends(authorized)])
def gpu_retrieve(body: SearchInput):
    if os.getenv("LESION_ALLOW_REMOTE_RETRIEVAL", "false").lower() not in {"1", "true", "yes", "on"}:
        raise HTTPException(404, "远程节点仅提供检测或影像库，不提供检索")
    with single_gpu():
        from .corpus import Corpus
        from .models import manifest, EncoderAdapter
        if len(body.lesions) != len(body.vectors):
            raise ValueError("病灶和向量数量不匹配")
        cfg = manifest()["encoder"]
        adapter = EncoderAdapter.from_config(cfg)
        expected_version = adapter.version if adapter else cfg["revision"]
        if body.encoderVersion != expected_version:
            raise ValueError("编码模型版本已变更，需要重新编码")
        return Corpus(ROOT/"corpus").search(body.lesions, body.vectors, body.encoderVersion, body.excludedSubjects)
