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

from .algorithms import normalized, validate_box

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


class ImageEncoder:
    def __enter__(self):
        global _encoder_cache
        cfg = manifest()["encoder"]
        root = verify_weights(cfg)
        identity = (str(root), cfg["revision"], _verified.get(str(root)))
        if _encoder_cache is not None and _encoder_cache[0] == identity:
            self.model = _encoder_cache[1]
            self.version = cfg["revision"]
            return self
        unload_encoder()
        sys.path.insert(0, str(root))
        module = importlib.import_module("medimageinsightmodel")
        self.model = module.MedImageInsight(model_dir=str(root/"2024.09.27"),
                         vision_model_name="medimageinsigt-v1.0.0.pt", language_model_name="language_model.pth")
        self.model.load_model()
        self.model.model.eval()
        _encoder_cache = (identity, self.model)
        self.version = cfg["revision"]
        return self

    def encode(self, urls):
        # Batch=1 bounds peak memory; the adapter receives actual pixels, never URL text.
        rows = []
        for url in urls:
            result = self.model.encode(images=[url.split(",", 1)[1]])["image_embeddings"]
            if hasattr(result, "detach"):
                result = result.detach().cpu().numpy()
            rows.append(np.asarray(result).reshape(-1))
        return normalized(rows)

    def __exit__(self, *args):
        del self.model
        # Reuse the encoder across bounded upload batches. Detect/rerank explicitly unload it.


class Reranker:
    def __enter__(self):
        import torch
        from transformers import AutoTokenizer, AutoModelForSequenceClassification
        unload_encoder()
        root = verify_weights(manifest()["reranker"])
        self.tokenizer = AutoTokenizer.from_pretrained(root, local_files_only=True, trust_remote_code=False)
        self.model = AutoModelForSequenceClassification.from_pretrained(root, local_files_only=True,
                       trust_remote_code=False, torch_dtype=torch.float16).to("cuda").eval()
        return self

    def score(self, query, text):
        import torch
        # Token chunks overlap so a long evidence section is never silently discarded.
        q = self.tokenizer.encode(query, add_special_tokens=False)[:384]
        tokens = self.tokenizer.encode(text, add_special_tokens=False)
        scores = []
        for offset in range(0, max(1, len(tokens)), 1400):
            passage = self.tokenizer.decode(tokens[offset:offset+1536], skip_special_tokens=True)
            batch = self.tokenizer(self.tokenizer.decode(q), passage, return_tensors="pt", max_length=2048, truncation=True).to("cuda")
            with torch.inference_mode():
                scores.append(float(self.model(**batch).logits.squeeze().float().cpu()))
        return max(scores)

    def __exit__(self, *args):
        del self.model, self.tokenizer
        with release_gpu():
            pass
