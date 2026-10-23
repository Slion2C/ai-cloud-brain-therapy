"""Small, deterministic CPU adapter for an explicitly marked demonstration mode.

The demo adapter is intentionally independent of the research model weights and
of patient data.  It is useful for an offline UI walkthrough on the Azure VM,
but its outputs are not clinical predictions and must never be reported as a
validated detector or retrieval benchmark.
"""

from __future__ import annotations

import hashlib
import json
import math
import os
from pathlib import Path

import numpy as np

from .algorithms import PIPELINE_VERSION, normalized


DEMO_MODEL_REVISION = "demo-cpu-baseline-v1"
DEMO_INDEX_REVISION = "demo-index-v1"
DEMO_RETRIEVAL_VERSION = "demo-deterministic-hash-v1"
DEMO_ONLY_WARNING = (
    "CPU 演示结果仅用于界面和流程演示，不是临床预测、诊断或性能评测结果"
)


def revisions() -> tuple[str, str]:
    """Return safe revisions from the optional local manifest.

    Only short, alphanumeric revision labels are accepted.  Hashes, paths and
    other manifest fields stay server-side and are never returned by the API.
    """
    model_revision, index_revision = DEMO_MODEL_REVISION, DEMO_INDEX_REVISION
    manifest_path = Path(os.getenv("LESION_DEMO_MANIFEST", "").strip())
    if not manifest_path.is_file():
        return model_revision, index_revision
    try:
        payload = json.loads(manifest_path.read_text(encoding="utf-8"))
        if not isinstance(payload, dict):
            return model_revision, index_revision
        # Only a demo-specific key may override the fixed fallback.  Generic
        # research-manifest keys are intentionally ignored so a mispointed
        # manifest cannot make the deterministic heuristic look like a real
        # trained model in the doctor UI.
        for key in ("demoModelRevision",):
            value = payload.get(key)
            if isinstance(value, str) and 1 <= len(value) <= 100 and value.replace("-", "").replace("_", "").replace(".", "").isalnum():
                model_revision = value
                break
        value = payload.get("demoIndexRevision")
        if isinstance(value, str) and 1 <= len(value) <= 100 and value.replace("-", "").replace("_", "").replace(".", "").isalnum():
            index_revision = value
    except (OSError, ValueError, TypeError):
        pass
    return model_revision, index_revision


def _spacing(affine_lps) -> np.ndarray:
    affine = np.asarray(affine_lps, dtype=float)
    if affine.shape != (4, 4) or not np.isfinite(affine).all():
        raise ValueError("空间坐标无效")
    result = np.linalg.norm(affine[:3, :3], axis=0)
    if not np.isfinite(result).all() or np.any(result <= 0):
        raise ValueError("空间坐标无效")
    return result


def _box(center: np.ndarray, shape: tuple[int, int, int], spacing: np.ndarray) -> list[float]:
    # A fixed physical box makes the heuristic independent of CT matrix size.
    half = np.maximum(2.0, 4.0 / spacing)
    lo = np.maximum(0.0, center - half)
    hi = np.minimum(np.asarray(shape, dtype=float), center + half)
    # Keep a non-empty box even on very small synthetic volumes.
    for axis in range(3):
        if hi[axis] <= lo[axis]:
            lo[axis] = max(0.0, min(float(shape[axis] - 1), float(center[axis])))
            hi[axis] = min(float(shape[axis]), lo[axis] + 1.0)
    return [float(value) for value in (*lo, *hi)]


def detect(volume, affine_lps) -> dict:
    """Return deterministic bright-region candidates for a UI demonstration.

    The method uses only the supplied voxel array.  It deliberately avoids a
    medical label and uses a conservative candidate description so the result
    cannot be mistaken for a diagnosis.
    """
    array = np.asarray(volume)
    if array.ndim != 3 or array.size == 0 or array.size > 512 * 512 * 2000:
        raise ValueError("体数据形状或大小无效")
    spacing = _spacing(affine_lps)
    finite = array[np.isfinite(array)]
    if finite.size == 0:
        raise ValueError("体数据不含有限体素")
    values = finite.astype(np.float32, copy=False)
    median = float(np.median(values))
    deviation = float(np.std(values))
    lesions: list[dict] = []
    # Uniform test fixtures and empty/air volumes have no candidate.  This is
    # preferable to manufacturing a positive finding for a blank scan.
    if deviation >= 1e-6:
        threshold = max(float(np.percentile(values, 99.5)), median + 2.0 * deviation)
        candidates = np.argwhere(np.isfinite(array) & (array >= threshold))
        if len(candidates):
            # Visit the strongest voxels first and enforce spatial separation.
            scores = array[tuple(candidates.T)].astype(np.float64)
            order = np.argsort(-scores, kind="stable")
            selected: list[np.ndarray] = []
            min_distance = max(2.0, float(np.mean(np.maximum(1.0, 6.0 / spacing))))
            for position in candidates[order]:
                if any(float(np.linalg.norm(position - prior)) < min_distance for prior in selected):
                    continue
                selected.append(position.astype(float))
                value = float(array[tuple(position)])
                confidence = float(np.clip(0.5 + (value - threshold) / (abs(threshold - median) + 1e-6) * 0.25, .5, .99))
                lesions.append({
                    "lesionId": f"DEMO-L{len(lesions) + 1}",
                    "box": _box(position.astype(float), array.shape, spacing),
                    "confidence": confidence,
                    # Keep the existing detector origin contract so older
                    # clients render it correctly; demoOnly is the authority
                    # for the execution provenance.
                    "origin": "DETECTOR",
                    "mask": None,
                    "description": "演示候选区域，待医生核对",
                    "anatomy": "肺（演示）",
                    "measurement": "",
                    "lowConfidence": confidence < .75,
                    "demoOnly": True,
                })
                if len(lesions) >= 5:
                    break
    model_revision, _ = revisions()
    return {
        "lesions": lesions,
        "outputLimitReached": len(lesions) >= 5,
        "modelVersion": model_revision,
        "pipeline": PIPELINE_VERSION,
        "executionMode": "LOCAL_CPU_DEMO",
        "demoOnly": True,
        "warnings": [DEMO_ONLY_WARNING, "确定性强度启发式不会估计恶性概率或临床长径"],
        "spacing": spacing.tolist(),
    }


def _vector(images: list[dict]) -> np.ndarray:
    digest = hashlib.sha256()
    for row in images:
        for key in ("tight", "context"):
            value = str(row.get(key, ""))
            digest.update(value.encode("utf-8", errors="replace"))
            digest.update(b"\0")
    raw = np.frombuffer(digest.digest(), dtype=np.uint8).astype(np.float32)
    # Keep the feature small and stable; no image bytes leave this process.
    return normalized(raw.reshape(1, -1))[0]


def _builtin_records() -> list[dict]:
    """Synthetic records with no patient or clinical truth claims."""
    return [
        {"evidenceId": "demo-evidence-001", "caseId": "demo-case-001", "subjectId": "DEMO-001",
         "anatomy": "肺（演示）", "sizeMm": 5.0, "morphology": {"shape": "圆形"},
         "excerpt": "脱敏演示索引记录；不代表临床标签。"},
        {"evidenceId": "demo-evidence-002", "caseId": "demo-case-002", "subjectId": "DEMO-002",
         "anatomy": "肺（演示）", "sizeMm": 8.0, "morphology": {"shape": "分叶"},
         "excerpt": "脱敏演示索引记录；不代表临床标签。"},
        {"evidenceId": "demo-evidence-003", "caseId": "demo-case-003", "subjectId": "DEMO-003",
         "anatomy": "肺（演示）", "sizeMm": 12.0, "morphology": {"shape": "椭圆"},
         "excerpt": "脱敏演示索引记录；不代表临床标签。"},
    ]


def index_records(index_dir: str | os.PathLike[str] | None = None) -> tuple[list[dict], str]:
    """Load an optional tiny demo index; fall back to synthetic records.

    A supplied JSON file is accepted only when it contains the same safe,
    non-patient fields as the built-in records.  The service never traverses
    arbitrary paths or loads media from this index.
    """
    raw_directory = str(index_dir or os.getenv("LESION_DEMO_INDEX_DIR", "")).strip()
    directory = Path(raw_directory) if raw_directory else None
    _, index_revision = revisions()
    path = directory / "records.json" if directory else None
    if path and path.is_file():
        try:
            payload = json.loads(path.read_text(encoding="utf-8"))
            rows = payload.get("records", payload) if isinstance(payload, dict) else payload
            if isinstance(rows, list) and rows and all(isinstance(row, dict) for row in rows):
                safe = []
                for row in rows[:100]:
                    required = {"evidenceId", "caseId"}
                    if not required.issubset(row):
                        continue
                    # Do not carry source paths, patient IDs, or arbitrary text
                    # into a public demonstration response.
                    # Generate public IDs rather than copying operator supplied
                    # values; this prevents accidental patient/order identifiers
                    # from appearing in the demo response.
                    ordinal = len(safe) + 1
                    morphology = row.get("morphology") if isinstance(row.get("morphology"), dict) else {}
                    morphology = {key: str(morphology[key])[:40] for key in ("shape", "margin", "density")
                                  if morphology.get(key) is not None}
                    try:
                        size = float(row["sizeMm"]) if row.get("sizeMm") is not None else None
                        size = size if size is not None and math.isfinite(size) and size > 0 else None
                    except (TypeError, ValueError):
                        size = None
                    safe.append({
                        "evidenceId": f"demo-evidence-{ordinal:03d}",
                        "caseId": f"demo-case-{ordinal:03d}",
                        "subjectId": f"DEMO-{len(safe)+1:03d}",
                        "anatomy": "肺（演示）",
                        "sizeMm": size,
                        "morphology": morphology,
                        "excerpt": "脱敏演示索引记录；不代表临床标签。",
                    })
                if safe:
                    return safe, index_revision
        except (OSError, ValueError, TypeError):
            pass
    return _builtin_records(), index_revision


def retrieve(lesions: list[dict], queries: list[dict], index_dir: str | os.PathLike[str] | None = None) -> dict:
    records, index_revision = index_records(index_dir)
    all_matches, ranking = [], []
    for lesion, query in zip(lesions, queries):
        if not query.get("images"):
            all_matches.append({"lesionId": lesion.get("lesionId"), "cases": [],
                                "retrievalStatus": "REVIEW_REQUIRED", "evidenceStatus": "REVIEW_REQUIRED",
                                "abstainReason": "DEMO_ONLY_NO_QUERY_IMAGES"})
            continue
        vector = _vector(query["images"])
        rows = []
        for record in records:
            digest = hashlib.sha256((record["caseId"] + str(vector[:8].tolist())).encode()).digest()
            similarity = float(int.from_bytes(digest[:2], "big") / 65535.0)
            rows.append({**record, "similarity": similarity, "score": similarity,
                         "demoOnly": True, "evidenceStatus": "REVIEW_REQUIRED"})
        rows.sort(key=lambda row: (-row["similarity"], row["caseId"]))
        selected = rows[:3]
        for row in selected:
            ranking.append({"caseId": row["caseId"], "score": row["score"]})
        all_matches.append({
            "lesionId": lesion.get("lesionId"), "cases": selected,
            "rankingMethod": DEMO_RETRIEVAL_VERSION, "retrievalConfidence": 0.0,
            "retrievalStatus": "REVIEW_REQUIRED", "evidenceStatus": "REVIEW_REQUIRED",
            "abstainReason": "DEMO_ONLY", "demoOnly": True,
        })
    ranking.sort(key=lambda row: (-row["score"], row["caseId"]))
    return {
        "status": "REVIEW_REQUIRED" if all_matches else "NO_MATCH",
        "snapshot": index_revision, "matches": all_matches,
        "caseRanking": ranking, "pipeline": PIPELINE_VERSION,
        "retrievalVersion": DEMO_RETRIEVAL_VERSION, "retrievalEncoderVersion": DEMO_RETRIEVAL_VERSION,
        "retrievalExecutionLocation": "LOCAL_CPU_DEMO", "indexRevision": index_revision,
        "demoOnly": True, "warnings": [DEMO_ONLY_WARNING],
    }
