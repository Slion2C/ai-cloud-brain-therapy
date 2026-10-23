"""Real model adapters. Weights must be installed and approved; nothing downloads on request."""
import gc
import hashlib
import importlib
import json
import os
import sys
from contextlib import contextmanager
from pathlib import Path

import numpy as np

from .algorithms import fuse, normalized, validate_box

_verified = {}
_encoder_cache = None


def unload_encoder():
    global _encoder_cache
    _encoder_cache = None
    with release_gpu():
        pass


def manifest():
    path = Path(os.environ.get("LESION_MODEL_MANIFEST", "/models/manifest.json"))
    if not path.is_file():
        raise ValueError("模型清单未配置；请安装权重并完成来源与条款核验")
    data = json.loads(path.read_text(encoding="utf-8"))
    for name in ("detector", "encoder", "reranker"):
        item = data[name]
        if not item.get("termsReviewedBy") or not item.get("termsSource") or not item.get("revision"):
            raise ValueError(f"{name} 缺少来源版本或条款核验记录")
    return data


def verify_weights(item):
    root = Path(item["directory"]).resolve()
    files = item.get("sha256", {})
    if not files:
        raise ValueError("模型清单缺少权重摘要")
    stamp = tuple((name, expected, (root/name).stat().st_size, (root/name).stat().st_mtime_ns)
                  for name, expected in sorted(files.items()) if (root/name).is_file())
    if len(stamp) == len(files) and _verified.get(str(root)) == stamp:
        return root
    for name, expected in files.items():
        path = (root/name).resolve()
        if not path.is_relative_to(root) or not path.is_file():
            raise ValueError("模型权重缺失或路径无效")
        digest = hashlib.sha256()
        with path.open("rb") as stream:
            while chunk := stream.read(8*1024*1024):
                digest.update(chunk)
        if digest.hexdigest() != expected:
            raise ValueError("模型权重摘要不匹配")
    _verified[str(root)] = stamp
    return root


@contextmanager
def release_gpu():
    try:
        yield
    finally:
        gc.collect()
        import torch
        if torch.cuda.is_available():
            torch.cuda.empty_cache()


def detect(volume, affine_lps):
    import torch
    from monai.bundle import ConfigParser
    from monai.data import MetaTensor
    from monai.transforms import Compose, Orientation, Spacing, ScaleIntensityRange
    config = manifest()["detector"]
    unload_encoder()
    root = verify_weights(config)
    if not torch.cuda.is_available():
        raise ValueError("GPU 工作节点没有可用 CUDA 设备")
    with release_gpu():
        parser = ConfigParser()
        parser.read_config(str(root/"configs/inference.json"))
        parser["bundle_root"] = str(root)
        network = parser.get_parsed_content("network")
        weights = torch.load(root/"models/model.pt", map_location="cpu", weights_only=True)
        network.load_state_dict(weights.get("model", weights))
        network.eval()
        detector = parser.get_parsed_content("detector")
        detector.eval()
        detector.set_target_keys(box_key="box", label_key="label")
        detector.set_box_selector_parameters(score_thresh=.02, topk_candidates_per_level=1000,
                                            nms_thresh=.22, detections_per_img=300)
        detector.set_sliding_window_inferer(roi_size=(192, 192, 80), overlap=.25,
                                          sw_batch_size=1, mode="constant", sw_device="cuda:0", device="cpu")
        affine_ras = np.diag([-1., -1., 1., 1.]) @ np.asarray(affine_lps)
        image = MetaTensor(volume[None], affine=affine_ras)
        image = Compose([Orientation(axcodes="RAS"), Spacing(pixdim=(.703125, .703125, 1.25)),
                         ScaleIntensityRange(-1024, 300, 0, 1, clip=True)])(image)
        with torch.inference_mode(), torch.autocast("cuda", dtype=torch.float16):
            prediction = detector([image.as_tensor()], use_inferer=True)[0]
        transform = np.linalg.inv(affine_ras) @ image.affine.cpu().numpy()
        lesions = []
        limit_reached = len(prediction["box"]) >= 300
        for i, (box, score) in enumerate(zip(prediction["box"].cpu().numpy(), prediction["label_scores"].cpu().numpy()), 1):
            corners = np.array([[x, y, z, 1] for x in (box[0], box[3]) for y in (box[1], box[4]) for z in (box[2], box[5])])
            original = (transform @ corners.T).T[:, :3]
            lo, hi = np.maximum(original.min(0), 0), np.minimum(original.max(0), volume.shape)
            if np.any(hi <= lo):
                continue
            roi = validate_box([*lo, *hi], volume.shape)
            lesions.append({"lesionId": f"L{i}", "box": roi, "confidence": float(score),
                            "origin": "DETECTOR", "mask": None, "description": "疑似肺结节，待医生核对",
                            "anatomy": "肺", "measurement": "", "lowConfidence": float(score) < .5})
        del prediction, detector, network, image, parser, weights
    return {"lesions": lesions, "outputLimitReached": limit_reached,
            "modelVersion": config["revision"], "warnings": ["仅检测肺结节；检测分数不是恶性概率；检测框尺寸不是临床长径"]}


def spacing_from_affine(affine_lps):
    spacing = np.linalg.norm(np.asarray(affine_lps, dtype=float)[:3, :3], axis=0)
    if not np.isfinite(spacing).all() or np.any(spacing <= 0):
        raise ValueError("空间坐标无效")
    return spacing.tolist()


def detect_chest(volume, affine_lps):
    """Segment chest anatomy, detect nodules, then suppress anatomically implausible candidates.

    Returns the filtered lesions plus ``suppressed`` and ``regions``; the uint8 label map is returned
    separately so callers can persist it next to the volume without putting it in JSON.
    """
    from .anatomy import segment, lung_mask, regions
    from .detection_filter import filter_candidates, DEFAULT_SCORE_MIN, DEFAULT_MAX_PER_SCAN
    import time
    spacing = spacing_from_affine(affine_lps)
    segmenter = manifest().get("segmenter")
    labels, segmenter_version, warnings, timings = None, None, [], {}
    started = time.monotonic()
    if segmenter:
        if not segmenter.get("termsReviewedBy") or not segmenter.get("termsSource") or not segmenter.get("revision"):
            raise ValueError("segmenter 缺少来源版本或条款核验记录")
        try:
            labels, segmenter_version = segment(volume, affine_lps, segmenter)
            timings["segmentationSeconds"] = time.monotonic()-started
        except ModuleNotFoundError as exc:
            if exc.name != "totalsegmentator":
                raise
            warnings.append("未安装 TotalSegmentator，已跳过解剖分割并继续结节检测")
            timings["segmentationSeconds"] = time.monotonic()-started
    else:
        warnings.append("未配置解剖分割模型，未生成区域且未执行肺野过滤")
    started = time.monotonic()
    raw = detect(volume, affine_lps)
    timings["noduleDetectionSeconds"] = time.monotonic()-started
    filtered = filter_candidates(
        raw["lesions"], volume, spacing, None if labels is None else lung_mask(labels),
        score_min=float(os.environ.get("LESION_DET_SCORE_MIN", DEFAULT_SCORE_MIN)),
        max_per_scan=int(os.environ.get("LESION_DET_MAX_PER_SCAN", DEFAULT_MAX_PER_SCAN)))
    result = {**raw, **{k: v for k, v in filtered.items() if k != "warnings"},
              "rawCandidateCount": len(raw["lesions"]),
              "regions": [] if labels is None else regions(labels, spacing),
              "segmenterVersion": segmenter_version, "spacing": spacing, "timings": timings,
              "warnings": raw["warnings"]+warnings+filtered["warnings"]+
                          ["已抑制候选保留在 suppressed 中，医生可复核恢复；区域不是病灶定位"]}
    return result, labels


class ImageEncoder:
    def __enter__(self):
        global _encoder_cache
        cfg = manifest()["encoder"]
        root = verify_weights(cfg)
        adapter = EncoderAdapter.from_config(cfg)
        identity = (str(root), cfg["revision"], _verified.get(str(root)), adapter.version if adapter else None)
        if _encoder_cache is not None and _encoder_cache[0] == identity:
            self.model = _encoder_cache[1]
            self.adapter = adapter
            self.version = adapter.version if adapter else cfg["revision"]
            return self
        unload_encoder()
        sys.path.insert(0, str(root))
        module = importlib.import_module("medimageinsightmodel")
        self.model = module.MedImageInsight(model_dir=str(root/"2024.09.27"),
                         vision_model_name="medimageinsigt-v1.0.0.pt", language_model_name="language_model.pth")
        self.model.load_model()
        self.model.model.eval()
        _encoder_cache = (identity, self.model)
        self.adapter = adapter
        self.version = adapter.version if adapter else cfg["revision"]
        return self

    def encode(self, urls):
        # Batch=1 bounds peak memory; adapter application happens after lesion fusion.
        rows = []
        for url in urls:
            result = self.model.encode(images=[url.split(",", 1)[1]])["image_embeddings"]
            if hasattr(result, "detach"):
                result = result.detach().cpu().numpy()
            vector = np.asarray(result).reshape(-1)
            rows.append(vector)
        return normalized(rows)

    def encode_lesion(self, images):
        _, adapted = self.encode_lesion_pair(images)
        return adapted

    def encode_lesion_pair(self, images):
        vector = fuse(self.encode([row["tight"] for row in images]),
                      self.encode([row["context"] for row in images]))
        baseline = normalized(vector)
        adapted = normalized(self.adapter.apply(vector) if self.adapter else vector)
        return baseline, adapted

    def __exit__(self, *args):
        del self.model
        # Reuse the encoder across bounded upload batches. Detect/rerank explicitly unload it.


class EncoderAdapter:
    """Apply a versioned low-rank residual trained on source lesion attributes.

    The base MedImageInsight weights remain untouched. The adapter is optional,
    dimension-checked, and only activates when explicitly configured in the
    encoder manifest or LESION_ENCODER_ADAPTER.
    """

    def __init__(self, path, payload):
        left = np.asarray(payload["left"], dtype=np.float32)
        right = np.asarray(payload["right"], dtype=np.float32)
        if left.ndim != 2 or right.ndim != 2 or left.shape[1] != right.shape[0] or left.shape[0] != right.shape[1]:
            raise ValueError("编码器适配器矩阵形状无效")
        if left.shape[0] < 8 or left.shape[1] > 128:
            raise ValueError("编码器适配器维度不在允许范围内")
        scale = float(np.asarray(payload["scale"]).reshape(()))
        if not np.isfinite(scale) or abs(scale) > 2:
            raise ValueError("编码器适配器缩放无效")
        base_revision = str(np.asarray(payload["baseRevision"]).reshape(()))
        revision = str(np.asarray(payload["adapterRevision"]).reshape(()))
        if not base_revision or not revision:
            raise ValueError("编码器适配器缺少版本")
        self.path = str(path)
        self.left, self.right, self.scale = left, right, scale
        self.base_revision, self.version = base_revision, f"{base_revision}+adapter-{revision}"

    @classmethod
    def from_config(cls, cfg):
        path = os.environ.get("LESION_ENCODER_ADAPTER", "") or cfg.get("adapterPath", "")
        if not path:
            return None
        adapter_path = Path(path).resolve()
        if not adapter_path.is_file():
            raise ValueError("编码器适配器文件不存在")
        with np.load(adapter_path, allow_pickle=False) as payload:
            adapter = cls(adapter_path, payload)
        if adapter.base_revision != cfg["revision"]:
            raise ValueError("编码器适配器与基础模型版本不匹配")
        return adapter

    def apply(self, vector):
        vector = np.asarray(vector, dtype=np.float32).reshape(-1)
        if vector.shape[0] != self.left.shape[0]:
            raise ValueError("编码器适配器与向量维度不匹配")
        delta = (vector @ self.right.T) @ self.left.T
        return vector + self.scale * delta


class Reranker:
    def __enter__(self):
        import torch
        from transformers import AutoTokenizer, AutoModelForSequenceClassification
        unload_encoder()
        root = verify_weights(manifest()["reranker"])
        configured = os.environ.get("LESION_MODEL_DEVICE", "auto").lower()
        if configured == "auto":
            self.device = "cuda" if torch.cuda.is_available() else "cpu"
        elif configured in {"cuda", "cuda:0", "cpu"}:
            self.device = configured
        else:
            raise ValueError("LESION_MODEL_DEVICE 只能是 auto、cuda 或 cpu")
        if self.device.startswith("cuda") and not torch.cuda.is_available():
            raise ValueError("已配置 CUDA 检索模型，但本地没有可用 CUDA 设备")
        self.tokenizer = AutoTokenizer.from_pretrained(root, local_files_only=True, trust_remote_code=False)
        dtype = torch.float16 if self.device.startswith("cuda") else torch.float32
        self.model = AutoModelForSequenceClassification.from_pretrained(root, local_files_only=True,
                       trust_remote_code=False, torch_dtype=dtype).to(self.device).eval()
        return self

    def score(self, query, text):
        import torch
        # Token chunks overlap so a long evidence section is never silently discarded.
        q = self.tokenizer.encode(query, add_special_tokens=False)[:384]
        tokens = self.tokenizer.encode(text, add_special_tokens=False)
        scores = []
        for offset in range(0, max(1, len(tokens)), 1400):
            passage = self.tokenizer.decode(tokens[offset:offset+1536], skip_special_tokens=True)
            batch = self.tokenizer(self.tokenizer.decode(q), passage, return_tensors="pt", max_length=2048, truncation=True).to(self.device)
            with torch.inference_mode():
                scores.append(float(self.model(**batch).logits.squeeze().float().cpu()))
        return max(scores)

    def __exit__(self, *args):
        del self.model, self.tokenizer
        with release_gpu():
            pass
