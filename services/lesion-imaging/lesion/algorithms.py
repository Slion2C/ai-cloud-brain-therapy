"""Deterministic, shared online/offline preprocessing. Coordinates are voxel XYZ."""
import base64
import io
import math
from collections import defaultdict

import numpy as np
from PIL import Image

PIPELINE_VERSION = "ct-nodule-roi-v2-axial3-lung1500-600-margin10mm-w06-fit512"


def normalized(value):
    value = np.asarray(value, dtype=np.float32)
    norm = np.linalg.norm(value, axis=-1, keepdims=True)
    if not np.isfinite(value).all() or np.any(norm < 1e-12):
        raise ValueError("编码向量为空或含无效数值")
    return value / norm


def fuse(tight, context):
    return normalized(np.mean(normalized(.6 * normalized(tight) + .4 * normalized(context)), axis=0))


def validate_box(box, shape):
    if len(box) != 6 or not all(math.isfinite(float(v)) for v in box):
        raise ValueError("ROI 必须包含六个有限坐标")
    if any(box[i] < 0 or box[i+3] > shape[i] or box[i] >= box[i+3] for i in range(3)):
        raise ValueError("ROI 超出原始体数据范围或尺寸无效")
    return [float(x) for x in box]


def representative_slices(box):
    first, last = math.floor(box[2]), math.ceil(box[5]) - 1
    return sorted(set(round(first + (last-first)*p) for p in (.25, .5, .75)))


def window(pixels, width=1500, center=-600):
    if not math.isfinite(width) or width < 1 or width > 10000 or not math.isfinite(center):
        raise ValueError("窗宽或窗位无效")
    return np.clip((pixels-(center-width/2))/width*255, 0, 255).astype(np.uint8)


def png_url(image):
    stream = io.BytesIO()
    image.save(stream, format="PNG")
    return "data:image/png;base64," + base64.b64encode(stream.getvalue()).decode()


def pad(image, size=512):
    image = image.convert("RGB")
    scale = size / max(image.size)
    image = image.resize((max(1, round(image.width * scale)), max(1, round(image.height * scale))),
                         Image.Resampling.LANCZOS)
    canvas = Image.new("RGB", (size, size))
    canvas.paste(image, ((size-image.width)//2, (size-image.height)//2))
    return canvas


def crops(volume, box, spacing):
    # volume is XYZ; rows in the displayed image are Y. Do not transpose left/right.
    validate_box(box, volume.shape)
    result = []
    for z in representative_slices(box):
        full = Image.fromarray(window(volume[:, :, z]).T)
        tight_box = (math.floor(box[0]), math.floor(box[1]), math.ceil(box[3]), math.ceil(box[4]))
        mx, my = 10/spacing[0], 10/spacing[1]
        context_box = (max(0, math.floor(box[0]-mx)), max(0, math.floor(box[1]-my)),
                       min(volume.shape[0], math.ceil(box[3]+mx)), min(volume.shape[1], math.ceil(box[4]+my)))
        result.append({"slice": z, "full": png_url(full.convert("RGB")),
                       "tight": png_url(pad(full.crop(tight_box))),
                       "context": png_url(pad(full.crop(context_box)))})
    return result


def weighted_rrf(rankings):
    scores = defaultdict(float)
    for weight, rows in rankings:
        seen = set()
        for rank, row in enumerate(rows, 1):
            case = row["caseId"]
            if case not in seen:
                scores[case] += float(weight)/(60+rank)
                seen.add(case)
    return [{"caseId": k, "score": v} for k, v in sorted(scores.items(), key=lambda p: (-p[1], p[0]))]


def retrieval_weight(lesion):
    # A reviewed manual ROI has no detector confidence. Never infer size from its box.
    if lesion.get("origin") == "DOCTOR":
        return 1.0
    confidence = float(lesion["confidence"])
    if not math.isfinite(confidence) or not 0 <= confidence <= 1:
        raise ValueError("检测置信度必须是 0 到 1 的有限数值")
    size = lesion.get("sizeMm")
    if size is not None:
        size = float(size)
        if not math.isfinite(size) or size <= 0:
            raise ValueError("病灶长径必须是正的有限毫米数值")
        if size < 2 and confidence < .5:
            return None
    return confidence


def retrieval_query(lesion):
    parts = [str(lesion[k]) for k in ("anatomy", "description", "measurement") if lesion.get(k)]
    if lesion.get("sizeMm") is not None:
        parts.append(f"长径 {float(lesion['sizeMm']):g} mm")
    morphology = lesion.get("morphology") or {}
    parts.extend(f"{key}: {morphology[key]}" for key in ("margin", "density", "shape") if morphology.get(key))
    if lesion.get("origin") != "DOCTOR":
        parts.append(f"检测置信度 {float(lesion['confidence']):g}")
    return "；".join(parts) or "医生确认的肺结节 ROI，形态与位置未提供"


def position_prior(cases):
    locations = {}
    for row in cases:
        anatomy = row.get("anatomy")
        if not isinstance(anatomy, str) or not anatomy.strip():
            continue
        location = locations.setdefault(anatomy.strip(), {"anatomy": anatomy.strip(), "count": 0,
                                                         "caseIds": [], "evidenceIds": []})
        location["count"] += 1
        location["caseIds"].append(row["caseId"])
        location["evidenceIds"].append(row["evidenceId"])
    return {"source": "RETRIEVED_CASE_LOCATIONS", "caseCount": len(cases),
            "knownLocationCount": sum(r["count"] for r in locations.values()),
            "locations": sorted(locations.values(), key=lambda r: (-r["count"], r["anatomy"])),
            "interpretation": "相似历史病例的位置分布，仅供 ROI 对比参考，不代表当前患者病灶定位或疾病概率"}
