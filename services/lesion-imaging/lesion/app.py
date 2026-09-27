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

import httpx
import numpy as np
from fastapi import FastAPI, Depends, File, HTTPException, UploadFile
from fastapi.responses import JSONResponse
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from PIL import Image
from pydantic import BaseModel, Field

from .algorithms import crops, fuse, png_url, window, validate_box, PIPELINE_VERSION
from .dicom import import_batch, MAX_UPLOAD

ROOT = Path(os.getenv("LESION_DATA_DIR", "./data")).resolve()
ROLE = os.getenv("LESION_ROLE", "gateway")
ROOT.mkdir(parents=True, exist_ok=True)
app = FastAPI(title="Chest CT lesion service", docs_url=None, redoc_url=None)
security = HTTPBearer()
gpu_lock = threading.Lock()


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
    if not url.startswith("https://") and not url.startswith(("http://127.0.0.1:", "http://localhost:")):
        raise ValueError("远端 GPU 必须使用 HTTPS 或本地 SSH 隧道")
    # Environment proxies must not intercept the controlled SSH tunnel.
    response = httpx.post(url+path, json=data if files is None else None, files=files,
                         headers={"Authorization": f"Bearer {token}"},
                         timeout=httpx.Timeout(900, connect=10), trust_env=False)
    if response.status_code >= 400:
        detail = response.json().get("detail", "GPU 模型调用失败") if "application/json" in response.headers.get("content-type", "") else "GPU 模型调用失败"
        raise ValueError(str(detail)[:500])
    return response.json()


@app.get("/health", dependencies=[Depends(authorized)])
def health():
    return {"role": ROLE, "pipeline": PIPELINE_VERSION, "gpuConfigured": bool(os.getenv("LESION_GPU_URL")),
            "modelManifestConfigured": Path(os.getenv("LESION_MODEL_MANIFEST", "/models/manifest.json")).is_file()}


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
    result.setdefault("timings", {})["transferAndDetectionSeconds"] = time.monotonic()-started
    return result


class RetrievalInput(SeriesInput):
    lesions: list[dict] = Field(max_length=300)
    excludedSubjects: list[str] = Field(default_factory=list, max_length=100)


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
        return {"status": "NO_LESIONS", "snapshot": None, "matches": [], "images": [], "caseRanking": []}
    # Chunk requests bound encoded payloads while still processing every reviewed lesion.
    vectors = []
    encoder_version = None
    for start in range(0, len(queries), 8):
        if time.monotonic()-started > 900:
            raise ValueError("编码任务超过15分钟，请取消或缩小经医生核对的处理范围；未静默截断病灶")
        batch = remote("/gpu/encode", data={"queries": queries[start:start+8]})
        if not batch.get("encoderVersion") or encoder_version is not None and batch["encoderVersion"] != encoder_version:
            raise ValueError("处理过程中编码模型版本变更，请重新生成全部向量")
        encoder_version = batch["encoderVersion"]
        vectors.extend(batch["vectors"])
    encoded_at = time.monotonic()
    result = remote("/gpu/retrieve", data={"lesions": body.lesions, "vectors": vectors, "encoderVersion": encoder_version, "excludedSubjects": body.excludedSubjects})
    result["images"] = images
    result.setdefault("timings", {}).update(encodingAndTransferSeconds=encoded_at-started,
                                           retrievalAndTransferSeconds=time.monotonic()-encoded_at)
    return result


class EvidenceInput(BaseModel):
    ids: list[str] = Field(max_length=900)


@app.post("/evidence/validate", dependencies=[Depends(authorized)])
def validate_evidence(body: EvidenceInput):
    if not body.ids:
        return {"valid": True}
    if ROLE == "gateway":
        return remote("/evidence/validate", data=body.model_dump())
    from .corpus import Corpus
    return {"valid": Corpus(ROOT/"corpus").valid(body.ids)}


@contextmanager
def single_gpu():
    role("gpu")
    if not gpu_lock.acquire(blocking=False):
        raise HTTPException(429, "GPU 正在处理其他任务，请稍后重试")
    try:
        yield
    finally:
        gpu_lock.release()


@app.post("/gpu/detect", dependencies=[Depends(authorized)])
def gpu_detect(volume: UploadFile = File(...)):
    with single_gpu():
        started = time.monotonic()
        from .models import detect
        with np.load(volume.file, allow_pickle=False) as data:
            array, affine = data["volume"], data["affine"]
            if array.ndim != 3 or array.size > 512*512*2000 or affine.shape != (4, 4) or not np.isfinite(affine).all():
                raise ValueError("体数据形状或空间坐标无效")
            result = detect(array, affine)
            result.setdefault("timings", {})["detectionSeconds"] = time.monotonic()-started
            return result


class EncodeInput(BaseModel):
    queries: list[dict] = Field(min_length=1, max_length=8)


@app.post("/gpu/encode", dependencies=[Depends(authorized)])
def gpu_encode(body: EncodeInput):
    with single_gpu():
        from .models import ImageEncoder
        vectors = []
        with ImageEncoder() as encoder:
            for query in body.queries:
                rows = query["images"]
                if not 1 <= len(rows) <= 3:
                    raise ValueError("病灶代表图数量无效")
                vectors.append(fuse(encoder.encode([r["tight"] for r in rows]), encoder.encode([r["context"] for r in rows])).tolist())
        return {"vectors": vectors, "encoderVersion": encoder.version, "pipeline": PIPELINE_VERSION}


class SearchInput(BaseModel):
    lesions: list[dict] = Field(max_length=300)
    vectors: list[list[float]] = Field(max_length=300)
    excludedSubjects: list[str] = Field(default_factory=list)
    encoderVersion: str


@app.post("/gpu/retrieve", dependencies=[Depends(authorized)])
def gpu_retrieve(body: SearchInput):
    with single_gpu():
        from .corpus import Corpus
        from .models import manifest
        if len(body.lesions) != len(body.vectors):
            raise ValueError("病灶和向量数量不匹配")
        if body.encoderVersion != manifest()["encoder"]["revision"]:
            raise ValueError("编码模型版本已变更，需要重新编码")
        return Corpus(ROOT/"corpus").search(body.lesions, body.vectors, body.encoderVersion, body.excludedSubjects)
