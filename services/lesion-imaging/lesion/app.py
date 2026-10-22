import base64
import io
import json
import math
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
# ``legacy`` is deliberately the compatibility default for direct Python use and
# existing tests.  Deployments that want the lightweight VM walkthrough set
# LESION_EXECUTION_MODE=local; ``remote`` is reserved for the SSH-tunnel worker.
EXECUTION_MODE = os.getenv("LESION_EXECUTION_MODE", "legacy").strip().lower()
if EXECUTION_MODE in {"demo", "local_cpu_demo"}:
    EXECUTION_MODE = "local"
DEMO_INDEX_DIR = os.getenv("LESION_DEMO_INDEX_DIR", "").strip()
# Research GPU host availability gate. Unset keeps the historical default of
# AVAILABLE; only an explicit UNAVAILABLE refuses remote calls before any
# network request, without falling back to the demo model or fabricating output.
REMOTE_GPU_HOST_STATUS = (
    "UNAVAILABLE"
    if os.getenv("LESION_REMOTE_GPU_HOST_STATUS", "AVAILABLE").strip().upper() == "UNAVAILABLE"
    else "AVAILABLE"
)
REMOTE_HOST_UNAVAILABLE_MESSAGE = "已拒绝远程调用：研究 GPU 主机不可用，未回退到演示模型，也未生成模拟结果"
REMOTE_RETRIEVAL_DISABLED_MESSAGE = "远程模式未允许检索；检测仍使用研究 GPU，检索不会回退到演示索引"


def retrieval_allowed() -> bool:
    return os.getenv("LESION_ALLOW_REMOTE_RETRIEVAL", "false").lower() in {"1", "true", "yes", "on"}


def interface_plan(remote_host_unavailable: bool) -> dict:
    """Separate the detection interface from the retrieval interface.

    Remote detection must not advertise retrieval as remote when that call is
    switched off, and a disabled retrieval path must not fall back to the demo index.
    """
    if EXECUTION_MODE == "local":
        return {"detectionExecutionLocation": "LOCAL_CPU_DEMO", "retrievalExecutionLocation": "LOCAL_CPU_DEMO", "retrievalEnabled": True}
    if remote_host_unavailable:
        return {"detectionExecutionLocation": "REMOTE_GPU_UNAVAILABLE", "retrievalExecutionLocation": "REMOTE_GPU_UNAVAILABLE", "retrievalEnabled": False}
    if EXECUTION_MODE == "remote":
        if retrieval_allowed():
            return {"detectionExecutionLocation": "REMOTE_GPU", "retrievalExecutionLocation": "REMOTE_GPU", "retrievalEnabled": True}
        return {"detectionExecutionLocation": "REMOTE_GPU", "retrievalExecutionLocation": "REMOTE_RETRIEVAL_DISABLED", "retrievalEnabled": False}
    return {"detectionExecutionLocation": "LEGACY", "retrievalExecutionLocation": "LOCAL", "retrievalEnabled": True}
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
    if REMOTE_GPU_HOST_STATUS == "UNAVAILABLE":
        raise ValueError(REMOTE_HOST_UNAVAILABLE_MESSAGE)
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
    if REMOTE_GPU_HOST_STATUS == "UNAVAILABLE":
        raise ValueError(REMOTE_HOST_UNAVAILABLE_MESSAGE)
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
            "lidcDerivedDemo": "lidc-derived-audit/lidc-derived-demo-audit.json",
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
                    if name == "lidcDerivedDemo":
                        source = payload.get("source") or {}
                        scope = payload.get("useScope") or {}
                        totals = payload.get("totals") or {}
                        inventory = {
                            "archiveBytes": source.get("archiveBytes"),
                            "archiveSha256": source.get("archiveSha256"),
                            "format": source.get("format"),
                            "images": totals.get("images"),
                            "labels": totals.get("labels"),
                            "clinicalScorable": scope.get("clinicalScorable"),
                            "clinicalStatus": scope.get("clinicalStatus"),
                            "internalTechnicalMetricsEligible": scope.get("internalTechnicalMetricsEligible"),
                            "patientSplitStatus": scope.get("patientSplitStatus"),
                            "crossSplitPatientOverlap": payload.get("crossSplitPatientOverlap"),
                        }
                    if name == "physionet":
                        inventory["fileCount"] = len(payload.get("files", []))
                        inventory["sourceNames"] = [item.get("name") for item in payload.get("sources", [])]
                    source_inventory[name] = inventory
                except (OSError, ValueError, TypeError):
                    source_inventory[name] = {"status": "PROVENANCE_UNREADABLE"}
    local_demo = EXECUTION_MODE == "local"
    remote_model_configured = bool(os.getenv("LESION_GPU_URL")) and len(os.getenv("LESION_GPU_TOKEN", "")) >= 32
    model_manifest_configured = Path(os.getenv("LESION_MODEL_MANIFEST", "/models/manifest.json")).is_file()
    if local_demo:
        from .demo import revisions as demo_revisions
        model_revision, index_revision = demo_revisions()
    else:
        model_revision, index_revision = None, None
    legacy_runtime_configured = remote_model_configured or (model_manifest_configured and CORPUS_ROOT.is_dir())
    remote_host_unavailable = EXECUTION_MODE == "remote" and REMOTE_GPU_HOST_STATUS == "UNAVAILABLE"
    if remote_host_unavailable:
        # Remote mode selected but the research GPU host is unavailable: the
        # runtime is explicitly not available and must not report as REMOTE_GPU.
        runtime_available = False
        remote_model_configured_report = False
        gpu_configured_report = False
        demo_only = False
        execution_mode = "REMOTE_GPU_UNAVAILABLE"
    else:
        runtime_available = local_demo or (
            EXECUTION_MODE == "remote" and remote_model_configured
        ) or (
            EXECUTION_MODE not in {"local", "remote"} and legacy_runtime_configured
        )
        remote_model_configured_report = remote_model_configured
        gpu_configured_report = remote_model_configured
        demo_only = local_demo
        execution_mode = "LOCAL_CPU_DEMO" if local_demo else ("REMOTE_GPU" if EXECUTION_MODE == "remote" else "LEGACY")
    interfaces = interface_plan(remote_host_unavailable)
    return {"role": ROLE, "pipeline": PIPELINE_VERSION,
            "executionMode": execution_mode,
            "demoOnly": demo_only,
            "remoteGpuHostStatus": REMOTE_GPU_HOST_STATUS,
            "detectionExecutionLocation": interfaces["detectionExecutionLocation"],
            "retrievalEnabled": interfaces["retrievalEnabled"],
            "customModelAttached": False,
            "modelRevision": model_revision,
            "indexRevision": index_revision,
            "runtimeAvailable": runtime_available,
            "localModelConfigured": local_demo or model_manifest_configured,
            "remoteModelConfigured": remote_model_configured_report,
            "gpuConfigured": gpu_configured_report,
            "retrievalExecutionLocation": interfaces["retrievalExecutionLocation"],
            "retrievalConfigured": (local_demo and True) or (model_manifest_configured and CORPUS_ROOT.is_dir()),
            "imageLibraryConfigured": False if remote_host_unavailable else bool(LIBRARY_URL and len(LIBRARY_TOKEN) >= 32),
            "modelManifestConfigured": model_manifest_configured,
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
    if EXECUTION_MODE == "local":
        # The demo path never loads a model or sends patient data outside this
        # process.  Its response is explicitly marked for the doctor UI.
        from .demo import detect as demo_detect
        result = demo_detect(volume, meta["affineLps"])
    else:
        if EXECUTION_MODE == "remote" and REMOTE_GPU_HOST_STATUS == "UNAVAILABLE":
            raise ValueError(REMOTE_HOST_UNAVAILABLE_MESSAGE)
        # Only voxel intensities and geometry leave the local gateway, no IDs, dates or filenames.
        with tempfile.TemporaryFile() as payload:
            np.savez_compressed(payload, volume=volume, affine=np.asarray(meta["affineLps"]))
            payload.seek(0)
            result = remote("/gpu/detect", files={"volume": ("volume.npz", payload, "application/octet-stream")})
        # The GPU payload cannot choose the interface. Remote results stay research-only.
        result["executionMode"] = "REMOTE_GPU" if EXECUTION_MODE == "remote" else "LEGACY"
        result["demoOnly"] = False
        if EXECUTION_MODE == "remote":
            result["researchOnly"] = True
            result["clinicalStatus"] = "UNSCORABLE"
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


def remote_lesion_payload(lesions: list[dict]) -> tuple[list[dict], dict[str, str]]:
    """Build the only lesion representation allowed to leave the VM.

    Remote retrieval is image-only.  Free text, patient/order identifiers and
    caller supplied lesion IDs are deliberately removed; the ordinal query ID
    is mapped back after the response returns to this process.
    """
    safe: list[dict] = []
    mapping: dict[str, str] = {}
    for ordinal, lesion in enumerate(lesions, 1):
        remote_id = f"Q{ordinal}"
        local_id = str(lesion.get("lesionId", ""))
        if not local_id or len(local_id) > 64:
            raise ValueError("病灶 ID 无效")
        origin = "DOCTOR" if lesion.get("origin") == "DOCTOR" else "DETECTOR"
        row: dict = {"lesionId": remote_id, "origin": origin}
        box = lesion.get("box")
        if isinstance(box, list) and len(box) == 6 and all(isinstance(value, (int, float)) and math.isfinite(value) for value in box):
            row["box"] = [float(value) for value in box]
        size = lesion.get("sizeMm")
        if isinstance(size, (int, float)) and math.isfinite(size) and 0 < float(size) <= 500:
            row["sizeMm"] = float(size)
        confidence = lesion.get("confidence")
        if origin == "DETECTOR":
            if not isinstance(confidence, (int, float)) or not math.isfinite(confidence) or not 0 <= float(confidence) <= 1:
                raise ValueError("检测置信度必须是 0 到 1 的有限数值")
            row["confidence"] = float(confidence)
        safe.append(row)
        mapping[remote_id] = local_id
    return safe, mapping


def restore_remote_lesion_ids(result: dict, mapping: dict[str, str]) -> dict:
    """Restore local-only query IDs in the response without sending them out."""
    for match in result.get("matches", []):
        if match.get("lesionId") not in mapping:
            raise ValueError("远程检索返回未知病灶 ID")
        match["lesionId"] = mapping[match["lesionId"]]
    for row in result.get("lowConfidenceFindings", []):
        if row.get("lesionId") in mapping:
            row["lesionId"] = mapping[row["lesionId"]]
    return result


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
    # The VM CPU demo uses synthetic, metadata-only records.  Never try the
    # optional remote library for those records: an empty demo token must not
    # turn an otherwise offline walkthrough into a misleading upstream error.
    demo_only = bool(result.get("demoOnly"))
    for match in result.get("matches", []):
        for case in match.get("cases", []):
            evidence_id = case.get("evidenceId")
            if not evidence_id:
                raise ValueError("检索结果缺少证据 ID")
            if demo_only:
                case["roiImage"] = ""
                case["imageSource"] = "DEMO_INDEX"
                continue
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
    if EXECUTION_MODE == "remote" and REMOTE_GPU_HOST_STATUS == "UNAVAILABLE":
        raise ValueError(REMOTE_HOST_UNAVAILABLE_MESSAGE)
    volume, meta = load_series(body.batchId, body.seriesId)
    images, queries = [], []
    for lesion in body.lesions:
        validate_box(lesion["box"], volume.shape)
        rows = crops(volume, lesion["box"], meta["spacing"])
        images.append({"lesionId": lesion["lesionId"], "representatives": rows})
        queries.append({"lesionId": lesion["lesionId"], "images": [{"tight": r["tight"], "context": r["context"]} for r in rows]})
    if not queries:
        interfaces = interface_plan(EXECUTION_MODE == "remote" and REMOTE_GPU_HOST_STATUS == "UNAVAILABLE")
        return {"status": "NO_LESIONS", "snapshot": None, "matches": [], "images": [], "caseRanking": [],
                "retrievalExecutionLocation": interfaces["retrievalExecutionLocation"],
                "detectionExecutionLocation": interfaces["detectionExecutionLocation"],
                "retrievalEnabled": interfaces["retrievalEnabled"],
                "executionMode": "LOCAL_CPU_DEMO" if EXECUTION_MODE == "local" else ("REMOTE_GPU_UNAVAILABLE" if interfaces["detectionExecutionLocation"] == "REMOTE_GPU_UNAVAILABLE" else ("REMOTE_GPU" if EXECUTION_MODE == "remote" else "LEGACY")),
                "demoOnly": EXECUTION_MODE == "local"}
    if EXECUTION_MODE == "local":
        from .demo import retrieve as demo_retrieve
        result = demo_retrieve(body.lesions, queries, DEMO_INDEX_DIR or None)
        result["images"] = images
        result = attach_library_images(result)
        result["timings"] = {"retrievalSeconds": time.monotonic() - started}
        return result
    if EXECUTION_MODE == "remote":
        if not retrieval_allowed():
            # Keep the confirmed ROI images, but do not search and do not fall
            # back to the CPU demo index. The draft still needs a doctor.
            return {"status": "RETRIEVAL_DISABLED", "snapshot": None, "matches": [], "images": images,
                    "caseRanking": [], "warnings": [REMOTE_RETRIEVAL_DISABLED_MESSAGE],
                    "retrievalExecutionLocation": "REMOTE_RETRIEVAL_DISABLED",
                    "executionMode": "REMOTE_GPU", "demoOnly": False, "researchOnly": True,
                    "clinicalStatus": "UNSCORABLE", "retrievalEnabled": False,
                    "reportDraft": "PREPARED_WITHOUT_SIMILAR_CASES", "doctorConfirmRequired": True,
                    "similarCases": 0}
        remote_lesions, lesion_ids = remote_lesion_payload(body.lesions)
        # The encoder only needs image arrays; replace local lesion IDs with
        # the same ordinal aliases used by the search request.
        remote_queries = [{"lesionId": row["lesionId"], "images": query["images"]}
                          for row, query in zip(remote_lesions, queries)]
        encoded = remote("/gpu/encode", data={"queries": remote_queries})
        # Never send excludedSubjects: it contains the raw DICOM PatientID.
        # The remote corpus therefore cannot self-exclude this case and the
        # result remains research-only/review-required.
        search = remote("/gpu/retrieve", data={"lesions": remote_lesions,
                                                "vectors": encoded.get("vectors", []),
                                                "encoderVersion": encoded.get("encoderVersion", "")})
        search = restore_remote_lesion_ids(search, lesion_ids)
        search.setdefault("warnings", []).append("远程检索未发送患者标识，无法执行当前病例自排除；需医生复核")
        for match in search.get("matches", []):
            match["retrievalStatus"] = "REVIEW_REQUIRED"
            match["evidenceStatus"] = "REVIEW_REQUIRED"
            reason = match.get("abstainReason") or ""
            match["abstainReason"] = "|".join(filter(None, [reason, "REMOTE_SELF_EXCLUSION_UNAVAILABLE"]))
        search["status"] = "REVIEW_REQUIRED" if search.get("matches") else search.get("status")
        search = attach_library_images(search)
        search["images"] = images
        search["retrievalExecutionLocation"] = "REMOTE_GPU"
        search["executionMode"] = "REMOTE_GPU"
        search["demoOnly"] = False
        search["retrievalEncoderVersion"] = encoded.get("encoderVersion")
        return search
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
    if body.excludedSubjects:
        raise HTTPException(400, "远程检索不接收患者或主体标识")
    safe_lesions, _ = remote_lesion_payload(body.lesions)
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
        return Corpus(ROOT/"corpus").search(safe_lesions, body.vectors, body.encoderVersion, ())
