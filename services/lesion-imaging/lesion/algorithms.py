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


# Fixed physical field of view: every crop covers the same millimetres, so nodule size stays visible
# to the encoder. `crops` above rescales each box to fill 512 px and loses absolute scale.
FOV_PIPELINE_VERSION = "ct-nodule-roi-v3-axial3-lung1500-600-fov32-64mm-w06-512"
FOV_MM = {"tight": 32.0, "context": 64.0}


def fov_crop(full, center, spacing, side_mm, size=512):
    # Out-of-image area is black, i.e. the lung-window floor (air); sub-pixel centre is kept.
    half_x, half_y = side_mm/2/spacing[0], side_mm/2/spacing[1]
    margin = math.ceil(max(half_x, half_y)) + 1
    canvas = Image.new("RGB", (full.width+2*margin, full.height+2*margin))
    canvas.paste(full, (margin, margin))
    x, y = center[0]+margin, center[1]+margin
    return canvas.resize((size, size), Image.Resampling.LANCZOS, box=(x-half_x, y-half_y, x+half_x, y+half_y))


def fov_crops(volume, box, spacing):
    validate_box(box, volume.shape)
    center = ((box[0]+box[3])/2, (box[1]+box[4])/2)
    result = []
    for z in representative_slices(box):
        full = Image.fromarray(window(volume[:, :, z]).T).convert("RGB")
        row = {"slice": z, "full": png_url(full)}
        for scale, side in FOV_MM.items():
            row[scale] = png_url(fov_crop(full, center, spacing, side))
        result.append(row)
    return result


RRF_K = 60


def weighted_rrf(rankings, rrf_k=RRF_K):
    if not isinstance(rrf_k, int) or rrf_k <= 0:
        raise ValueError("rrf_k 必须是正整数")
    scores = defaultdict(float)
    for weight, rows in rankings:
        seen = set()
        for rank, row in enumerate(rows, 1):
            case = row["caseId"]
            if case not in seen:
                scores[case] += float(weight)/(rrf_k+rank)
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


DETECTOR_DESCRIPTION = "疑似肺结节，待医生核对"


def has_query_attributes(lesion):
    # BGE is a text channel. A diameter alone belongs to the structured channel,
    # and the detector placeholder is deliberately not a text query.
    description = str(lesion.get("description") or "").strip()
    return bool(str(lesion.get("measurement") or "").strip()
                or any((lesion.get("morphology") or {}).values())
                or description and description != DETECTOR_DESCRIPTION)


def size_ranking(size_mm, rows):
    # Only historical rows with a recorded diameter take part; a missing size is never guessed from the box.
    try:
        query_size = float(size_mm)
    except (TypeError, ValueError) as exc:
        raise ValueError("查询长径必须是有限毫米数值") from exc
    if not math.isfinite(query_size) or query_size <= 0:
        raise ValueError("查询长径必须是正的有限毫米数值")
    sized = []
    for row in rows:
        try:
            value = float(row.get("sizeMm"))
        except (TypeError, ValueError):
            continue
        if math.isfinite(value) and value > 0:
            sized.append((abs(value-query_size), str(row["caseId"]), row))
    return [row for _, _, row in sorted(sized, key=lambda item: (item[0], item[1]))]


ATTRIBUTE_FIELDS = ("margin", "density", "shape")


def canonical_attribute(value):
    """Return a stable comparison value without inventing a value for missing data."""
    if value is None:
        return None
    if isinstance(value, (list, tuple, set)):
        values = [canonical_attribute(item) for item in value]
        values = sorted({item for item in values if item})
        return "|".join(values) if values else None
    value = " ".join(str(value).strip().casefold().split())
    return value or None


def anatomy_ranking(query_anatomy, rows):
    """Rank known anatomical values, putting exact matches first.

    Records without anatomy are omitted from this channel, so missing data is
    neutral rather than a negative match.
    """
    query = canonical_attribute(query_anatomy)
    if not query:
        return []
    known = []
    for row in rows:
        value = canonical_attribute(row.get("anatomy"))
        if value:
            known.append((0 if value == query else 1, value, str(row["caseId"]), row))
    return [row for _, _, _, row in sorted(known, key=lambda item: item[:3])]


def morphology_ranking(query_morphology, rows, fields=ATTRIBUTE_FIELDS):
    """Rank records by the number of explicitly matching morphology fields."""
    if not isinstance(query_morphology, dict):
        return []
    query = {field: canonical_attribute(query_morphology.get(field)) for field in fields}
    query = {field: value for field, value in query.items() if value}
    if not query:
        return []
    ranked = []
    for row in rows:
        morphology = row.get("morphology")
        if not isinstance(morphology, dict):
            continue
        available = {field: canonical_attribute(morphology.get(field)) for field in fields}
        available = {field: value for field, value in available.items() if value}
        if not available:
            continue
        comparable = set(query).intersection(available)
        if not comparable:
            continue
        matches = sum(available[field] == query[field] for field in comparable)
        ranked.append((-matches, -len(comparable), str(row["caseId"]), row))
    return [row for _, _, _, row in sorted(ranked, key=lambda item: item[:3])]


def normalize_channel_weights(weights, available=None):
    """Normalize only active channels; unavailable channels never receive mass."""
    if not isinstance(weights, dict):
        raise ValueError("通道权重必须是对象")
    available = set(weights) if available is None else set(available)
    active = {name: float(value) for name, value in weights.items()
              if name in available and math.isfinite(float(value)) and float(value) > 0}
    total = sum(active.values())
    if total <= 0:
        return {}
    return {name: value/total for name, value in active.items()}


def channel_agreement(rankings):
    """Return top-rank agreement with the image channel, in [0, 1]."""
    if not rankings:
        return 0.0
    image = rankings.get("image") or []
    image_top = image[0]["caseId"] if image else None
    if image_top is None:
        return 0.0
    active = [rows for rows in rankings.values() if rows]
    return sum(bool(rows and rows[0]["caseId"] == image_top) for rows in active) / len(active) if active else 0.0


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
