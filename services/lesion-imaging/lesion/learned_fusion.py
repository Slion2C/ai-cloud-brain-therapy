"""Small, versioned logistic fusion model for research ranking only."""
import hashlib
import json
from pathlib import Path

import numpy as np


FULL_FEATURE_NAMES = (
    "baselineSimilarity",
    "adapterSimilarity",
    "attributeMatchRate",
    "topSimilarityGap",
    "queryAttributeCompleteness",
)
STRICT_IMAGE_FEATURE_NAMES = (
    "baselineSimilarity",
    "adapterSimilarity",
    "topSimilarityGap",
)
FEATURE_SETS = {
    "full-proxy": FULL_FEATURE_NAMES,
    "strict-image": STRICT_IMAGE_FEATURE_NAMES,
}
# Backward-compatible name for the original five-dimensional model.
FEATURE_NAMES = FULL_FEATURE_NAMES


def _value(row, key):
    morphology = row.get("morphology") if isinstance(row.get("morphology"), dict) else {}
    if key in morphology:
        return morphology.get(key)
    selected = row.get("selectedAnnotation") or {}
    direct = selected.get("directSR") or []
    fields = (direct[0].get("fields") if direct and isinstance(direct[0], dict) else {}) or {}
    names = {"texture": "Texture", "sphericity": "Sphericity", "calcification": "Calcification",
             "margin": "Margin", "spiculation": "Spiculation", "diameterMm": "Diameter"}
    values = fields.get(names.get(key, key)) or []
    if not values or not isinstance(values[0], dict):
        return None
    return values[0].get("value")


def _canonical(value):
    if value is None:
        return None
    return " ".join(str(value).strip().casefold().split()) or None


def attribute_match_rate(query, candidate):
    fields = ("texture", "sphericity", "calcification", "margin", "spiculation")
    known = 0
    matched = 0
    for field in fields:
        left, right = _canonical(_value(query, field)), _canonical(_value(candidate, field))
        if left is not None and right is not None:
            known += 1
            matched += int(left == right)
    return matched / len(fields) if known else 0.0


def query_attribute_completeness(query):
    fields = ("texture", "sphericity", "calcification", "margin", "spiculation")
    present = sum(_canonical(_value(query, field)) is not None for field in fields)
    present += int(_canonical(_value(query, "diameterMm")) is not None)
    return present / (len(fields) + 1)


def feature_matrix(query, candidates, baseline_scores, adapter_scores, top_gap,
                   feature_names=FEATURE_NAMES):
    if len(candidates) != len(baseline_scores) or len(candidates) != len(adapter_scores):
        raise ValueError("融合特征数量不一致")
    completeness = query_attribute_completeness(query)
    all_values = [
        (float(base), float(adapt), attribute_match_rate(query, candidate), float(top_gap), completeness)
        for candidate, base, adapt in zip(candidates, baseline_scores, adapter_scores)
    ]
    positions = {name: index for index, name in enumerate(FULL_FEATURE_NAMES)}
    try:
        selected = [[row[positions[name]] for name in feature_names] for row in all_values]
    except KeyError as exc:
        raise ValueError(f"未知融合特征: {exc.args[0]}") from exc
    return np.asarray(selected, dtype=np.float32)


class LearnedFusion:
    def __init__(self, mean, scale, weights, bias, revision, base_encoder_revision,
                 adapter_revision, feature_names=FEATURE_NAMES):
        self.mean = np.asarray(mean, dtype=np.float32)
        self.scale = np.asarray(scale, dtype=np.float32)
        self.weights = np.asarray(weights, dtype=np.float32)
        self.bias = float(bias)
        self.feature_names = tuple(feature_names)
        if not self.feature_names or any(name not in FULL_FEATURE_NAMES for name in self.feature_names):
            raise ValueError("学习型融合器特征名称无效")
        if self.mean.shape != (len(self.feature_names),) or self.scale.shape != self.mean.shape:
            raise ValueError("学习型融合器特征统计维度无效")
        if self.weights.shape != self.mean.shape or np.any(self.scale <= 0):
            raise ValueError("学习型融合器权重维度无效")
        self.revision = revision
        self.base_encoder_revision = base_encoder_revision
        self.adapter_revision = adapter_revision
        self.ranking_method = ("learned-feature-fusion-v2-strict-image"
                               if self.feature_names == STRICT_IMAGE_FEATURE_NAMES
                               else "learned-feature-fusion-v1")

    @classmethod
    def load(cls, path):
        with np.load(path, allow_pickle=False) as payload:
            required = ("mean", "scale", "weights", "bias", "revision", "baseEncoderRevision", "adapterRevision")
            if any(name not in payload for name in required):
                raise ValueError("学习型融合器文件不完整")
            feature_names = (tuple(str(value) for value in payload["featureNames"])
                             if "featureNames" in payload else FEATURE_NAMES)
            return cls(payload["mean"], payload["scale"], payload["weights"],
                       np.asarray(payload["bias"]).reshape(()),
                       str(np.asarray(payload["revision"]).reshape(())),
                       str(np.asarray(payload["baseEncoderRevision"]).reshape(())),
                       str(np.asarray(payload["adapterRevision"]).reshape(())), feature_names)

    def predict(self, features):
        features = np.asarray(features, dtype=np.float32)
        if features.ndim != 2 or features.shape[1] != len(self.feature_names):
            raise ValueError("学习型融合器输入特征维度无效")
        logits = ((features - self.mean) / self.scale) @ self.weights + self.bias
        logits = np.clip(logits, -60, 60)
        return (1.0 / (1.0 + np.exp(-logits))).astype(np.float32)


def revision_for(weights, bias, base_revision, adapter_revision, feature_names=FEATURE_NAMES):
    digest = hashlib.sha256(np.asarray(weights, dtype=np.float32).tobytes() +
                            np.float32(bias).tobytes() +
                            f"{base_revision}|{adapter_revision}|{','.join(feature_names)}".encode()).hexdigest()
    return digest[:16]
